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
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 默认流控规则提供者：从心跳最新的健康机器的 Sentinel 传输 API 拉取规则，
 * 而非从远端仓库拉取。
 *
 * @author Eric Zhao
 * @date 2026/11/22
 */
@Component("flowRuleDefaultProvider")
public class FlowRuleApiProvider implements DynamicRuleProvider<List<FlowRuleEntity>> {

    /** 与机器 Sentinel 传输端点通信的客户端。 */
    private final SentinelApiClient sentinelApiClient;
    /** 提供各应用机器信息的注册表。 */
    private final AppManagement appManagement;

    /**
     * 使用 Sentinel API 客户端与应用注册表创建提供者。
     *
     * @param sentinelApiClient Sentinel 传输客户端
     * @param appManagement     应用机器注册表
     */
    public FlowRuleApiProvider(SentinelApiClient sentinelApiClient, AppManagement appManagement) {
        this.sentinelApiClient = sentinelApiClient;
        this.appManagement = appManagement;
    }

    /**
     * 从应用心跳最新的健康机器（端口非空）的 Sentinel 客户端拉取当前流控规则；
     * 应用名为空、应用未注册或无满足条件的机器时返回空列表。
     *
     * @param appName 应用名
     * @return 流控规则实体列表
     */
    @Override
    public List<FlowRuleEntity> getRules(String appName) {
        if (StringUtil.isBlank(appName)) {
            return new ArrayList<>();
        }
        // 应用未注册（或已被移除）时 getDetailApp 返回 null，按无规则处理
        AppInfo appInfo = appManagement.getDetailApp(appName);
        if (appInfo == null) {
            return new ArrayList<>();
        }
        List<MachineInfo> list = appInfo.getMachines()
                .stream()
                .filter(machine -> machine.isHealthy() && machine.getPort() != null)
                .sorted((e1, e2) -> Long.compare(e2.getLastHeartbeat(),
                        e1.getLastHeartbeat())).collect(Collectors.toList());
        if (list.isEmpty()) {
            return new ArrayList<>();
        }
        MachineInfo machine = list.get(0);
        return sentinelApiClient.fetchFlowRuleOfMachine(machine.getApp(), machine.getIp(), machine.getPort());
    }
}
