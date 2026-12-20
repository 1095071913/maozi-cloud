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
package com.alibaba.csp.sentinel.dashboard.rule.nacos;

import com.alibaba.csp.sentinel.util.AssertUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.serializer.SerializerFeature;
import com.alibaba.nacos.api.config.ConfigService;
import com.alibaba.nacos.api.config.ConfigType;
import com.alibaba.nacos.api.exception.NacosException;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Nacos 规则持久化工具类。
 * <p>
 * 规则配置的 DataId 为 {@code appName + 对应 *_DATA_ID_POSTFIX}（常规规则后缀已含 {@code .json}，
 * 如 {@code foo-app-flow-rules.json}；集群配置后缀不含 {@code .json}）。
 * 规则发布时以格式化 JSON 及 {@code json} 配置类型写入 Nacos。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public final class NacosConfigUtils {

    /** 全部 Sentinel 规则配置的默认 Nacos 分组。 */
    public static final String GROUP_ID = "SENTINEL_GROUP";

    /** 从 Nacos 单次读取最新配置的超时时间（毫秒），所有规则提供者共用。 */
    public static final long READ_TIMEOUT_MS = 3000L;

    /** 流控规则的 DataId 后缀。 */
    public static final String FLOW_DATA_ID_POSTFIX = "-flow-rules.json";
    /** 熔断规则的 DataId 后缀。 */
    public static final String DEGRADE_DATA_ID_POSTFIX = "-degrade-rules.json";
    /** 热点参数流控规则的 DataId 后缀。 */
    public static final String PARAM_FLOW_DATA_ID_POSTFIX = "-param-rules.json";
    /** 系统规则的 DataId 后缀。 */
    public static final String SYSTEM_DATA_ID_POSTFIX = "-system-rules.json";
    /** 授权规则的 DataId 后缀。 */
    public static final String AUTHORITY_DATA_ID_POSTFIX = "-authority-rules.json";
    /** 网关流控规则的 DataId 后缀。 */
    public static final String GATEWAY_FLOW_DATA_ID_POSTFIX = "-gw-flow-rules.json";
    /** 网关 API 定义的 DataId 后缀。 */
    public static final String GATEWAY_API_DATA_ID_POSTFIX = "-gw-api-rules.json";
    /** 集群分配映射的 DataId 后缀（无 {@code .json} 后缀）。 */
    public static final String CLUSTER_MAP_DATA_ID_POSTFIX = "-cluster-map";

    /** 集群客户端配置的 DataId 后缀（{@code cc} 即 cluster-client）。 */
    public static final String CLIENT_CONFIG_DATA_ID_POSTFIX = "-cc-config";
    /** 集群服务端传输配置的 DataId 后缀（{@code cs} 即 cluster-server）。 */
    public static final String SERVER_TRANSPORT_CONFIG_DATA_ID_POSTFIX = "-cs-transport-config";
    /** 集群服务端流控配置的 DataId 后缀。 */
    public static final String SERVER_FLOW_CONFIG_DATA_ID_POSTFIX = "-cs-flow-config";
    /** 集群服务端命名空间集合的 DataId 后缀。 */
    public static final String SERVER_NAMESPACE_SET_DATA_ID_POSTFIX = "-cs-namespace-set";

    /** 发布快照缓存的初始容量。 */
    private static final int SNAPSHOT_CACHE_INITIAL_CAPACITY = 16;

    /** 快照缓存 key 中 dataId 与 group 的分隔符。 */
    private static final String SNAPSHOT_KEY_SEPARATOR = "@";

    /**
     * 发布快照的存活时间（毫秒）：规避 {@link ConfigService#getConfig} 本地缓存
     * 异步刷新导致发布后立即读取到旧值的问题。
     */
    private static final long SNAPSHOT_TTL_MS = 5000L;

    /** 发布快照的存活时间（纳秒，配合单调时钟 {@link System#nanoTime()} 使用）。 */
    private static final long SNAPSHOT_TTL_NANOS = TimeUnit.MILLISECONDS.toNanos(SNAPSHOT_TTL_MS);

    /**
     * 最近发布的配置内容，key 为 {@code dataId@group}，
     * 由 {@link #readFreshConfig} 在发布后 {@link #SNAPSHOT_TTL_MS} 内使用。
     */
    private static final Map<String, PublishSnapshot> PUBLISH_SNAPSHOTS =
            new ConcurrentHashMap<>(SNAPSHOT_CACHE_INITIAL_CAPACITY);

    /**
     * 刚发布的配置内容的不可变记录。
     *
     * @author maozi
     * @date 2026/11/08
     */
    private static final class PublishSnapshot {
        /** 发布的配置内容。 */
        private final String content;
        /** 发布时刻的单调时钟纳秒数。 */
        private final long publishTimeNanos;

        /**
         * 构造发布快照记录。
         *
         * @param content          发布的配置内容
         * @param publishTimeNanos 发布时刻的单调时钟纳秒数
         */
        private PublishSnapshot(String content, long publishTimeNanos) {
            this.content = content;
            this.publishTimeNanos = publishTimeNanos;
        }
    }

    /**
     * 将规则以格式化 JSON 发布到 {@code appName + dataIdPostfix}（配置类型 {@code json}）；
     * 发布失败时抛出异常且不更新发布快照。
     *
     * @param configService Nacos 配置服务
     * @param appName       应用名，不能为空
     * @param dataIdPostfix DataId 后缀
     * @param group         配置分组
     * @param rules         待序列化的规则对象
     * @throws IllegalArgumentException {@code appName} 为空时抛出
     * @throws NacosException           发布配置失败或与 Nacos 通信异常时抛出
     */
    public static void publishJsonConfig(ConfigService configService, String appName,
            String dataIdPostfix, String group, Object rules) throws NacosException {
        AssertUtil.notEmpty(appName, "app name cannot be empty");
        String dataId = appName + dataIdPostfix;
        String content = JSON.toJSONString(rules, SerializerFeature.PrettyFormat);

        // publishConfig 以布尔值表示是否发布成功，失败时必须抛出，否则未生效的内容会被当作已发布
        boolean published = configService.publishConfig(dataId, group, content, ConfigType.JSON.getType());
        if (!published) {
            throw new NacosException(NacosException.SERVER_ERROR, "Publish nacos config failed: " + dataId);
        }

        PUBLISH_SNAPSHOTS.put(snapshotKey(dataId, group), new PublishSnapshot(content, System.nanoTime()));
    }

    /**
     * 读取配置内容：若发布快照仍在 {@link #SNAPSHOT_TTL_MS} 有效期内则直接返回快照，
     * 否则清理过期快照并回退到 {@link ConfigService#getConfig}。
     *
     * @param configService Nacos 配置服务，不能为 {@code null}
     * @param appName       应用名，不能为空
     * @param dataIdPostfix DataId 后缀
     * @param group         配置分组
     * @param timeoutMs     读取 Nacos 配置的超时时间（毫秒）
     * @return 配置内容，不存在时返回 {@code null}
     * @throws IllegalArgumentException {@code configService} 为 {@code null} 或 {@code appName} 为空时抛出
     * @throws NacosException           从 Nacos 读取配置失败时抛出
     */
    public static String readFreshConfig(ConfigService configService, String appName,
            String dataIdPostfix, String group, long timeoutMs) throws NacosException {
        AssertUtil.notNull(configService, "configService cannot be null");
        AssertUtil.notEmpty(appName, "app name cannot be empty");
        String dataId = appName + dataIdPostfix;
        long now = System.nanoTime();
        String snapshotKey = snapshotKey(dataId, group);
        PublishSnapshot snapshot = PUBLISH_SNAPSHOTS.get(snapshotKey);
        if (snapshot != null) {
            if (now - snapshot.publishTimeNanos < SNAPSHOT_TTL_NANOS) {
                return snapshot.content;
            }
            // 快照已过期，移除避免长期运行后堆积
            PUBLISH_SNAPSHOTS.remove(snapshotKey, snapshot);
        }
        return configService.getConfig(dataId, group, timeoutMs);
    }

    /**
     * 生成 {@code dataId@group} 形式的快照缓存 key。
     *
     * @param dataId 配置 DataId
     * @param group  配置分组
     * @return 快照缓存 key
     */
    private static String snapshotKey(String dataId, String group) {
        return dataId + SNAPSHOT_KEY_SEPARATOR + group;
    }

    /** 私有构造方法，防止实例化。 */
    private NacosConfigUtils() {}
}
