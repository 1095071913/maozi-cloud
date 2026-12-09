/*
 * Copyright 1999-2018 Alibaba Group Holding Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.csp.sentinel.dashboard.metric;

import com.alibaba.csp.sentinel.Constants;
import com.alibaba.csp.sentinel.concurrent.NamedThreadFactory;
import com.alibaba.csp.sentinel.config.SentinelConfig;
import com.alibaba.csp.sentinel.dashboard.datasource.entity.MetricEntity;
import com.alibaba.csp.sentinel.dashboard.discovery.AppInfo;
import com.alibaba.csp.sentinel.dashboard.discovery.AppManagement;
import com.alibaba.csp.sentinel.dashboard.discovery.MachineInfo;
import com.alibaba.csp.sentinel.dashboard.repository.metric.MetricsRepository;
import com.alibaba.csp.sentinel.node.metric.MetricNode;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.apache.http.Header;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.concurrent.FutureCallback;
import org.apache.http.entity.ContentType;
import org.apache.http.impl.client.DefaultRedirectStrategy;
import org.apache.http.impl.nio.client.CloseableHttpAsyncClient;
import org.apache.http.impl.nio.client.HttpAsyncClients;
import org.apache.http.impl.nio.reactor.IOReactorConfig;
import org.apache.http.protocol.HTTP;
import org.apache.http.util.EntityUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.io.IOException;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.nio.charset.Charset;
import java.util.Arrays;
import java.util.Collection;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionHandler;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 从各机器拉取监控指标数据。
 *
 * @author leyou
 * @date 2026/11/22
 */
@Component
public class MetricFetcher {

    /** 客户端在请求时间窗口内无指标数据时返回的响应体前缀。 */
    public static final String NO_METRICS = "No metrics";
    /** 表示拉取成功的 HTTP 状态码。 */
    private static final int HTTP_OK = 200;
    /** 应用无有效最近拉取时间时最多向前回溯的时间窗口（毫秒）。 */
    private static final long MAX_LAST_FETCH_INTERVAL_MS = 1000L * 15;
    /** 每次拉取的时间窗口长度（秒）。 */
    private static final long FETCH_INTERVAL_SECOND = 6;
    /** 拉取请求的连接超时时间（毫秒）。 */
    private static final int HTTP_CONNECT_TIMEOUT_MS = 3000;
    /** 拉取请求的读超时时间（毫秒）。 */
    private static final int HTTP_SO_TIMEOUT_MS = 3000;
    /** 异步 HTTP 客户端的最大总连接数。 */
    private static final int MAX_CONN_TOTAL = 4000;
    /** 异步 HTTP 客户端的每路由最大连接数。 */
    private static final int MAX_CONN_PER_ROUTE = 1000;
    /** 定时拉取任务的初始延迟（秒）。 */
    private static final long FETCH_INITIAL_DELAY_SECONDS = 10;
    /** 指标聚合 Map 的初始容量。 */
    private static final int METRIC_MAP_INITIAL_CAPACITY = 16;
    /** 拉取与 IO 线程池大小的 CPU 核数倍数。 */
    private static final int CPU_CORE_MULTIPLIER = 2;
    /** 一秒对应的毫秒数。 */
    private static final long ONE_SECOND_MS = 1000L;
    /** 拉取窗口结束时间距当前时间小于该秒数时跳过本轮。 */
    private static final int NEAR_SKIP_WINDOW_SECONDS = 2;
    /** 单次拉取等待 HTTP 客户端的最大秒数。 */
    private static final int MAX_WAIT_SECONDS = 5;
    /** 拉取线程池的任务队列容量。 */
    private static final int FETCH_QUEUE_SIZE = 2048;
    /** 响应体未声明字符集时使用的默认字符集。 */
    private static final Charset DEFAULT_CHARSET = Charset.forName(SentinelConfig.charset());
    /** Sentinel 客户端上指标查询命令的路径。 */
    private static final String METRIC_URL_PATH = "metric";
    /** 拉取指标的 HTTP 请求 URL 前缀。 */
    private static final String HTTP_URL_PREFIX = "http://";
    /** URL 中主机与端口之间的分隔符。 */
    private static final String URL_PORT_SEPARATOR = ":";
    /** URL 路径分隔符。 */
    private static final String URL_PATH_SEPARATOR = "/";
    /** 拉取指标请求中开始时间参数的前缀（含 URL 查询串起始符）。 */
    private static final String METRIC_QUERY_START_TIME = "?startTime=";
    /** 拉取指标请求中结束时间参数的前缀。 */
    private static final String METRIC_QUERY_END_TIME = "&endTime=";
    /** 拉取指标请求中 refetch 参数的前缀。 */
    private static final String METRIC_QUERY_REFETCH = "&refetch=";
    /** Content-Type 响应头名称。 */
    private static final String HTTP_HEADER_CONTENT_TYPE = "Content-type";
    /** 响应体中指标行的分隔符。 */
    private static final String METRIC_LINE_SEPARATOR = "\n";
    /** 聚合 key 中应用名、资源名与秒级时间戳之间的分隔符。 */
    private static final String METRIC_KEY_SEPARATOR = "__";
    /** 日志记录器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(MetricFetcher.class);
    /** 拉取线程池空闲线程的存活时间（毫秒），0 表示空闲线程立即回收。 */
    private static final long THREAD_KEEP_ALIVE_TIME_MS = 0L;
    /** 应用最近拉取时间 Map 的初始容量。 */
    private static final int APP_LAST_FETCH_TIME_INITIAL_CAPACITY = 16;
    /** 定时拉取全部应用任务的执行周期（秒）。 */
    private static final long INTERVAL_SECOND = 1L;
    /** 不参与聚合的排除资源：总入口请求数、系统负载与 CPU 使用率。 */
    private static final Set<String> RES_EXCLUSION_SET = new HashSet<>(Arrays.asList(
            Constants.TOTAL_IN_RESOURCE_NAME,
            Constants.SYSTEM_LOAD_RESOURCE_NAME,
            Constants.CPU_USAGE_RESOURCE_NAME));

