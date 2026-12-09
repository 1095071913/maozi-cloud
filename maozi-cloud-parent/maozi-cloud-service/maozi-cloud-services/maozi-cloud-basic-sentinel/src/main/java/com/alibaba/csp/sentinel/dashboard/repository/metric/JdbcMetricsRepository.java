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
package com.alibaba.csp.sentinel.dashboard.repository.metric;

import com.alibaba.csp.sentinel.dashboard.datasource.entity.MetricEntity;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 将指标数据持久化到 MySQL。
 * <p>
 * 表（含索引）通过 {@code schema.sql} 在启动时自动创建，
 * 数据库由 JDBC url 的 {@code createDatabaseIfNotExist=true} 参数自动创建。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class JdbcMetricsRepository implements MetricsRepository<MetricEntity> {

    /** 日志记录器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(JdbcMetricsRepository.class);

    /** 集合初始化的默认容量。 */
    private static final int INITIAL_CAPACITY = 16;

    /** 聚合桶 key 中应用名、资源名与桶起始时间戳之间的分隔符。 */
    private static final String BUCKET_KEY_SEPARATOR = "__";

    /** 单条语句最多删除的行数，避免单次 DELETE 执行过久。 */
    private static final long MAX_BATCH_DELETE_ROWS = 5000;

    /** 插入指标行，唯一键（app+resource+timestamp）冲突时更新各指标列。 */
    private static final String UPSERT_SQL =
            "INSERT INTO sentinel_metric (gmt_create, gmt_modified, app, `timestamp`, resource, "
                + "pass_qps, success_qps, block_qps, exception_qps, rt, `count`) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) "
                + "ON DUPLICATE KEY UPDATE gmt_modified = VALUES(gmt_modified), pass_qps = VALUES(pass_qps), "
                + "success_qps = VALUES(success_qps), block_qps = VALUES(block_qps), "
                + "exception_qps = VALUES(exception_qps), rt = VALUES(rt), `count` = VALUES(`count`)";

    /** 按时间戳升序加载一个 app+resource 在时间区间内的指标。 */
    private static final String QUERY_SQL =
            "SELECT id, gmt_create, gmt_modified, app, `timestamp`, resource, "
                + "pass_qps, success_qps, block_qps, exception_qps, rt, `count` "
                + "FROM sentinel_metric WHERE app = ? AND resource = ? AND `timestamp` BETWEEN ? AND ? "
                + "ORDER BY `timestamp` ASC";

    /** 按资源汇总一个应用在窗口内的阻塞/通过 QPS，阻塞最多的资源排在前。 */
    private static final String LIST_RESOURCES_SQL =
            "SELECT resource, SUM(block_qps) AS block_qps_total, SUM(pass_qps) AS pass_qps_total "
                + "FROM sentinel_metric WHERE app = ? AND `timestamp` >= ? AND `timestamp` <= ? "
                + "GROUP BY resource ORDER BY block_qps_total DESC, pass_qps_total DESC";

    /** 每次执行最多删除 {@link #MAX_BATCH_DELETE_ROWS} 行早于指定时间戳的数据。 */
    private static final String DELETE_EXPIRED_SQL =
            "DELETE FROM sentinel_metric WHERE `timestamp` < ? LIMIT " + MAX_BATCH_DELETE_ROWS;

    /** 一秒对应的毫秒数。 */
    private static final long ONE_SECOND_MS = 1000L;

    /**
     * 超过该时长的聚合桶从内存淘汰。拉取器重启后最多回拉 15 秒数据，
     * 15 分钟远大于任何迟到数据。
     */
    private static final long BUCKET_EVICT_MS = 1000L * 60 * 15;

    /**
     * 后台刷盘调度间隔（秒）：兜底持久化未落盘的尾部数据并淘汰过期桶，
     * 避免流量停止后因不再调用 {@link #saveAll} 而丢失尾部指标。
     */
    private static final int BUCKET_FLUSH_INTERVAL_SECONDS = 2;

    /** 每日过期指标清理任务的初始延迟（分钟）。 */
    private static final int CLEAN_INITIAL_DELAY_MINUTES = 5;

    /** 每日过期指标清理任务的执行周期（分钟），即一天一次。 */
    private static final int CLEAN_PERIOD_MINUTES = 1440;

    /** 操作指标表的 Spring JDBC 访问器。 */
    private final JdbcTemplate jdbcTemplate;

    /** 指标数据保留天数，每日清理一次；非正数表示关闭清理。 */
    @Value("${sentinel.metric.retention-days:30}")
    private int retentionDays;

    /**
     * 指标聚合粒度（秒），默认 1 表示保持原始秒级存储；
     * 大于 1 时将 N 秒内的原始指标对齐到 N 秒网格合并为一条记录：
     * QPS 字段存窗口请求总量，{@code rt} 保持总 RT 语义（读取时 {@code rt / successQps} 即请求加权平均 RT）。
     */
    @Value("${sentinel.metric.aggregate-seconds:1}")
    private int aggregateSeconds;

    /** 累计中的聚合桶缓冲（{@code app__resource__bucketStartMs -> 桶累加器}），仅在 {@code aggregateSeconds > 1} 时使用。 */
    private final Map<String, BucketAccumulator> bucketBuffer = new ConcurrentHashMap<>(INITIAL_CAPACITY);

    /** 每日过期指标行清理的调度器；清理关闭时为 null。 */
    private ScheduledExecutorService cleanerScheduler;

    /** 聚合桶尾部刷盘的调度器；聚合关闭时为 null。 */
    private ScheduledExecutorService bucketFlushScheduler;

    /** 将 sentinel_metric 表的一行映射为 {@link MetricEntity}。 */
    private final RowMapper<MetricEntity> metricRowMapper = (rs, rowNum) -> {
        MetricEntity entity = new MetricEntity();
        entity.setId(rs.getLong("id"));
        entity.setGmtCreate(new Date(rs.getTimestamp("gmt_create").getTime()));
        entity.setGmtModified(new Date(rs.getTimestamp("gmt_modified").getTime()));
        entity.setApp(rs.getString("app"));
        entity.setTimestamp(new Date(rs.getLong("timestamp")));
        entity.setResource(rs.getString("resource"));
        entity.setPassQps(rs.getLong("pass_qps"));
        entity.setSuccessQps(rs.getLong("success_qps"));
        entity.setBlockQps(rs.getLong("block_qps"));
        entity.setExceptionQps(rs.getLong("exception_qps"));
        entity.setRt(rs.getDouble("rt"));
        entity.setCount(rs.getInt("count"));
        return entity;
    };

    /**
     * 一个 N 秒桶的内存累加器：按秒实体折叠出的累计值与已折叠的秒数。
     * 折叠与快照读取均通过对象内置锁同步，保证指标字段更新与
     * {@code foldedSeconds} 计数对刷盘线程原子可见。
     *
     * @author maozi
     * @date 2026/11/08
     */
    private static final class BucketAccumulator {
        /** 桶的累计值，保存在一个时间戳为桶起始时间的指标实体中。 */
        private final MetricEntity entity;
        /** 已折叠进累计值的秒（毫秒、截断后），同时用于去重。 */
        private final Set<Long> foldedSeconds = new HashSet<>(INITIAL_CAPACITY);
        /** 累计值中已落盘的秒数。 */
        private int flushedSeconds;

        /**
         * 基于全零初始化的桶实体创建累加器。
         *
         * @param entity 初始桶指标实体
         */
        BucketAccumulator(MetricEntity entity) {
            this.entity = entity;
        }

        /**
         * 将单秒指标原子折叠进当前桶，已折叠过的秒直接跳过。
         *
         * @param second 截断到秒级的毫秒时间戳
         * @param metric 单秒指标实体
         */
        synchronized void fold(long second, MetricEntity metric) {
            // 窗口回退后重复拉取的秒只折叠一次，避免桶被重复计数
            if (foldedSeconds.contains(second)) {
                return;
            }
            entity.addPassQps(metric.getPassQps());
            entity.addBlockQps(metric.getBlockQps());
            // 实体的 rt 本身就是总 RT（平均 RT * successQps），桶内直接累加即可；
            // 不能使用 addRtAndSuccessQps，否则会把总 RT 再乘一次 successQps
            entity.setRt(entity.getRt() + metric.getRt());
            entity.setSuccessQps(entity.getSuccessQps() + metric.getSuccessQps());
            entity.addExceptionQps(metric.getExceptionQps());
            entity.addCount(metric.getCount());
            // 全部指标字段更新完成后再记录该秒，保证刷盘快照不会读到半更新状态
            foldedSeconds.add(second);
        }

        /**
         * 若存在未落盘的新秒数，原子构建待落盘快照；否则返回 {@code null}。
         *
         * @return 脏桶快照，无新增未落盘秒数时返回 {@code null}
         */
        synchronized BucketSnapshot snapshotIfDirty() {
            int currentFolded = foldedSeconds.size();
            if (currentFolded <= flushedSeconds) {
                return null;
            }
            return new BucketSnapshot(this, currentFolded, copyEntity());
        }

        /**
         * 原子构建当前桶的落盘快照（用于容器销毁时尽力刷盘）。
         *
         * @return 当前桶的指标实体快照
         */
        synchronized MetricEntity snapshot() {
            return copyEntity();
        }

        /**
         * 落盘成功后推进已落盘秒数水位。
         *
         * @param seconds 本次落盘对应的已折叠秒数
         */
        synchronized void markFlushed(int seconds) {
            if (seconds > this.flushedSeconds) {
                this.flushedSeconds = seconds;
            }
        }

        /**
         * 在锁保护下复制当前桶实体快照。
         *
         * @return 复制后的指标实体快照
         */
        private MetricEntity copyEntity() {
            MetricEntity normalized = new MetricEntity();
            normalized.setApp(entity.getApp());
            normalized.setResource(entity.getResource());
            normalized.setTimestamp(entity.getTimestamp());
            normalized.setGmtCreate(entity.getGmtCreate());
            normalized.setGmtModified(new Date());
            // N 秒窗口总量：不做秒级折算，窗口内 3 个请求即存 3
            normalized.setPassQps(entity.getPassQps());
            normalized.setSuccessQps(entity.getSuccessQps());
            normalized.setBlockQps(entity.getBlockQps());
            normalized.setExceptionQps(entity.getExceptionQps());
            // rt 保持总 RT 语义（平均 RT * successQps），读取时 rt / successQps 即请求加权平均 RT
            normalized.setRt(entity.getRt());
            normalized.setCount(entity.getCount());
            return normalized;
        }
    }

    /**
     * 一次脏桶快照记录，绑定源累加器、快照时的已折叠秒数与待落盘实体。
     *
     * @author maozi
     * @date 2026/11/08
     */
    private static final class BucketSnapshot {
        /** 来源桶累加器。 */
        private final BucketAccumulator accumulator;
        /** 生成快照时的已折叠秒数。 */
        private final int foldedCount;
        /** 待落盘的指标实体快照。 */
        private final MetricEntity entity;

        /**
         * 构造脏桶快照记录。
         *
         * @param accumulator 来源桶累加器
         * @param foldedCount 生成快照时的已折叠秒数
         * @param entity      待落盘的指标实体快照
         */
        private BucketSnapshot(BucketAccumulator accumulator, int foldedCount, MetricEntity entity) {
            this.accumulator = accumulator;
            this.foldedCount = foldedCount;
            this.entity = entity;
        }
    }

    /**
     * 使用操作指标表的 JDBC 访问器创建仓储。
     *
     * @param jdbcTemplate 操作指标表的 Spring JDBC 访问器
     */
    public JdbcMetricsRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 启动后台调度器：聚合开启时启动桶尾部刷盘，
     * {@link #retentionDays} 为正数时启动每日过期指标清理。
     */
    @PostConstruct
    public void init() {
        boolean infoEnabled = LOGGER.isInfoEnabled();
        if (aggregateSeconds > 1) {
            bucketFlushScheduler = new ScheduledThreadPoolExecutor(1, runnable -> {
                Thread thread = new Thread(runnable, "sentinel-metric-bucket-flusher");
                thread.setDaemon(true);
                return thread;
            });
            bucketFlushScheduler.scheduleWithFixedDelay(this::flushDirtyBucketsQuietly,
                    BUCKET_FLUSH_INTERVAL_SECONDS, BUCKET_FLUSH_INTERVAL_SECONDS, TimeUnit.SECONDS);
            if (infoEnabled) {
                LOGGER.info("Metric aggregation enabled: {} seconds per bucket, buckets are persisted as data arrives "
                        + "and the tail is flushed every {} seconds", aggregateSeconds, BUCKET_FLUSH_INTERVAL_SECONDS);
            }
        }
        if (retentionDays <= 0) {
            if (infoEnabled) {
                LOGGER.info("Metric retention cleanup is disabled (sentinel.metric.retention-days={})", retentionDays);
            }
            return;
        }
        cleanerScheduler = new ScheduledThreadPoolExecutor(1, runnable -> {
            Thread thread = new Thread(runnable, "sentinel-metric-cleaner");
            thread.setDaemon(true);
            return thread;
        });
        cleanerScheduler.scheduleAtFixedRate(this::cleanExpiredMetrics,
                CLEAN_INITIAL_DELAY_MINUTES, CLEAN_PERIOD_MINUTES, TimeUnit.MINUTES);
    }

    /** 关闭调度器，并尽力把内存中残留的聚合桶刷盘。 */
    @PreDestroy
    public void destroy() {
        if (cleanerScheduler != null) {
            cleanerScheduler.shutdownNow();
        }
        if (bucketFlushScheduler != null) {
            bucketFlushScheduler.shutdownNow();
        }
        // 尽力刷盘内存中残留的聚合桶
        if (aggregateSeconds > 1 && !bucketBuffer.isEmpty()) {
            List<MetricEntity> remaining = new ArrayList<>(bucketBuffer.size());
            for (BucketAccumulator accumulator : bucketBuffer.values()) {
                remaining.add(accumulator.snapshot());
            }
            doUpsert(remaining);
        }
    }

    /**
     * 通过 {@link #saveAll} 保存单个指标实体；入参为 {@code null}、应用名为空或时间戳为 {@code null} 时忽略。
     *
     * @param metric 待保存的指标实体
     */
    @Override
    public void save(MetricEntity metric) {
        if (metric == null || StringUtil.isBlank(metric.getApp())) {
            return;
        }
        List<MetricEntity> metrics = new ArrayList<>(1);
        metrics.add(metric);
        saveAll(metrics);
    }

    /**
     * 批量持久化指标：入参为 {@code null} 时忽略，过滤无效实体（实体为 {@code null}、
     * 应用名为空或时间戳为 {@code null}）后，按 {@link #aggregateSeconds} 折叠进 N 秒桶或直接写入。
     *
     * @param metrics 待保存的指标实体集合
     */
    @Override
    public void saveAll(Iterable<MetricEntity> metrics) {
        if (metrics == null) {
            return;
        }
        int initialSize = metrics instanceof Collection ? ((Collection<?>) metrics).size() : INITIAL_CAPACITY;
        List<MetricEntity> validMetrics = new ArrayList<>(initialSize);
        for (MetricEntity metric : metrics) {
            if (metric == null || StringUtil.isBlank(metric.getApp()) || metric.getTimestamp() == null) {
                continue;
            }
            validMetrics.add(metric);
        }
        if (validMetrics.isEmpty()) {
            return;
        }
        if (aggregateSeconds > 1) {
            bufferAndPersistBuckets(validMetrics);
        } else {
            doUpsert(validMetrics);
        }
    }

    /**
     * 将秒级指标折叠进内存中的 N 秒桶并立即刷盘（重复拉取的秒去重后仅折叠一次，
     * 落盘采用幂等 upsert 快照以保证近实时可见）。
     *
     * @param metrics 已校验有效的秒级指标列表
     */
    private void bufferAndPersistBuckets(List<MetricEntity> metrics) {
        long bucketMs = aggregateSeconds * ONE_SECOND_MS;
        for (MetricEntity metric : metrics) {
            long metricTime = metric.getTimestamp().getTime();
            long bucketStart = metricTime / bucketMs * bucketMs;
            String app = metric.getApp();
            String resource = metric.getResource();
            String key = app + BUCKET_KEY_SEPARATOR + resource + BUCKET_KEY_SEPARATOR + bucketStart;
            long second = metricTime / ONE_SECOND_MS * ONE_SECOND_MS;
            bucketBuffer.compute(key, (k, acc) -> {
                BucketAccumulator accumulator = acc;
                if (accumulator == null) {
                    MetricEntity bucket = new MetricEntity();
                    bucket.setApp(app);
                    bucket.setResource(resource);
                    bucket.setTimestamp(new Date(bucketStart));
                    bucket.setGmtCreate(metric.getGmtCreate());
                    bucket.setPassQps(0L);
                    bucket.setBlockQps(0L);
                    bucket.setRtAndSuccessQps(0, 0L);
                    bucket.setExceptionQps(0L);
                    bucket.setCount(0);
                    accumulator = new BucketAccumulator(bucket);
                }
                accumulator.fold(second, metric);
                return accumulator;
            });
        }
        flushDirtyBuckets();
    }

    /**
     * 淘汰超时聚合桶，并将存在未落盘秒数的脏桶以 upsert 快照批量持久化；
     * 仅在数据库写入成功后推进已落盘水位，避免异常时静默丢失数据。
     */
    private void flushDirtyBuckets() {
        long now = System.currentTimeMillis();
        List<BucketSnapshot> dirtySnapshots = new ArrayList<>(Math.max(bucketBuffer.size(), INITIAL_CAPACITY));
        Iterator<Map.Entry<String, BucketAccumulator>> iterator = bucketBuffer.entrySet().iterator();
        while (iterator.hasNext()) {
            BucketAccumulator accumulator = iterator.next().getValue();
            long age = now - accumulator.entity.getTimestamp().getTime();
            if (age >= BUCKET_EVICT_MS) {
                iterator.remove();
                continue;
            }
            BucketSnapshot snapshot = accumulator.snapshotIfDirty();
            if (snapshot != null) {
                dirtySnapshots.add(snapshot);
            }
        }
        if (dirtySnapshots.isEmpty()) {
            return;
        }
        List<MetricEntity> toPersist = new ArrayList<>(dirtySnapshots.size());
        for (BucketSnapshot snapshot : dirtySnapshots) {
            toPersist.add(snapshot.entity);
        }
        if (doUpsert(toPersist)) {
            for (BucketSnapshot snapshot : dirtySnapshots) {
                snapshot.accumulator.markFlushed(snapshot.foldedCount);
            }
        }
    }

    /**
     * 刷盘调度的 {@link #flushDirtyBuckets} 包装：吞掉并记录异常，
     * 保证调度永不中断。
     */
    private void flushDirtyBucketsQuietly() {
        try {
            flushDirtyBuckets();
        } catch (Exception e) {
            // 数据库异常也不能中断刷盘调度
            LOGGER.error("Error when flushing aggregation buckets", e);
        }
    }

    /**
     * 用 {@link #UPSERT_SQL} 批量写入指标；捕获并记录数据库异常，
     * 保证指标拉取循环永不中断。
     *
     * @param validMetrics 已校验有效的指标列表
     * @return 写入成功返回 {@code true}，发生异常返回 {@code false}
     */
    private boolean doUpsert(List<MetricEntity> validMetrics) {
        int batchSize = validMetrics.size();
        Timestamp now = new Timestamp(System.currentTimeMillis());
        try {
            jdbcTemplate.batchUpdate(UPSERT_SQL, new BatchPreparedStatementSetter() {
                /**
                 * 将第 {@code i} 个指标的各字段绑定到 upsert 语句。
                 *
                 * @param ps 预编译 SQL 语句
                 * @param i  当前批次中的元素下标
                 * @throws SQLException 绑定参数到预编译语句失败时抛出
                 */
                @Override
                public void setValues(PreparedStatement ps, int i) throws SQLException {
                    MetricEntity metric = validMetrics.get(i);
                    Date gmtCreate = metric.getGmtCreate();
                    Long passQps = metric.getPassQps();
                    Long successQps = metric.getSuccessQps();
                    Long blockQps = metric.getBlockQps();
                    Long exceptionQps = metric.getExceptionQps();
                    ps.setTimestamp(1, gmtCreate == null ? now : new Timestamp(gmtCreate.getTime()));
                    ps.setTimestamp(2, now);
                    ps.setString(3, metric.getApp());
                    ps.setLong(4, metric.getTimestamp().getTime());
                    ps.setString(5, metric.getResource());
                    ps.setLong(6, passQps == null ? 0 : passQps);
                    ps.setLong(7, successQps == null ? 0 : successQps);
                    ps.setLong(8, blockQps == null ? 0 : blockQps);
                    ps.setLong(9, exceptionQps == null ? 0 : exceptionQps);
                    ps.setDouble(10, metric.getRt());
                    ps.setInt(11, metric.getCount());
                }

                /**
                 * 返回待写入的指标数量。
                 *
                 * @return 本批次待写入的指标条数
                 */
                @Override
                public int getBatchSize() {
                    return batchSize;
                }
            });
            return true;
        } catch (Exception e) {
            // 数据库异常也不能中断指标拉取循环
            LOGGER.error("Error when saving metrics to MySQL, size={}", batchSize, e);
            return false;
        }
    }

    /**
     * 查询指定应用和资源在 {@code [startTime, endTime]} 区间（双边均含）内的指标，
     * 按时间戳升序排列；入参为空或数据库异常时返回空列表。
     *
     * @param app       应用名
     * @param resource  资源名
     * @param startTime 开始时间戳（毫秒）
     * @param endTime   结束时间戳（毫秒）
     * @return 按时间戳升序排列的指标列表
     */
    @Override
    public List<MetricEntity> queryByAppAndResourceBetween(String app, String resource,
            long startTime, long endTime) {
        if (StringUtil.isBlank(app) || StringUtil.isBlank(resource)) {
            return Collections.emptyList();
        }
        try {
            return jdbcTemplate.query(QUERY_SQL, metricRowMapper, app, resource, startTime, endTime);
        } catch (Exception e) {
            LOGGER.error("Error when querying metrics from MySQL, app={}, resource={}", app, resource, e);
            return Collections.emptyList();
        }
    }

    /**
     * 列出应用在 {@code [startTime, endTime]} 区间（双边均含）内有指标数据的资源，
     * 按阻塞 QPS 总和、通过 QPS 总和降序排列；应用名为空或数据库异常时返回空列表。
     *
     * @param app       应用名
     * @param startTime 开始时间戳（毫秒）
     * @param endTime   结束时间戳（毫秒）
     * @return 按优先级排序的资源名列表
     */
    @Override
    public List<String> listResourcesOfApp(String app, long startTime, long endTime) {
        if (StringUtil.isBlank(app)) {
            return Collections.emptyList();
        }
        try {
            return jdbcTemplate.query(LIST_RESOURCES_SQL,
                    (rs, rowNum) -> rs.getString("resource"), app, startTime, endTime);
        } catch (Exception e) {
            LOGGER.error("Error when listing resources of app from MySQL, app={}", app, e);
            return Collections.emptyList();
        }
    }

    /**
     * 按 {@link #MAX_BATCH_DELETE_ROWS} 分批删除早于 {@link #retentionDays} 天的
     * 指标行，直到单批影响行数小于批大小为止。
     */
    private void cleanExpiredMetrics() {
        try {
            long expireTime = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(retentionDays);
            long totalDeleted = 0;
            while (jdbcTemplate.update(DELETE_EXPIRED_SQL, expireTime) >= MAX_BATCH_DELETE_ROWS) {
                totalDeleted += MAX_BATCH_DELETE_ROWS;
            }
            if (totalDeleted > 0 && LOGGER.isInfoEnabled()) {
                LOGGER.info("Cleaned expired metrics older than {} days, at least {} rows deleted",
                        retentionDays, totalDeleted);
            }
        } catch (Exception e) {
            LOGGER.error("Error when cleaning expired metrics", e);
        }
    }
}
