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
import com.alibaba.csp.sentinel.util.TimeUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.stream.Collectors;

/**
 * 将一段时间内的指标数据缓存在内存中。
 * <p>
 * 默认 {@code @Component} 已由 {@link JdbcMetricsRepository} 取代，
 * 保留该实现供参考与单元测试使用。
 * </p>
 *
 * @author Carpenter Lee
 * @author Eric Zhao
 * @date 2026/11/22
 */
public class InMemoryMetricsRepository implements MetricsRepository<MetricEntity> {

    /** 指标实体在内存缓存中的最长保留时间（毫秒）。 */
    private static final long MAX_METRIC_LIVE_TIME_MS = 1000L * 60 * 5;

    /** 集合初始化的默认容量。 */
    private static final int INITIAL_CAPACITY = 16;

    /** 全部缓存指标，结构为 {@code app -> resource -> timestamp -> metric}。 */
    private final Map<String, Map<String, Map<Long, MetricEntity>>> allMetrics =
            new ConcurrentHashMap<>(INITIAL_CAPACITY);

    /** 保护 {@link #allMetrics} 访问的读写锁。 */
    private final ReentrantReadWriteLock readWriteLock = new ReentrantReadWriteLock();

    /**
     * 按应用、资源与时间戳保存单个指标实体；写操作期间持有写锁。
     * 入参为 {@code null}、时间戳为 {@code null} 或应用名为空时忽略。
     *
     * @param entity 待保存的指标实体
     */
    @Override
    public void save(MetricEntity entity) {
        if (entity == null) {
            return;
        }
        Date timestamp = entity.getTimestamp();
        if (timestamp == null) {
            return;
        }
        String app = entity.getApp();
        if (StringUtil.isBlank(app)) {
            return;
        }
        Lock writeLock = readWriteLock.writeLock();
        writeLock.lock();
        try {
            allMetrics.computeIfAbsent(app, e -> new HashMap<>(INITIAL_CAPACITY))
                    .computeIfAbsent(entity.getResource(), e -> new LinkedHashMap<Long, MetricEntity>(
                            INITIAL_CAPACITY) {
                        /**
                         * 每次插入时淘汰超过 {@link #MAX_METRIC_LIVE_TIME_MS} 的旧指标。
                         *
                         * @param eldest 最早插入的指标条目
                         * @return 超过最大保留时间返回 {@code true}，否则返回 {@code false}
                         */
                        @Override
                        protected boolean removeEldestEntry(Entry<Long, MetricEntity> eldest) {
                            return eldest.getKey() < TimeUtil.currentTimeMillis() - MAX_METRIC_LIVE_TIME_MS;
                        }
                    }).put(timestamp.getTime(), entity);
        } finally {
            writeLock.unlock();
        }

    }

    /**
     * 逐条调用 {@link #save} 批量保存指标实体，批处理期间持有写锁；
     * 入参为 {@code null} 时忽略。
     *
     * @param metrics 待保存的指标实体集合
     */
    @Override
    public void saveAll(Iterable<MetricEntity> metrics) {
        if (metrics == null) {
            return;
        }
        Lock writeLock = readWriteLock.writeLock();
        writeLock.lock();
        try {
            metrics.forEach(this::save);
        } finally {
            writeLock.unlock();
        }
    }

    /**
     * 查询指定应用和资源在 {@code [startTime, endTime]} 区间（双边均含）内的缓存指标；
     * 应用名为空或应用、资源不存在时返回空列表。
     *
     * @param app       应用名
     * @param resource  资源名
     * @param startTime 开始时间戳（毫秒）
     * @param endTime   结束时间戳（毫秒）
     * @return 满足条件的指标列表
     */
    @Override
    public List<MetricEntity> queryByAppAndResourceBetween(String app, String resource,
            long startTime, long endTime) {
        List<MetricEntity> results = new ArrayList<>();
        if (StringUtil.isBlank(app)) {
            return results;
        }
        // resourceMap 为写锁下变更的普通 HashMap，其读取同样必须在读锁内进行，避免与保存并发时读到中间状态
        Lock readLock = readWriteLock.readLock();
        readLock.lock();
        try {
            Map<String, Map<Long, MetricEntity>> resourceMap = allMetrics.get(app);
            if (resourceMap == null) {
                return results;
            }
            Map<Long, MetricEntity> metricsMap = resourceMap.get(resource);
            if (metricsMap == null) {
                return results;
            }
            for (Entry<Long, MetricEntity> entry : metricsMap.entrySet()) {
                long timestamp = entry.getKey();
                if (timestamp >= startTime && timestamp <= endTime) {
                    results.add(entry.getValue());
                }
            }
            return results;
        } finally {
            readLock.unlock();
        }
    }

    /**
     * 列出指定应用在 {@code [startTime, endTime]} 区间（双边均含）内有指标数据的资源，
     * 按窗口聚合后的阻塞 QPS 降序排列（相同时按通过 QPS 降序）；
     * 应用名为空或不存在时返回空列表。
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
        // 资源到时间戳指标的映射（resource -> timestamp -> metric）
        Map<String, Map<Long, MetricEntity>> resourceMap = allMetrics.get(app);
        if (resourceMap == null) {
            return Collections.emptyList();
        }
        Map<String, MetricEntity> resourceCount;

        Lock readLock = readWriteLock.readLock();
        readLock.lock();
        try {
            resourceCount = new HashMap<>((int) (resourceMap.size() / 0.75F + 1.0F));
            for (Entry<String, Map<Long, MetricEntity>> resourceMetrics : resourceMap.entrySet()) {
                String resourceName = resourceMetrics.getKey();
                MetricEntity oldEntity = null;
                for (Entry<Long, MetricEntity> metrics : resourceMetrics.getValue().entrySet()) {
                    long metricTime = metrics.getKey();
                    if (metricTime < startTime || metricTime > endTime) {
                        continue;
                    }
                    MetricEntity newEntity = metrics.getValue();
                    if (oldEntity != null) {
                        oldEntity.addPassQps(newEntity.getPassQps());
                        oldEntity.addRtAndSuccessQps(newEntity.getRt(), newEntity.getSuccessQps());
                        oldEntity.addBlockQps(newEntity.getBlockQps());
                        oldEntity.addExceptionQps(newEntity.getExceptionQps());
                        oldEntity.addCount(1);
                    } else {
                        oldEntity = MetricEntity.copyOf(newEntity);
                        resourceCount.put(resourceName, oldEntity);
                    }
                }
            }
        } finally {
            readLock.unlock();
        }
        // 读锁释放后再排序与收集，缩短锁持有时间
        Comparator<Long> nullSafeLongComparator = Comparator.nullsLast(Long::compareTo);
        return resourceCount.entrySet()
                .stream()
                .sorted((o1, o2) -> {
                    MetricEntity e1 = o1.getValue();
                    MetricEntity e2 = o2.getValue();
                    int blockQpsComparison = nullSafeLongComparator.compare(e2.getBlockQps(), e1.getBlockQps());
                    if (blockQpsComparison != 0) {
                        return blockQpsComparison;
                    }
                    return nullSafeLongComparator.compare(e2.getPassQps(), e1.getPassQps());
                })
                .map(Entry::getKey)
                .collect(Collectors.toList());
    }
}
