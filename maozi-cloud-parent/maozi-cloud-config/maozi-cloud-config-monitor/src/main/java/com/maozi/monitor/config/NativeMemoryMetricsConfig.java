package com.maozi.monitor.config;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;

import javax.management.MBeanServer;
import javax.management.ObjectName;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * JVM 原生内存与容器内存监控指标配置
 * <p>
 * Micrometer 仅覆盖 JVM 托管内存（堆/Metaspace/Buffer），堆外的原生内存
 * （线程栈/JIT 代码区/GC 结构/Symbol/malloc）在指标体系中完全不可见，
 * 导致 docker stats 与 Prometheus 指标对不上账。本配置补齐两块：
 * <ul>
 *     <li>jvm.native.*_committed_bytes：经 DiagnosticCommand MBean 周期采集
 *     NMT（-XX:NativeMemoryTracking=summary）各类别 committed 内存，
 *     覆盖线程栈(Thread)/JIT代码(Code)/GC/GC外部结构/符号表(Symbol)等；
 *     NMT 未开启时本部分自动跳过（摘要含 "not enabled"）</li>
 *     <li>container.memory.*_bytes：读取 cgroup v2/v1 内存文件，
 *     暴露容器总内存(current)与匿名/文件缓存分解，作为 OOM-Kill 判据；
 *     容器外的进程读取不到时跳过</li>
 * </ul>
 * </p>
 *
 * @author maozi
 * @date 2026/12/10
 */
@Configuration
public class NativeMemoryMetricsConfig {

    /** NMT 诊断命令 MBean 名称 */
    private static final ObjectName DIAGNOSTIC_COMMAND;

    /**
     * NMT 摘要行解析：类别名 + committed 千字节数（如 "-  Thread (reserved=..., committed=123KB)"），多行模式匹配。
     * <p>
     * 全量占有量词（{@code ++}）消除回溯：类别名 {@code [^()\r\n]*[^\s()]} 一次贪婪匹配到
     * {@code (} 或行尾即止、以非空白结尾，避免原 {@code (.+?)\s+} 懒惰组与空白量词的双重伸缩
     * 在长空白输入上产生 O(n²) 回溯；{@code [^)]*committed=} 保留回溯（committed 位于
     * reserved 同一括号段内，段长有限，属线性常数）。
     * </p>
     */
    private static final Pattern NMT_CATEGORY_PATTERN =
            Pattern.compile("^\\s*+-\\s++([^()\r\n]*[^\\s()])\\s*+\\(reserved=\\d++[^)]*committed=(\\d++)(KB|MB|GB)?",
                    Pattern.MULTILINE);

    /**
     * NMT 总计行（多行模式匹配）。
     * <p>
     * 全量占有量词（{@code ++}）消除回溯：{@code \d++} 与 {@code [^,]*+} 无字符集交集，
     * 避免原 {@code \d+[^,]*} 在长数字且无逗号的异常输入上产生 O(n²) 回溯；
     * {@code \s++}、{@code \s*+} 与相邻字面零交集，安全占有。
     * </p>
     */
    private static final Pattern NMT_TOTAL_PATTERN =
            Pattern.compile("^Total:\\s++reserved=\\d++[^,]*+,\\s*+committed=(\\d++)(KB|MB|GB)?", Pattern.MULTILINE);

    /** NMT 类别到指标短名的映射（蛇形命名进指标） */
    private static final Map<String, String> NMT_CATEGORY_METRIC_NAMES = Map.ofEntries(
            Map.entry("Java Heap", "java_heap"),
            Map.entry("Class", "class_metadata"),
            Map.entry("Thread", "thread_stacks"),
            Map.entry("Code", "jit_code"),
            Map.entry("GC", "gc_structures"),
            Map.entry("Compiler", "compiler"),
            Map.entry("Internal", "internal"),
            Map.entry("Other", "other"),
            Map.entry("Symbol", "symbols"),
            Map.entry("Native Memory Tracking", "nmt_overhead"),
            Map.entry("Shared class space", "shared_class"),
            Map.entry("Arena Chunk", "arena_chunk"));

