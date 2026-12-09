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
package com.alibaba.csp.sentinel.dashboard.rule;

import com.alibaba.csp.sentinel.dashboard.client.SentinelApiClient;
import com.alibaba.csp.sentinel.dashboard.datasource.entity.rule.FlowRuleEntity;
import com.alibaba.csp.sentinel.dashboard.discovery.AppInfo;
import com.alibaba.csp.sentinel.dashboard.discovery.AppManagement;
import com.alibaba.csp.sentinel.dashboard.discovery.MachineInfo;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

/**
 * 默认流控规则发布者：通过 Sentinel 传输 API 将规则推送到应用的每台健康机器。
 *
 * @author Eric Zhao
 * @date 2026/11/22
 * @since 1.4.0
 */
@Component("flowRuleDefaultPublisher")
public class FlowRuleApiPublisher implements DynamicRulePublisher<List<FlowRuleEntity>> {

    /** 规则推送日志记录器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(FlowRuleApiPublisher.class);

    /** 与机器 Sentinel 传输端点通信的客户端。 */
    private final SentinelApiClient sentinelApiClient;
    /** 提供各应用机器信息的注册表。 */
    private final AppManagement appManagement;

    /**
     * 使用 Sentinel API 客户端与应用注册表创建发布者。
     *
     * @param sentinelApiClient Sentinel 传输客户端
     * @param appManagement     应用机器注册表
     */
    public FlowRuleApiPublisher(SentinelApiClient sentinelApiClient, AppManagement appManagement) {
        this.sentinelApiClient = sentinelApiClient;
        this.appManagement = appManagement;
    }

    /**
     * 通过 Sentinel 传输 API 将给定流控规则推送到应用的每台健康且端口非空的机器；
     * 应用名为空、{@code rules} 为 {@code null} 或应用未注册时不做任何操作。
     *
     * @param app   应用名
     * @param rules 待推送的流控规则实体列表
     */
    @Override
    public void publish(String app, List<FlowRuleEntity> rules) {
        if (StringUtil.isBlank(app)) {
            return;
        }
        if (rules == null) {
            return;
        }
        // 应用未注册（或已被移除）时 getDetailApp 返回 null，无可推送的机器
        AppInfo appInfo = appManagement.getDetailApp(app);
        if (appInfo == null) {
            return;
        }
        Set<MachineInfo> set = appInfo.getMachines();

        for (MachineInfo machine : set) {
            Integer port = machine.getPort();
            if (!machine.isHealthy() || port == null) {
                continue;
            }
            boolean pushed = sentinelApiClient.setFlowRuleOfMachine(app, machine.getIp(), port, rules);
            if (!pushed) {
                LOGGER.warn("Failed to push flow rules to machine {}:{} for app {}",
                        machine.getIp(), port, app);
            }
        }
    }
}
