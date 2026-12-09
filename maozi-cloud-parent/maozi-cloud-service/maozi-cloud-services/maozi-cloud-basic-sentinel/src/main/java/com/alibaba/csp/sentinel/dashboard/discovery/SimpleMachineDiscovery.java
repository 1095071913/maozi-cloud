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
package com.alibaba.csp.sentinel.dashboard.discovery;

import com.alibaba.csp.sentinel.util.AssertUtil;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * {@link MachineDiscovery} 的默认内存实现，使用并发 Map 保存已发现的应用及其机器。
 *
 * @author leyou
 * @date 2026/11/22
 */
@Component
public class SimpleMachineDiscovery implements MachineDiscovery {

    /** 应用注册表的默认初始容量。 */
    private static final int INITIAL_CAPACITY = 16;

    /** 应用名为空白时的参数校验提示。 */
    private static final String APP_NAME_BLANK_MSG = "app name cannot be blank";

    /** 已发现的应用，key 为应用名。 */
    private final ConcurrentMap<String, AppInfo> apps = new ConcurrentHashMap<>(INITIAL_CAPACITY);

    /**
     * 将机器加入其所属应用，应用不存在时先创建，固定返回 1。
     *
     * @param machineInfo 机器信息
     * @return 固定返回 1
     * @throws IllegalArgumentException 机器信息为 null 或应用名为空白时抛出
     */
    @Override
    public long addMachine(MachineInfo machineInfo) {
        AssertUtil.notNull(machineInfo, "machineInfo cannot be null");
        String appName = machineInfo.getApp();
        AssertUtil.assertNotBlank(appName, APP_NAME_BLANK_MSG);
        Integer appType = machineInfo.getAppType();
        AppInfo appInfo = apps.computeIfAbsent(appName, key -> new AppInfo(appName, appType));
        appInfo.addMachine(machineInfo);
        return 1;
    }

    /**
     * 从应用中移除指定 IP 和端口的机器，应用或机器不存在时返回 false。
     *
     * @param app  应用名
     * @param ip   机器 IP
     * @param port 机器端口
     * @return 移除成功返回 true，否则返回 false
     * @throws IllegalArgumentException 应用名为空白时抛出
     */
    @Override
    public boolean removeMachine(String app, String ip, int port) {
        AssertUtil.assertNotBlank(app, APP_NAME_BLANK_MSG);
        AppInfo appInfo = apps.get(app);
        if (appInfo != null) {
            return appInfo.removeMachine(ip, port);
        }
        return false;
    }

    /** 获取所有已发现应用的名称列表。 */
    @Override
    public List<String> getAppNames() {
        return new ArrayList<>(apps.keySet());
    }

    /**
     * 获取指定名称的应用信息，应用不存在时返回 null。
     *
     * @param app 应用名
     * @return 应用信息，不存在时返回 null
     * @throws IllegalArgumentException 应用名为空白时抛出
     */
    @Override
    public AppInfo getDetailApp(String app) {
        AssertUtil.assertNotBlank(app, APP_NAME_BLANK_MSG);
        return apps.get(app);
    }

    /** 获取所有已发现应用的简要信息。 */
    @Override
    public Set<AppInfo> getBriefApps() {
        return new HashSet<>(apps.values());
    }

    /**
     * 移除指定名称的应用。
     *
     * @param app 应用名
     * @throws IllegalArgumentException 应用名为空白时抛出
     */
    @Override
    public void removeApp(String app) {
        AssertUtil.assertNotBlank(app, APP_NAME_BLANK_MSG);
        apps.remove(app);
    }
}