    /** 各应用最近一次拉取窗口的结束时间（毫秒），用于计算下一次拉取窗口。 */
    private final Map<String, AtomicLong> appLastFetchTime =
            new ConcurrentHashMap<>(APP_LAST_FETCH_TIME_INITIAL_CAPACITY);

    /** 指标仓储，用于持久化拉取到的指标实体。 */
    private final MetricsRepository<MetricEntity> metricStore;
    /** 应用与机器注册信息，用于枚举拉取目标。 */
    private final AppManagement appManagement;

    /** 共享的异步 HTTP 客户端，用于从 Sentinel 客户端拉取指标。 */
    private CloseableHttpAsyncClient httpclient;

    /** 定时调度器，周期性触发所有应用的指标拉取。 */
    private ScheduledExecutorService fetchScheduleService;
    /** 执行各应用指标拉取分发任务的线程池。 */
    private ExecutorService fetchService;
    /** 执行实际拉取任务（HTTP 往返）的线程池。 */
    private ExecutorService fetchWorker;

    /**
     * 注入指标仓储与应用管理服务。
     *
     * @param metricStore   指标仓储
     * @param appManagement 应用管理服务
     */
    public MetricFetcher(MetricsRepository<MetricEntity> metricStore, AppManagement appManagement) {
        this.metricStore = metricStore;
        this.appManagement = appManagement;
    }

