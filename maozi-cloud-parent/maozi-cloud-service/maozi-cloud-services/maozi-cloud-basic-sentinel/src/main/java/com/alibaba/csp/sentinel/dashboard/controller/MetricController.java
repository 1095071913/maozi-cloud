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
package com.alibaba.csp.sentinel.dashboard.controller;

import com.alibaba.csp.sentinel.dashboard.datasource.entity.MetricEntity;
import com.alibaba.csp.sentinel.dashboard.domain.Result;
import com.alibaba.csp.sentinel.dashboard.domain.vo.MetricVO;
import com.alibaba.csp.sentinel.dashboard.repository.metric.MetricsRepository;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * 为监控页面提供监控指标查询的控制器。
 *
 * @author leyou
 * @date 2026/11/22
 */
@Controller
@RequestMapping(value = "/metric", produces = MediaType.APPLICATION_JSON_VALUE)
public class MetricController {

    /** 日志记录器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(MetricController.class);

    /** 调用方未提供起始时间时的默认查询窗口（毫秒）：最近 5 分钟。 */
    private static final long DEFAULT_QUERY_INTERVAL_MS = 1000L * 60 * 5;

    /** 热点资源指标查询的默认每页数量。 */
    private static final int DEFAULT_PAGE_SIZE = 6;

    /** 热点资源指标查询的最大每页数量。 */
    private static final int MAX_PAGE_SIZE = 20;

    /** 每秒毫秒数，用于换算聚合桶的时长。 */
    private static final long MILLIS_PER_SECOND = 1000L;

    /** 热点资源查询响应的键数量（分页信息、聚合粒度与指标）。 */
    private static final int RESULT_ENTRY_COUNT = 6;

    /** 热点资源查询响应字段键：聚合粒度（秒）。 */
    private static final String KEY_AGGREGATE_SECONDS = "aggregateSeconds";
    /** 热点资源查询响应字段键：资源总数。 */
    private static final String KEY_TOTAL_COUNT = "totalCount";
    /** 热点资源查询响应字段键：总页数。 */
    private static final String KEY_TOTAL_PAGE = "totalPage";
    /** 热点资源查询响应字段键：当前页码。 */
    private static final String KEY_PAGE_INDEX = "pageIndex";
    /** 热点资源查询响应字段键：每页大小。 */
    private static final String KEY_PAGE_SIZE = "pageSize";
    /** 热点资源查询响应字段键：各资源指标映射。 */
    private static final String KEY_METRIC = "metric";

    /** 存储与查询指标实体的仓储。 */
    private final MetricsRepository<MetricEntity> metricStore;

    /**
     * 指标聚合粒度 N（秒），与 {@code JdbcMetricsRepository} 使用同一配置，
     * 用于对齐查询边界。
     */
    @Value("${sentinel.metric.aggregate-seconds:1}")
    private int aggregateSeconds;

    /**
     * 注入指标仓储。
     *
     * @param metricStore 监控指标仓储
     */
    public MetricController(MetricsRepository<MetricEntity> metricStore) {
        this.metricStore = metricStore;
    }

    /**
     * 查询应用在时间范围内的热点资源（仅返回在范围内有数据点的资源），
     * 可按 searchKey 过滤并分页；当前页每个资源附带其排序去重后的指标数据。
     *
     * @param app       应用名称
     * @param pageIndex 页码（从 1 开始）
     * @param pageSize  每页资源数
     * @param desc      是否按默认顺序倒序展示，为空时默认 true
     * @param startTime 查询起始时间戳（毫秒），为空时默认取结束时间前 5 分钟
     * @param endTime   查询结束时间戳（毫秒），为空时默认取当前时间
     * @param searchKey 资源名称过滤关键字
     * @return 包含分页信息与各资源指标数据的响应结果
     */
    @ResponseBody
    @GetMapping("/queryTopResourceMetric.json")
    public Result<?> queryTopResourceMetric(final String app, Integer pageIndex, Integer pageSize,
            Boolean desc, Long startTime, Long endTime, String searchKey) {
        if (StringUtil.isEmpty(app)) {
            return Result.ofFail(Result.CODE_ERROR, "app can't be null or empty");
        }
        int effectivePageIndex = (pageIndex == null || pageIndex <= 0) ? 1 : pageIndex;
        // 页大小非法（为空或非正数）时取默认值，非正数会导致后续分页计算除零或 subList 越界
        int effectivePageSize = (pageSize == null || pageSize <= 0)
                ? DEFAULT_PAGE_SIZE : Math.min(pageSize, MAX_PAGE_SIZE);
        boolean descending = desc == null || desc;
        long effectiveEndTime = endTime == null ? System.currentTimeMillis() : endTime;
        long effectiveStartTime = startTime == null ? effectiveEndTime - DEFAULT_QUERY_INTERVAL_MS : startTime;

        long alignedStartTime = alignToBucket(effectiveStartTime);
        long alignedEndTime = alignToBucketEnd(effectiveEndTime);
        // 严格按查询窗口列出资源：窗口内无数据点的资源不展示
        List<String> resources = metricStore.listResourcesOfApp(app, alignedStartTime, alignedEndTime);

        // 仓储返回 null 时按无资源处理
        if (resources == null || resources.isEmpty()) {
            return Result.ofSuccess(null);
        }

        // 缓存资源总数与调试日志开关，避免同一方法内重复调用
        int totalCount = resources.size();
        boolean debugEnabled = LOGGER.isDebugEnabled();
        if (debugEnabled) {
            LOGGER.debug("queryTopResourceMetric(), resources.size()={}", totalCount);
        }
        if (!descending) {
            Collections.reverse(resources);
        }
        if (StringUtil.isNotEmpty(searchKey)) {
            resources = filterResources(resources, searchKey);
            // 按搜索关键字过滤后资源总数随之变化，同步刷新缓存值
            totalCount = resources.size();
        }
        int totalPage = (totalCount + effectivePageSize - 1) / effectivePageSize;
        List<String> topResources = pageResources(resources, effectivePageIndex, effectivePageSize,
                totalCount, totalPage);
        if (debugEnabled) {
            LOGGER.debug("topResource={}", topResources);
        }
        Map<String, Iterable<MetricVO>> metrics = queryResourceMetrics(app, topResources, alignedStartTime,
                alignedEndTime);
        return Result.ofSuccess(buildResultMap(totalCount, totalPage, effectivePageIndex, effectivePageSize, metrics));
    }