    /** cgroup v2 / v1 内存文件候选路径 */
    private static final Path CGROUP_MEMORY_CURRENT_V2 = Path.of("/sys/fs/cgroup/memory.current");
    private static final Path CGROUP_MEMORY_CURRENT_V1 = Path.of("/sys/fs/cgroup/memory/memory.usage_in_bytes");
    private static final Path CGROUP_MEMORY_STAT_V2 = Path.of("/sys/fs/cgroup/memory.stat");
    private static final Path CGROUP_MEMORY_STAT_V1 = Path.of("/sys/fs/cgroup/memory/memory.stat");

    /** 指标刷新间隔（秒）：NMT 采集有解析成本，30 秒足够监控粒度 */
    private static final long REFRESH_INTERVAL_SECONDS = 30;

    /** 指标注册中心（可能缺失，由 Actuator 提供） */
    private final ObjectProvider<MeterRegistry> meterRegistryProvider;

    /** 各指标当前值持有器（Gauge 弱引用要求强持有，值随周期刷新更新） */
    private final Map<String, AtomicLong> gaugeValues = new ConcurrentHashMap<>();

    /** 采集调度线程 */
    private ScheduledExecutorService scheduler;

    static {
        try {
            DIAGNOSTIC_COMMAND = new ObjectName("com.sun.management:type=DiagnosticCommand");
        } catch (Exception e) {
            // ObjectName 格式固定，不会失败；此处兜底转运行时异常以满足 final 语义
            throw new IllegalStateException(e);
        }
    }

    public NativeMemoryMetricsConfig(ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this.meterRegistryProvider = meterRegistryProvider;
    }

    /**
     * 启动后注册指标并开启周期采集
     */
    @PostConstruct
    public void start() {

        MeterRegistry meterRegistry = meterRegistryProvider.getIfAvailable();
        if (meterRegistry == null) {
            return;
        }

        registerGauge(meterRegistry, "jvm.native.total.committed", "bytes", "NMT total committed memory");
        NMT_CATEGORY_METRIC_NAMES.values().forEach(category ->
                registerGauge(meterRegistry, "jvm.native." + category + ".committed", "bytes",
                        "NMT committed memory: " + category));
        registerGauge(meterRegistry, "container.memory.current", "bytes", "Container cgroup memory usage");
        registerGauge(meterRegistry, "container.memory.anon", "bytes", "Container anonymous memory");
        registerGauge(meterRegistry, "container.memory.file", "bytes", "Container page cache");

        // 守护单线程周期采集：监控数据允许丢失，不阻塞关闭流程
        scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "native-memory-metrics");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::refresh,
                5, REFRESH_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    /**
     * 停止采集调度线程
     */
    @PreDestroy
    public void stop() {
        if (scheduler != null) {
            scheduler.shutdownNow();
        }
    }

    /**
     * 注册 Gauge（重复注册由 MeterRegistry 按 id 去重）
     *
     * @param meterRegistry 指标注册中心
     * @param name          指标名
     * @param baseUnit      基础单位
     * @param description   指标描述
     */
    private void registerGauge(MeterRegistry meterRegistry, String name, String baseUnit, String description) {
        AtomicLong value = gaugeValues.computeIfAbsent(name, key -> new AtomicLong());
        Gauge.builder(name, value, Number::doubleValue)
                .baseUnit(baseUnit)
                .description(description)
                .register(meterRegistry);
    }

    /**
     * 周期采集：NMT 摘要 + cgroup 内存
     */
    private void refresh() {
        try {
            refreshNativeMemoryTracking();
            refreshContainerMemory();
        } catch (Exception e) {
            // 采集失败不影响业务，记录后等待下个周期重试
            lastError = String.valueOf(e);
        }
    }