    /**
     * 创建拉取线程池与共享异步 HTTP 客户端，并启动定时拉取调度。
     */
    @PostConstruct
    @SuppressWarnings("PMD.ThreadPoolCreationRule")
    public void init() {
        fetchScheduleService = new ScheduledThreadPoolExecutor(1,
                new NamedThreadFactory("sentinel-dashboard-metrics-fetch-task", true),
                new ThreadPoolExecutor.AbortPolicy());
        int cores = Runtime.getRuntime().availableProcessors() * CPU_CORE_MULTIPLIER;
        RejectedExecutionHandler handler = (r, executor) -> LOGGER.warn(
                "Metric fetch task rejected: active={}, queueSize={}, poolSize={}",
                executor.getActiveCount(), executor.getQueue().size(), executor.getPoolSize());
        fetchService = new ThreadPoolExecutor(cores, cores,
                THREAD_KEEP_ALIVE_TIME_MS, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(FETCH_QUEUE_SIZE),
                new NamedThreadFactory("sentinel-dashboard-metrics-fetchService", true), handler);
        fetchWorker = new ThreadPoolExecutor(cores, cores,
                THREAD_KEEP_ALIVE_TIME_MS, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(FETCH_QUEUE_SIZE),
                new NamedThreadFactory("sentinel-dashboard-metrics-fetchWorker", true), handler);
        IOReactorConfig ioConfig = IOReactorConfig.custom()
                .setConnectTimeout(HTTP_CONNECT_TIMEOUT_MS)
                .setSoTimeout(HTTP_SO_TIMEOUT_MS)
                .setIoThreadCount(cores)
                .build();
        httpclient = HttpAsyncClients.custom()
                .setRedirectStrategy(new DefaultRedirectStrategy() {
                    /** 拉取指标时不跟随重定向。 */
                    @Override
                    protected boolean isRedirectable(final String method) {
                        return false;
                    }
                })
                .setMaxConnTotal(MAX_CONN_TOTAL)
                .setMaxConnPerRoute(MAX_CONN_PER_ROUTE)
                .setDefaultIOReactorConfig(ioConfig)
                .build();
        httpclient.start();
        start();
    }

    /**
     * 容器销毁时停止定时调度，并逐个判空后释放线程池与异步 HTTP 客户端，防止初始化部分失败时产生异常或资源泄漏。
     */
    @PreDestroy
    public void stop() {
        // 以下资源在 init 中创建，init 失败时可能为 null
        if (fetchScheduleService != null) {
            fetchScheduleService.shutdownNow();
        }
        if (fetchService != null) {
            fetchService.shutdownNow();
        }
        if (fetchWorker != null) {
            fetchWorker.shutdownNow();
        }
        if (httpclient == null) {
            return;
        }
        try {
            httpclient.close();
        } catch (IOException e) {
            LOGGER.error("Close metric fetch http client failed", e);
        }
    }

    /** 延迟 {@link #FETCH_INITIAL_DELAY_SECONDS} 秒后按 {@link #INTERVAL_SECOND} 秒周期调度 {@link #fetchAllApp}。 */
    private void start() {
        fetchScheduleService.scheduleAtFixedRate(() -> {
            try {
                fetchAllApp();
            } catch (Exception e) {
                if (LOGGER.isInfoEnabled()) {
                    LOGGER.info("fetchAllApp error:", e);
                }
            }
        }, FETCH_INITIAL_DELAY_SECONDS, INTERVAL_SECOND, TimeUnit.SECONDS);
    }

    /**
     * 为指标批量写入创建/更新时间并持久化，空数据直接忽略。
     *
     * @param map 聚合后的监控指标映射
     */
    private void writeMetric(Map<String, MetricEntity> map) {
        if (map.isEmpty()) {
            return;
        }
        Date date = new Date();
        Collection<MetricEntity> metrics = map.values();
        for (MetricEntity entity : metrics) {
            entity.setGmtCreate(date);
            entity.setGmtModified(date);
        }
        metricStore.saveAll(metrics);
    }

    /**
     * 遍历每个应用，拉取该应用下所有机器的指标数据。
     */
    private void fetchAllApp() {
        List<String> apps = appManagement.getAppNames();
        if (apps == null) {
            return;
        }
        for (final String app : apps) {
            fetchService.submit(() -> {
                try {
                    doFetchAppMetric(app);
                } catch (Exception e) {
                    LOGGER.error("fetchAppMetric error", e);
                }
            });
        }
    }