    /**
     * 查询应用指定资源在时间范围内的指标数据，按时间戳排序并去重。
     *
     * @param app       应用名称
     * @param identity  资源名称标识
     * @param startTime 查询起始时间戳（毫秒），为空时默认取结束时间前 5 分钟
     * @param endTime   查询结束时间戳（毫秒），为空时默认取当前时间
     * @return 排序去重后的指标 VO 集合结果
     */
    @ResponseBody
    @GetMapping("/queryByAppAndResource.json")
    public Result<?> queryByAppAndResource(String app, String identity, Long startTime, Long endTime) {
        if (StringUtil.isEmpty(app)) {
            return Result.ofFail(Result.CODE_ERROR, "app can't be null or empty");
        }
        if (StringUtil.isEmpty(identity)) {
            return Result.ofFail(Result.CODE_ERROR, "identity can't be null or empty");
        }
        long effectiveEndTime = endTime == null ? System.currentTimeMillis() : endTime;
        long effectiveStartTime = startTime == null ? effectiveEndTime - DEFAULT_QUERY_INTERVAL_MS : startTime;
        List<MetricEntity> entities = metricStore.queryByAppAndResourceBetween(
                app, identity, alignToBucket(effectiveStartTime), alignToBucketEnd(effectiveEndTime));
        List<MetricVO> metricVos = MetricVO.fromMetricEntities(entities, identity);
        return Result.ofSuccess(sortMetricVoAndDistinct(metricVos));
    }

    /**
     * 返回名称包含搜索关键字的资源，保持原有顺序。
     *
     * @param resources 原始资源名列表
     * @param searchKey 搜索关键字
     * @return 匹配关键字的资源列表
     */
    private List<String> filterResources(List<String> resources, String searchKey) {
        List<String> matched = new ArrayList<>(resources.size());
        for (String resource : resources) {
            if (resource.contains(searchKey)) {
                matched.add(resource);
            }
        }
        return matched;
    }

    /**
     * 截取指定页的资源；页码超出总页数时返回空列表。
     *
     * @param resources  完整资源名列表
     * @param pageIndex  当前页码
     * @param pageSize   每页大小
     * @param totalCount 资源总数
     * @param totalPage  总页数
     * @return 当前页资源列表
     */
    private List<String> pageResources(List<String> resources, int pageIndex, int pageSize, int totalCount,
            int totalPage) {
        if (pageIndex > totalPage) {
            return Collections.emptyList();
        }
        return resources.subList((pageIndex - 1) * pageSize, Math.min(pageIndex * pageSize, totalCount));
    }

    /**
     * 查询各资源在时间范围内的指标并排序去重，按给定资源顺序保存。
     *
     * @param app       应用名称
     * @param resources 资源名列表
     * @param startTime 对齐后的起始时间戳（毫秒）
     * @param endTime   对齐后的结束时间戳（毫秒）
     * @return 按资源名顺序映射的指标数据
     */
    private Map<String, Iterable<MetricVO>> queryResourceMetrics(String app, List<String> resources,
            long startTime, long endTime) {
        Map<String, Iterable<MetricVO>> metrics = new LinkedHashMap<>((int) (resources.size() / 0.75F + 1.0F));
        long beginTime = System.currentTimeMillis();
        // 缓存调试日志开关，避免在资源循环与耗时输出中重复调用
        boolean debugEnabled = LOGGER.isDebugEnabled();
        for (String resource : resources) {
            List<MetricEntity> entities = metricStore.queryByAppAndResourceBetween(app, resource, startTime, endTime);
            if (debugEnabled) {
                LOGGER.debug("resource={}, entities.size()={}", resource, entities == null ? "null" : entities.size());
            }
            List<MetricVO> metricVos = MetricVO.fromMetricEntities(entities, resource);
            metrics.put(resource, sortMetricVoAndDistinct(metricVos));
        }
        if (debugEnabled) {
            LOGGER.debug("queryResourceMetrics() total query time={} ms", System.currentTimeMillis() - beginTime);
        }
        return metrics;
    }