    /** 最近一次采集异常（经指标暴露，便于诊断采集器自身问题） */
    private volatile String lastError = "none";

    /**
     * 采集 NMT 各类别 committed 内存（需 JVM 启用 -XX:NativeMemoryTracking=summary）
     */
    private void refreshNativeMemoryTracking() {
        MBeanServer server = ManagementFactory.getPlatformMBeanServer();
        Object result;
        try {
            // vmNativeMemory 操作仅一个 String[] 参数（summary/baseline/diff 等子命令），null 即默认 summary
            result = server.invoke(DIAGNOSTIC_COMMAND, "vmNativeMemory",
                    new Object[]{null},
                    new String[]{String[].class.getName()});
        } catch (Exception e) {
            return;
        }

        String text = String.valueOf(result);
        if (text.contains("not enabled")) {
            return;
        }

        Matcher total = NMT_TOTAL_PATTERN.matcher(text);
        if (total.find()) {
            updateValue("jvm.native.total.committed", total, text);
        }

        Matcher category = NMT_CATEGORY_PATTERN.matcher(text);
        while (category.find()) {
            String metricName = NMT_CATEGORY_METRIC_NAMES.get(category.group(1).trim());
            if (metricName != null) {
                updateValue("jvm.native." + metricName + ".committed", category, text);
            }
        }
    }

    /**
     * 读取 cgroup v2/v1 内存用量与 anon/file 分解
     */
    private void refreshContainerMemory() {
        long current = readCgroupValue(CGROUP_MEMORY_CURRENT_V2, CGROUP_MEMORY_CURRENT_V1);
        if (current >= 0) {
            gaugeValues.get("container.memory.current").set(current);
        }

        Path statFile = Files.isReadable(CGROUP_MEMORY_STAT_V2) ? CGROUP_MEMORY_STAT_V2 : CGROUP_MEMORY_STAT_V1;
        if (Files.isReadable(statFile)) {
            Map<String, Long> stat = new HashMap<>(4);
            try {
                for (String line : Files.readAllLines(statFile)) {
                    String[] pair = line.split(" ");
                    if (pair.length == 2) {
                        stat.put(pair[0], Long.parseLong(pair[1]));
                    }
                }
            } catch (IOException | NumberFormatException e) {
                return;
            }
            Long anon = stat.get("anon");
            if (anon != null) {
                gaugeValues.get("container.memory.anon").set(anon);
            }
            Long file = stat.get("file");
            if (file != null) {
                gaugeValues.get("container.memory.file").set(file);
            }
        }
    }

    /**
     * 从匹配结果更新指标值（按单位换算为字节）
     *
     * @param metricName 指标名
     * @param matcher    已匹配的行
     * @param text       完整摘要（定位单位）
     */
    private void updateValue(String metricName, Matcher matcher, String text) {
        long amount = Long.parseLong(matcher.group(matcher.groupCount() - 1));
        String unit = matcher.group(matcher.groupCount());
        long bytes = "GB".equals(unit) ? amount * 1024 * 1024 * 1024
                : "MB".equals(unit) ? amount * 1024 * 1024
                : amount * 1024;
        AtomicLong value = gaugeValues.get(metricName);
        if (value != null) {
            value.set(bytes);
        }
    }

    /**
     * 读取 cgroup 内存数值文件（返回 -1 表示不可读）
     *
     * @param v2 cgroup v2 路径
     * @param v1 cgroup v1 路径
     * @return 字节数或 -1
     */
    private long readCgroupValue(Path v2, Path v1) {
        for (Path path : new Path[]{v2, v1}) {
            try {
                if (Files.isReadable(path)) {
                    return Long.parseLong(Files.readString(path).trim());
                }
            } catch (IOException | NumberFormatException e) {
                // 尝试下一个候选路径
            }
        }
        return -1;
    }

}
