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
package com.alibaba.csp.sentinel.dashboard.domain.vo;

import com.alibaba.csp.sentinel.dashboard.datasource.entity.MetricEntity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * 发送给前端的单条监控指标记录视图对象。
 *
 * @author leyou
 * @date 2026/11/22
 */
public class MetricVO implements Comparable<MetricVO> {

    /** 预编译的指标行分隔符正则。 */
    private static final Pattern METRIC_LINE_PATTERN = Pattern.compile("\\|");

    /** 指标行按分隔符切分后至少应包含的字段数量。 */
    private static final int METRIC_LINE_FIELD_COUNT = 7;

    /** 按时间戳、应用名、资源名顺序比较的空安全比较器，与 {@link #equals(Object)} 口径一致。 */
    private static final Comparator<MetricVO> METRIC_COMPARATOR = Comparator
            .comparing(MetricVO::getTimestamp, Comparator.nullsLast(Long::compareTo))
            .thenComparing(MetricVO::getApp, Comparator.nullsLast(String::compareTo))
            .thenComparing(MetricVO::getResource, Comparator.nullsLast(String::compareTo));

    /** 监控指标记录 id。 */
    private Long id;

    /** 监控指标记录所属应用名。 */
    private String app;

    /** 监控指标记录的时间戳，单位毫秒。 */
    private Long timestamp;

    /** 创建时间，单位毫秒。 */
    private Long gmtCreate;

    /** 资源名。 */
    private String resource;

    /** 通过请求的 QPS。 */
    private Long passQps;

    /** 拒绝请求的 QPS。 */
    private Long blockQps;

    /** 成功请求的 QPS。 */
    private Long successQps;

    /** 异常请求的 QPS。 */
    private Long exceptionQps;
    /** 平均响应时间。 */
    private Double rt;

    /** 该记录聚合的条目总数。 */
    private Integer count;

    /** 创建空的 VO。 */
    public MetricVO() {
    }

    /**
     * 将监控指标实体集合转换为 VO 列表。
     *
     * @param entities 监控指标实体集合，允许为 null
     * @return 转换后的 VO 列表，入参为 null 时返回空列表
     */
    public static List<MetricVO> fromMetricEntities(Collection<MetricEntity> entities) {
        List<MetricVO> list = new ArrayList<>(entities == null ? 0 : entities.size());
        if (entities != null) {
            for (MetricEntity entity : entities) {
                list.add(fromMetricEntity(entity));
            }
        }
        return list;
    }

    /**
     * 过滤并转换资源名与指定标识完全相等的监控实体。
     *
     * @param entities 按资源查询到的监控实体集合，允许为 null
     * @param identity 需精确匹配的资源名
     * @return 匹配实体对应的 VO 列表，入参集合为 null 时返回空列表
     */
    public static List<MetricVO> fromMetricEntities(Collection<MetricEntity> entities, String identity) {
        List<MetricVO> list = new ArrayList<>(entities == null ? 0 : entities.size());
        if (entities != null) {
            for (MetricEntity entity : entities) {
                if (entity != null && Objects.equals(identity, entity.getResource())) {
                    list.add(fromMetricEntity(entity));
                }
            }
        }
        return list;
    }

    /**
     * 将监控指标实体转换为 VO；平均响应时间由实体总 RT 除以成功 QPS 得到，成功 QPS 为 null 或 0 时取 0。
     *
     * @param entity 监控指标实体（不可为 null）
     * @return 转换后的监控指标 VO
     */
    public static MetricVO fromMetricEntity(MetricEntity entity) {
        MetricVO vo = new MetricVO();
        vo.id = entity.getId();
        vo.app = entity.getApp();
        Date timestamp = entity.getTimestamp();
        vo.timestamp = timestamp == null ? null : timestamp.getTime();
        Date gmtCreate = entity.getGmtCreate();
        vo.gmtCreate = gmtCreate == null ? null : gmtCreate.getTime();
        vo.resource = entity.getResource();
        vo.passQps = entity.getPassQps();
        vo.blockQps = entity.getBlockQps();
        Long successQps = entity.getSuccessQps();
        vo.successQps = successQps;
        vo.exceptionQps = entity.getExceptionQps();
        if (successQps != null && successQps != 0) {
            vo.rt = entity.getRt() / successQps;
        } else {
            vo.rt = 0D;
        }
        vo.count = entity.getCount();
        return vo;
    }