    /**
     * 组装热点资源查询的响应：分页信息、下发前端的聚合粒度与各资源指标。
     *
     * @param totalCount 资源总数
     * @param totalPage  总页数
     * @param pageIndex  当前页码
     * @param pageSize   每页大小
     * @param metrics    各资源指标数据
     * @return 响应数据 Map
     */
    private Map<String, Object> buildResultMap(int totalCount, int totalPage, int pageIndex, int pageSize,
            Map<String, Iterable<MetricVO>> metrics) {
        Map<String, Object> resultMap = new HashMap<>((int) (RESULT_ENTRY_COUNT / 0.75F + 1.0F));
        // 将聚合粒度 N 下发给前端：图表首尾补零依赖该值（数据点前后各补 N 秒）
        resultMap.put(KEY_AGGREGATE_SECONDS, effectiveAggregateSeconds());
        resultMap.put(KEY_TOTAL_COUNT, totalCount);
        resultMap.put(KEY_TOTAL_PAGE, totalPage);
        resultMap.put(KEY_PAGE_INDEX, pageIndex);
        resultMap.put(KEY_PAGE_SIZE, pageSize);
        resultMap.put(KEY_METRIC, metrics);
        return resultMap;
    }

    /**
     * 生效的聚合粒度（秒）：配置为非正数时按 1 秒处理。
     *
     * @return 生效的聚合秒数
     */
    private int effectiveAggregateSeconds() {
        return Math.max(1, aggregateSeconds);
    }

    /**
     * 将查询起始时间向下对齐到 N 秒桶边界：持久化行记录的是桶的起始时间戳，
     * 向下对齐既能看到正在采集中的桶，又不会引入更早的桶。
     *
     * @param startTime 原始起始时间戳（毫秒）
     * @return 对齐后的起始时间戳（毫秒）
     */
    private long alignToBucket(long startTime) {
        long bucketMs = effectiveAggregateSeconds() * MILLIS_PER_SECOND;
        return startTime / bucketMs * bucketMs;
    }

    /**
     * 将查询结束时间向上对齐到 N 秒桶边界，与 {@link #alignToBucket(long)} 对称：
     * 窗口结束于桶中间时也能看到下一个桶，使两端均落在完整桶上。
     *
     * @param endTime 原始结束时间戳（毫秒）
     * @return 对齐后的结束时间戳（毫秒）
     */
    private long alignToBucketEnd(long endTime) {
        long bucketMs = effectiveAggregateSeconds() * MILLIS_PER_SECOND;
        if (endTime % bucketMs == 0) {
            return endTime;
        }
        return (endTime / bucketMs + 1) * bucketMs;
    }

    /**
     * 按时间戳升序排序 VO，重复时间戳仅保留创建时间最近的一条；输入为 null 时返回空列表。
     *
     * @param metricVos 待排序去重的指标 VO 列表
     * @return 按时间戳升序排列的指标集合
     */
    private Iterable<MetricVO> sortMetricVoAndDistinct(List<MetricVO> metricVos) {
        if (metricVos == null) {
            return Collections.emptyList();
        }
        Map<Long, MetricVO> metricByTimestamp = new TreeMap<>();
        for (MetricVO metricVo : metricVos) {
            if (metricVo == null) {
                continue;
            }
            // 缓存时间戳并跳过空时间戳，避免重复调用 getter 及 TreeMap.get(null) 抛 NPE
            Long timestamp = metricVo.getTimestamp();
            if (timestamp == null) {
                continue;
            }
            MetricVO existing = metricByTimestamp.get(timestamp);
            if (existing == null || isNewerMetric(metricVo, existing)) {
                metricByTimestamp.put(timestamp, metricVo);
            }
        }
        return metricByTimestamp.values();
    }

    /**
     * 判断候选指标记录的创建时间是否晚于已有记录，避免包装类型拆箱引发空指针异常。
     *
     * @param candidate 候选指标记录
     * @param existing  同时间戳已有记录
     * @return 候选记录更晚（或已有记录缺少创建时间）时返回 true
     */
    private boolean isNewerMetric(MetricVO candidate, MetricVO existing) {
        Long existingGmtCreate = existing.getGmtCreate();
        if (existingGmtCreate == null) {
            return true;
        }
        Long candidateGmtCreate = candidate.getGmtCreate();
        return candidateGmtCreate != null && candidateGmtCreate > existingGmtCreate;
    }
}