    /**
     * 拉取指定应用在 {@code [startTime, endTime]} 区间（双边均含）的监控指标并持久化，
     * 同时清理失活应用与不健康机器。
     *
     * @param app            应用名
     * @param startTime      开始时间戳（毫秒）
     * @param endTime        结束时间戳（毫秒）
     * @param maxWaitSeconds 等待各机器响应的最大秒数，必须大于 0
     * @throws IllegalArgumentException {@code maxWaitSeconds <= 0} 时抛出
     */
    private void fetchOnce(String app, long startTime, long endTime, int maxWaitSeconds) {
        if (maxWaitSeconds <= 0) {
            throw new IllegalArgumentException("maxWaitSeconds must > 0, but " + maxWaitSeconds);
        }
        AppInfo appInfo = appManagement.getDetailApp(app);

        // 应用已被并发移除（如失活清理）时本轮不再拉取，同时清理其最近拉取时间
        if (appInfo == null) {
            appLastFetchTime.remove(app);
            return;
        }

        boolean infoEnabled = LOGGER.isInfoEnabled();

        // 应用失活时自动移除
        if (appInfo.isDead()) {
            if (infoEnabled) {
                LOGGER.info("Dead app removed: {}", app);
            }
            appManagement.removeApp(app);
            appLastFetchTime.remove(app);
            return;
        }
        Set<MachineInfo> machines = appInfo.getMachines();
        int machineCount = machines.size();
        if (LOGGER.isDebugEnabled()) {
            LOGGER.debug("enter fetchOnce({}), machines.size()={}, time intervalMs [{}, {}]",
                    app, machineCount, startTime, endTime);
        }
        if (machines.isEmpty()) {
            return;
        }
        final String msg = "fetch";

        // 映射：app__resource__timeSecond -> metric
        final Map<String, MetricEntity> metricMap = new ConcurrentHashMap<>(METRIC_MAP_INITIAL_CAPACITY);
        final CountDownLatch latch = new CountDownLatch(machineCount);
        for (final MachineInfo machine : machines) {
            // 健康状态失效（失联）的机器自动移除
            if (!machine.isHealthy()) {
                latch.countDown();
                String machineIp = machine.getIp();
                Integer machinePort = machine.getPort();
                if (machinePort != null) {
                    appInfo.removeMachine(machineIp, machinePort);
                }
                if (infoEnabled) {
                    LOGGER.info("Unhealthy machine removed: {}:{} of {}", machineIp, machinePort, app);
                }
                continue;
            }
            asyncFetchMachineMetric(machine, startTime, endTime, metricMap, latch, msg);
        }
        try {
            boolean completed = latch.await(maxWaitSeconds, TimeUnit.SECONDS);
            if (!completed) {
                LOGGER.warn("{} metric timeout for app {}, remaining machines={}",
                        msg, app, latch.getCount());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (infoEnabled) {
                LOGGER.info("{} metric, wait http client error:", msg, e);
            }
        } catch (Exception e) {
            if (infoEnabled) {
                LOGGER.info("{} metric, wait http client error:", msg, e);
            }
        }
        writeMetric(metricMap);
    }

    /**
     * 向指定机器异步发送指标拉取请求，回调中解析响应写入共享指标 Map 并保证计数器递减。
     *
     * @param machine   目标机器信息
     * @param startTime 开始时间戳（毫秒）
     * @param endTime   结束时间戳（毫秒）
     * @param metricMap 聚合指标的共享 Map
     * @param latch     等待全部机器完成的计数器
     * @param msg       日志操作标签
     */
    private void asyncFetchMachineMetric(final MachineInfo machine, long startTime, long endTime,
            final Map<String, MetricEntity> metricMap, final CountDownLatch latch, final String msg) {
        final String url = HTTP_URL_PREFIX + machine.getIp() + URL_PORT_SEPARATOR + machine.getPort()
                + URL_PATH_SEPARATOR + METRIC_URL_PATH
                + METRIC_QUERY_START_TIME + startTime + METRIC_QUERY_END_TIME + endTime
                + METRIC_QUERY_REFETCH + false;
        final HttpGet httpGet = new HttpGet(url);
        httpGet.setHeader(HTTP.CONN_DIRECTIVE, HTTP.CONN_CLOSE);
        httpclient.execute(httpGet, new FutureCallback<HttpResponse>() {
            /**
             * 将成功响应交给 handleResponse 处理并递减计数器。
             *
             * @param response HTTP 响应
             */
            @Override
            public void completed(final HttpResponse response) {
                try {
                    handleResponse(response, machine, metricMap);
                } catch (Exception e) {
                    LOGGER.error("{} metric {} error:", msg, url, e);
                } finally {
                    latch.countDown();
                }
            }

            /**
             * 递减计数器，中止请求并按异常类型记录失败日志。
             *
             * @param ex 请求异常
             */
            @Override
            public void failed(final Exception ex) {
                latch.countDown();
                httpGet.abort();
                if (ex instanceof SocketTimeoutException) {
                    LOGGER.error("Failed to fetch metric from <{}>: socket timeout", url, ex);
                } else if (ex instanceof ConnectException) {
                    LOGGER.error("Failed to fetch metric from <{}> (ConnectionException: {})",
                            url, ex.getMessage(), ex);
                } else {
                    LOGGER.error("{} metric {} error", msg, url, ex);
                }
            }

            /** 递减计数器，中止请求。 */
            @Override
            public void cancelled() {
                latch.countDown();
                httpGet.abort();
            }
        });
    }

    /**
     * 根据记录的最近拉取时间计算下一次拉取窗口（最多回溯 {@link #MAX_LAST_FETCH_INTERVAL_MS}），
     * 并提交到 {@link #fetchWorker} 执行；窗口结束时间距今不足 2 秒时跳过本轮，留待下次拉取。
     *
     * @param app 应用名
     */
    private void doFetchAppMetric(final String app) {
        long now = System.currentTimeMillis();
        long lastFetchMs = now - MAX_LAST_FETCH_INTERVAL_MS;
        AtomicLong lastFetchEndTime = appLastFetchTime.get(app);
        if (lastFetchEndTime != null) {
            lastFetchMs = Math.max(lastFetchMs, lastFetchEndTime.get() + ONE_SECOND_MS);
        }
        // 截断毫秒
        lastFetchMs = lastFetchMs / ONE_SECOND_MS * ONE_SECOND_MS;
        long endTime = lastFetchMs + FETCH_INTERVAL_SECOND * ONE_SECOND_MS;
        if (endTime > now - ONE_SECOND_MS * NEAR_SKIP_WINDOW_SECONDS) {
            // 距当前时间过近，指标尚未稳定
            return;
        }
        // 提前更新最近拉取时间，避免重复拉取同一窗口
        appLastFetchTime.computeIfAbsent(app, a -> new AtomicLong()).set(endTime);
        final long finalLastFetchMs = lastFetchMs;
        final long finalEndTime = endTime;
        try {
            // 异步执行真正的拉取
            fetchWorker.submit(() -> {
                try {
                    fetchOnce(app, finalLastFetchMs, finalEndTime, MAX_WAIT_SECONDS);
                } catch (Exception e) {
                    if (LOGGER.isInfoEnabled()) {
                        LOGGER.info("fetchOnce({}) error", app, e);
                    }
                }
            });
        } catch (Exception e) {
            if (LOGGER.isInfoEnabled()) {
                LOGGER.info("submit fetchOnce({}) fail, intervalMs [{}, {}]", app, lastFetchMs, endTime, e);
            }
        }
    }

    /**
     * 处理一次拉取响应：忽略非 200 响应，按 Content-Type 字符集解码（未声明时回退到
     * {@link #DEFAULT_CHARSET}），跳过空响应体或 {@link #NO_METRICS} 前缀响应体，
     * 其余行交由 {@link #handleBody} 解析。
     *
     * @param response  HTTP 响应
     * @param machine   目标机器信息
     * @param metricMap 聚合指标的共享 Map
     * @throws IOException 读取或解码响应体失败时抛出
     */
    private void handleResponse(final HttpResponse response, MachineInfo machine,
            Map<String, MetricEntity> metricMap) throws IOException {
        int code = response.getStatusLine().getStatusCode();
        if (code != HTTP_OK) {
            return;
        }
        Charset charset = null;

        // 响应可能不携带 Content-Type 头，先判空再取值，不依赖捕获 NPE 回退
        Header contentTypeHeader = response.getFirstHeader(HTTP_HEADER_CONTENT_TYPE);
        try {
            String contentTypeStr = contentTypeHeader == null ? null : contentTypeHeader.getValue();
            if (StringUtil.isNotEmpty(contentTypeStr)) {
                ContentType contentType = ContentType.parse(contentTypeStr);
                charset = contentType.getCharset();
            }
        } catch (Exception ignore) {
            // Content-Type 解析失败时下方回退到默认字符集，debug 日志仅用于排查
            if (LOGGER.isDebugEnabled()) {
                LOGGER.debug("Parse Content-Type charset failed, fallback to {}", DEFAULT_CHARSET, ignore);
            }
        }
        String body = EntityUtils.toString(response.getEntity(), charset != null ? charset : DEFAULT_CHARSET);
        if (StringUtil.isEmpty(body) || body.startsWith(NO_METRICS)) {
            return;
        }
        String[] lines = body.split(METRIC_LINE_SEPARATOR);
        handleBody(lines, machine, metricMap);
    }

    /**
     * 将每行指标解析为 {@link MetricNode}，跳过排除资源后按 {@code app__resource__timeSecond}
     * 为 key 聚合，合并该应用所有机器的指标数据（忽略 IP 与端口）。
     *
     * @param lines   响应体拆分的指标行数组
     * @param machine 目标机器信息
     * @param map     聚合指标的共享 Map
     */
    private void handleBody(String[] lines, MachineInfo machine, Map<String, MetricEntity> map) {
        if (lines.length < 1) {
            return;
        }

        String app = machine.getApp();

        for (String line : lines) {
            try {
                MetricNode node = MetricNode.fromThinString(line);
                String resource = node.getResource();
                if (shouldFilterOut(resource)) {
                    continue;
                }
                long timestamp = node.getTimestamp();
                String key = buildMetricKey(app, resource, timestamp);

                MetricEntity metricEntity = map.computeIfAbsent(key, ignored -> {
                    MetricEntity initMetricEntity = new MetricEntity();
                    initMetricEntity.setApp(app);
                    initMetricEntity.setTimestamp(new Date(timestamp));
                    initMetricEntity.setPassQps(0L);
                    initMetricEntity.setBlockQps(0L);
                    initMetricEntity.setRtAndSuccessQps(0, 0L);
                    initMetricEntity.setExceptionQps(0L);
                    initMetricEntity.setCount(0);
                    initMetricEntity.setResource(resource);
                    return initMetricEntity;
                });
                metricEntity.addPassQps(node.getPassQps());
                metricEntity.addBlockQps(node.getBlockQps());
                metricEntity.addRtAndSuccessQps(node.getRt(), node.getSuccessQps());
                metricEntity.addExceptionQps(node.getExceptionQps());
                metricEntity.addCount(1);
            } catch (Exception e) {
                LOGGER.warn("handleBody line exception, machine: {}, line: {}", machine.toLogString(), line, e);
            }
        }
    }

    /**
     * 生成 {@code app__resource__秒级时间戳} 形式的聚合 key。
     *
     * @param app       应用名
     * @param resource  资源名
     * @param timestamp 指标时间戳（毫秒）
     * @return 聚合 key
     */
    private String buildMetricKey(String app, String resource, long timestamp) {
        return app + METRIC_KEY_SEPARATOR + resource + METRIC_KEY_SEPARATOR + (timestamp / ONE_SECOND_MS);
    }

    /**
     * 判断资源是否在排除集合中，命中则跳过该指标。
     *
     * @param resource 资源名
     * @return 属于排除资源返回 true，否则返回 false
     */
    private boolean shouldFilterOut(String resource) {
        return RES_EXCLUSION_SET.contains(resource);
    }
}