    /**
     * 将格式为 {@code timestamp|resource|passQps|blockQps|exceptionQps|rt|successQps}
     * 的指标行解析为 VO，{@code count} 固定为 1。
     *
     * @param line 以 {@code |} 分隔的监控指标行文本
     * @return 解析得到的监控指标 VO
     * @throws IllegalArgumentException 指标行字段数量不足 7 个时抛出
     * @throws NumberFormatException    数值字段无法解析时抛出
     */
    public static MetricVO parse(String line) {
        String[] strs = METRIC_LINE_PATTERN.split(line);

        // 按 split 结果做索引访问前先校验字段数量，格式不全的行直接拒绝，避免数组越界
        if (strs.length < METRIC_LINE_FIELD_COUNT) {
            throw new IllegalArgumentException("Invalid metric line: " + line);
        }

        long timestamp = Long.parseLong(strs[0]);
        String identity = strs[1];
        long passQps = Long.parseLong(strs[2]);
        long blockQps = Long.parseLong(strs[3]);
        long exception = Long.parseLong(strs[4]);
        double rt = Double.parseDouble(strs[5]);
        long successQps = Long.parseLong(strs[6]);
        MetricVO vo = new MetricVO();
        vo.timestamp = timestamp;
        vo.resource = identity;
        vo.passQps = passQps;
        vo.blockQps = blockQps;
        vo.successQps = successQps;
        vo.exceptionQps = exception;
        vo.rt = rt;
        vo.count = 1;
        return vo;
    }

    /** 获取监控指标记录 id。 */
    public Long getId() {
        return id;
    }

    /** 设置监控指标记录 id。 */
    public void setId(Long id) {
        this.id = id;
    }

    /** 获取应用名。 */
    public String getApp() {
        return app;
    }

    /** 设置应用名。 */
    public void setApp(String app) {
        this.app = app;
    }

    /** 获取时间戳，单位毫秒。 */
    public Long getTimestamp() {
        return timestamp;
    }

    /** 设置时间戳，单位毫秒。 */
    public void setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
    }

    /** 获取创建时间，单位毫秒。 */
    public Long getGmtCreate() {
        return gmtCreate;
    }

    /** 设置创建时间，单位毫秒。 */
    public void setGmtCreate(Long gmtCreate) {
        this.gmtCreate = gmtCreate;
    }

    /** 获取资源名。 */
    public String getResource() {
        return resource;
    }

    /** 设置资源名。 */
    public void setResource(String resource) {
        this.resource = resource;
    }

    /** 获取通过请求的 QPS。 */
    public Long getPassQps() {
        return passQps;
    }

    /** 设置通过请求的 QPS。 */
    public void setPassQps(Long passQps) {
        this.passQps = passQps;
    }

    /** 获取拒绝请求的 QPS。 */
    public Long getBlockQps() {
        return blockQps;
    }

    /** 设置拒绝请求的 QPS。 */
    public void setBlockQps(Long blockQps) {
        this.blockQps = blockQps;
    }

    /** 获取成功请求的 QPS。 */
    public Long getSuccessQps() {
        return successQps;
    }

    /** 设置成功请求的 QPS。 */
    public void setSuccessQps(Long successQps) {
        this.successQps = successQps;
    }

    /** 获取异常请求的 QPS。 */
    public Long getExceptionQps() {
        return exceptionQps;
    }

    /** 设置异常请求的 QPS。 */
    public void setExceptionQps(Long exceptionQps) {
        this.exceptionQps = exceptionQps;
    }

    /** 获取平均响应时间。 */
    public Double getRt() {
        return rt;
    }

    /** 设置平均响应时间。 */
    public void setRt(Double rt) {
        this.rt = rt;
    }

    /** 获取聚合的条目总数。 */
    public Integer getCount() {
        return count;
    }

    /** 设置聚合的条目总数。 */
    public void setCount(Integer count) {
        this.count = count;
    }

    /**
     * 按时间戳、应用名、资源名依次升序比较（null 对象及 null 字段均排在末尾）。
     *
     * @param o 待比较的另一个监控指标 VO，允许为 null
     * @return 负整数、0 或正整数，分别表示当前对象小于、等于或大于目标对象
     */
    @Override
    public int compareTo(MetricVO o) {
        if (this == o) {
            return 0;
        }
        if (o == null) {
            return -1;
        }
        return METRIC_COMPARATOR.compare(this, o);
    }

    /**
     * 判断指定对象是否与当前 VO 类型相同且时间戳、应用名、资源名一致。
     *
     * @param o 待比较的对象
     * @return 相等返回 {@code true}，否则返回 {@code false}
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        MetricVO that = (MetricVO) o;
        return Objects.equals(timestamp, that.timestamp)
                && Objects.equals(app, that.app)
                && Objects.equals(resource, that.resource);
    }

    /**
     * 基于时间戳、应用名和资源名计算哈希码。
     *
     * @return 哈希码
     */
    @Override
    public int hashCode() {
        return Objects.hash(timestamp, app, resource);
    }

    /** 返回该 VO 的字符串表示。 */
    @Override
    public String toString() {
        return "MetricVO{"
                + "id=" + id
                + ", app='" + app + '\''
                + ", timestamp=" + timestamp
                + ", gmtCreate=" + gmtCreate
                + ", resource='" + resource + '\''
                + ", passQps=" + passQps
                + ", blockQps=" + blockQps
                + ", successQps=" + successQps
                + ", exceptionQps=" + exceptionQps
                + ", rt=" + rt
                + ", count=" + count
                + '}';
    }
}
