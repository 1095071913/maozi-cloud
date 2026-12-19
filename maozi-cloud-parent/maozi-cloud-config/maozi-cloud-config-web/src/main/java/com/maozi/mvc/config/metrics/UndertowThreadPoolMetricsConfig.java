package com.maozi.mvc.config.metrics;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.undertow.Undertow;
import jakarta.annotation.Nonnull;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.web.context.WebServerInitializedEvent;
import org.springframework.boot.web.embedded.undertow.UndertowWebServer;
import org.springframework.boot.web.server.WebServer;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Configuration;
import org.xnio.XnioWorker;
import org.xnio.management.XnioWorkerMXBean;

/**
 * Undertow 线程池监控指标配置
 * <p>
 * Micrometer 官方仅内置 Tomcat、Jetty 容器指标绑定器，未提供 Undertow 实现，
 * 此处监听 Web 服务器初始化事件，在 Undertow 启动后将其 XNIO 工作线程池指标
 * 注册到 {@link MeterRegistry}，经 Prometheus 端点暴露，指标说明：
 * <ul>
 *     <li>undertow.worker.pool.size —— 当前工作线程数</li>
 *     <li>undertow.worker.core.threads —— 核心工作线程数</li>
 *     <li>undertow.worker.max.threads —— 最大工作线程数</li>
 *     <li>undertow.worker.io.threads —— IO 线程数（负责网络事件轮询，不执行业务任务）</li>
 *     <li>undertow.worker.queue.size —— 线程池队列中等待执行的任务数</li>
 * </ul>
 * </p>
 * <p>
 * 注：XNIO 3.8 起 {@code getBusyWorkerThreadCount()} 不再统计、恒返回 -1，故不暴露繁忙线程数；
 * 线程繁忙程度可通过 {@code pool.size} 的增长趋势与 {@code queue.size} 的积压情况观察。
 * </p>
 *
 * @author maozi
 * @date 2026/12/10
 */
@Configuration
public class UndertowThreadPoolMetricsConfig implements ApplicationListener<WebServerInitializedEvent> {

    /** 指标名：当前工作线程数 */
    private static final String METRIC_POOL_SIZE = "undertow.worker.pool.size";

    /** 指标名：核心工作线程数 */
    private static final String METRIC_CORE_THREADS = "undertow.worker.core.threads";

    /** 指标名：最大工作线程数 */
    private static final String METRIC_MAX_THREADS = "undertow.worker.max.threads";

    /** 指标名：IO 线程数 */
    private static final String METRIC_IO_THREADS = "undertow.worker.io.threads";

    /** 指标名：线程池队列中等待执行的任务数 */
    private static final String METRIC_QUEUE_SIZE = "undertow.worker.queue.size";

    /** 指标描述：当前工作线程数 */
    private static final String DESCRIPTION_POOL_SIZE = "Undertow XNIO worker current thread count";

    /** 指标描述：核心工作线程数 */
    private static final String DESCRIPTION_CORE_THREADS = "Undertow XNIO worker core thread count";

    /** 指标描述：最大工作线程数 */
    private static final String DESCRIPTION_MAX_THREADS = "Undertow XNIO worker max thread count";

    /** 指标描述：IO 线程数 */
    private static final String DESCRIPTION_IO_THREADS = "Undertow XNIO IO thread count";

    /** 指标描述：线程池队列中等待执行的任务数 */
    private static final String DESCRIPTION_QUEUE_SIZE = "Undertow XNIO worker queue size";

    /** 指标标签键：工作线程池名称 */
    private static final String TAG_WORKER = "worker";

    /** 指标单位：线程数 */
    private static final String UNIT_THREADS = "threads";

    /** 指标单位：任务数 */
    private static final String UNIT_TASKS = "tasks";

    /** 监控指标注册中心，由 Spring Boot Actuator 自动装配提供，未引入 Actuator 的服务为空 */
    private final ObjectProvider<MeterRegistry> meterRegistryProvider;

    /**
     * 构造注入监控指标注册中心提供者
     *
     * @param meterRegistryProvider 指标注册中心提供者
     */
    public UndertowThreadPoolMetricsConfig(ObjectProvider<MeterRegistry> meterRegistryProvider) {
        this.meterRegistryProvider = meterRegistryProvider;
    }

    /**
     * Web 服务器初始化完成后注册 Undertow 线程池指标
     *
     * @param event Web 服务器初始化事件
     */
    @Override
    public void onApplicationEvent(@Nonnull WebServerInitializedEvent event) {

        // 未接入监控体系（无 Actuator）时直接跳过
        MeterRegistry meterRegistry = meterRegistryProvider.getIfAvailable();
        if (meterRegistry == null) {
            return;
        }

        WebServer webServer = event.getWebServer();

        // 仅统计 Undertow 服务器，使用其他容器时跳过
        if (!(webServer instanceof UndertowWebServer undertowWebServer)) {
            return;
        }

        // 服务关闭等阶段 Undertow 实例可能为空，空值时跳过
        Undertow undertow = undertowWebServer.getUndertow();
        if (undertow == null) {
            return;
        }

        // 获取 Undertow 的 XNIO 工作线程池及其统计信息
        XnioWorker worker = undertow.getWorker();
        XnioWorkerMXBean workerMetrics = worker.getMXBean();
        String workerName = worker.getName();

        // 当前工作线程数
        Gauge.builder(METRIC_POOL_SIZE, workerMetrics, XnioWorkerMXBean::getWorkerPoolSize)
                .baseUnit(UNIT_THREADS).tag(TAG_WORKER, workerName)
                .description(DESCRIPTION_POOL_SIZE).register(meterRegistry);

        // 核心工作线程数
        Gauge.builder(METRIC_CORE_THREADS, workerMetrics, XnioWorkerMXBean::getCoreWorkerPoolSize)
                .baseUnit(UNIT_THREADS).tag(TAG_WORKER, workerName)
                .description(DESCRIPTION_CORE_THREADS).register(meterRegistry);

        // 最大工作线程数
        Gauge.builder(METRIC_MAX_THREADS, workerMetrics, XnioWorkerMXBean::getMaxWorkerPoolSize)
                .baseUnit(UNIT_THREADS).tag(TAG_WORKER, workerName)
                .description(DESCRIPTION_MAX_THREADS).register(meterRegistry);

        // IO 线程数（固定配置值，用于网络事件轮询）
        Gauge.builder(METRIC_IO_THREADS, workerMetrics, XnioWorkerMXBean::getIoThreadCount)
                .baseUnit(UNIT_THREADS).tag(TAG_WORKER, workerName)
                .description(DESCRIPTION_IO_THREADS).register(meterRegistry);

        // 线程池队列中等待执行的任务数
        Gauge.builder(METRIC_QUEUE_SIZE, workerMetrics, XnioWorkerMXBean::getWorkerQueueSize)
                .baseUnit(UNIT_TASKS).tag(TAG_WORKER, workerName)
                .description(DESCRIPTION_QUEUE_SIZE).register(meterRegistry);

    }

}
