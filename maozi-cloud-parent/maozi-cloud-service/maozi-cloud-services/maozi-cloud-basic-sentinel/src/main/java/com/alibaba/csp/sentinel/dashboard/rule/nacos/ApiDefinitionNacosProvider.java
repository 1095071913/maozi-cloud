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

import com.alibaba.csp.sentinel.adapter.gateway.common.api.ApiDefinition;
import com.alibaba.csp.sentinel.dashboard.datasource.entity.gateway.ApiDefinitionEntity;
import com.alibaba.csp.sentinel.dashboard.rule.DynamicRuleProvider;
import com.alibaba.csp.sentinel.util.StringUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.nacos.api.config.ConfigService;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 基于 Nacos 的网关 API 定义提供者。
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component("apiDefinitionNacosProvider")
public class ApiDefinitionNacosProvider implements DynamicRuleProvider<List<ApiDefinitionEntity>> {

    /** 用于读取规则配置的 Nacos 配置服务。 */
    private final ConfigService configService;
    /** Nacos 连接配置，提供规则配置所在分组。 */
    private final NacosProperties nacosProperties;

    /**
     * 使用给定的配置服务与 Nacos 配置创建提供者。
     *
     * @param configService   Nacos 配置服务
     * @param nacosProperties Nacos 连接配置属性
     */
    public ApiDefinitionNacosProvider(ConfigService configService, NacosProperties nacosProperties) {
        this.configService = configService;
        this.nacosProperties = nacosProperties;
    }

    /**
     * 从配置分组中的 Nacos 配置 {@code appName + }{@link NacosConfigUtils#GATEWAY_API_DATA_ID_POSTFIX}
     * 加载应用的网关 API 定义，解析 JSON 内容并转换为实体（ip 与端口留空）；
     * 配置为空或不存在时返回空列表。
     *
     * @param appName 应用名
     * @return 网关 API 定义实体列表
     * @throws Exception 读取 Nacos 配置或解析 JSON 失败时抛出
     */
    @Override
    public List<ApiDefinitionEntity> getRules(String appName) throws Exception {
        String rules = NacosConfigUtils.readFreshConfig(configService, appName,
                NacosConfigUtils.GATEWAY_API_DATA_ID_POSTFIX, nacosProperties.getGroup(),
                NacosConfigUtils.READ_TIMEOUT_MS);
        if (StringUtil.isEmpty(rules)) {
            return new ArrayList<>();
        }
        List<ApiDefinition> list = JSON.parseArray(rules, ApiDefinition.class);

        // 配置内容为字面量 "null" 等情况时解析结果为 null，按空规则集处理，避免遍历 null 抛 NPE
        if (list == null) {
            return new ArrayList<>();
        }
        return list.stream()
                .map(api -> ApiDefinitionEntity.fromApiDefinition(appName, null, null, api))
                .collect(Collectors.toList());
    }
}
