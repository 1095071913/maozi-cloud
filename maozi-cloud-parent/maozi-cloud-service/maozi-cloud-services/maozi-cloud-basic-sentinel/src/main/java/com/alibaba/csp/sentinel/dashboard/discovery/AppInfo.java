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

import com.alibaba.csp.sentinel.dashboard.config.DashboardConfig;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

/**
 * 应用信息，包含应用名、应用类型及注册到该应用的机器集合。
 *
 * @author maozi
 * @date 2026/11/22
 */
public class AppInfo {

    /** 机器映射表的默认初始容量。 */
    private static final int INITIAL_CAPACITY = 16;

    /** 应用名。 */
    private String app;

    /** 应用类型。 */
    private Integer appType;

    /** 注册到该应用的机器映射表，使用并发 Map 原子更新 value，避免先删后加的空集合窗口。 */
    private final ConcurrentMap<MachineInfo, MachineInfo> machines = new ConcurrentHashMap<>(INITIAL_CAPACITY);

    /** 构造应用名与应用类型均为空的应用信息。 */
    public AppInfo() {}

    /**
     * 创建指定应用名的应用信息。
     *
     * @param app 应用名
     */
    public AppInfo(String app) {
        this.app = app;
    }

    /**
     * 创建指定应用名和应用类型的应用信息。
     *
     * @param app     应用名
     * @param appType 应用类型
     */
    public AppInfo(String app, Integer appType) {
        this.app = app;
        this.appType = appType;
    }

    /** 获取应用名。 */
    public String getApp() {
        return app;
    }

    /** 设置应用名。 */
    public void setApp(String app) {
        this.app = app;
    }

    /** 获取应用类型。 */
    public Integer getAppType() {
        return appType;
    }

    /** 设置应用类型。 */
    public void setAppType(Integer appType) {
        this.appType = appType;
    }

    /**
     * 获取当前机器集合。
     *
     * @return 当前机器集合的副本
     */
    public Set<MachineInfo> getMachines() {
        return new HashSet<>(machines.values());
    }

    /** 返回包含应用名和机器集合的字符串表示。 */
    @Override
    public String toString() {
        return "AppInfo{" + "app='" + app + "', machines=" + machines.values() + '}';
    }

    /**
     * 将机器加入或原子更新到本应用（按 app、ip、port 匹配）。
     *
     * @param machineInfo 机器信息
     * @return 添加或更新成功返回 true，入参为 null 时返回 false
     */
    public boolean addMachine(MachineInfo machineInfo) {
        if (machineInfo == null) {
            return false;
        }
        // 使用 ConcurrentMap.put 原子替换 value，避免单机心跳更新时出现瞬时空集合窗口
        machines.put(machineInfo, machineInfo);
        return true;
    }

    /**
     * 移除本应用中指定 ip 和 port 的机器。
     *
     * @param ip   机器 IP
     * @param port 机器端口
     * @return 找到并移除返回 true，否则返回 false
     */
    public boolean removeMachine(String ip, int port) {
        return machines.values().removeIf(
                machine -> Objects.equals(machine.getIp(), ip) && Objects.equals(machine.getPort(), port));
    }

    /**
     * 获取指定 ip 和 port 的机器。
     *
     * @param ip   机器 IP
     * @param port 机器端口
     * @return 匹配的机器，不存在时返回 Optional.empty()
     */
    public Optional<MachineInfo> getMachine(String ip, int port) {
        return machines.values().stream()
                .filter(machine -> Objects.equals(machine.getIp(), ip) && Objects.equals(machine.getPort(), port))
                .findFirst();
    }

    /**
     * 获取指定 ip 的第一台机器。
     *
     * @param ip 机器 IP
     * @return 匹配的机器，不存在时返回 Optional.empty()
     */
    public Optional<MachineInfo> getMachine(String ip) {
        return machines.values().stream()
                .filter(machine -> Objects.equals(machine.getIp(), ip))
                .findFirst();
    }

    /**
     * 判断应用在指定心跳超时阈值（毫秒）内是否仍有存活机器：无机器视为失活；
     * 阈值大于 0 且无健康机器时，仅当最新心跳距今小于阈值才视为存活。
     *
     * @param threshold 心跳超时阈值（毫秒）
     * @return 仍有存活机器返回 true，否则返回 false
     */
    private boolean heartbeatJudge(final int threshold) {
        Collection<MachineInfo> machineValues = machines.values();
        if (machineValues.isEmpty()) {
            return false;
        }
        if (threshold > 0 && machineValues.stream().noneMatch(MachineInfo::isHealthy)) {
            // 无健康机器时，退化为按最新心跳时间判断
            return machineValues.stream()
                    .max(Comparator.comparingLong(MachineInfo::getLastHeartbeat))
                    .map(machine -> System.currentTimeMillis() - machine.getLastHeartbeat() < threshold)
                    .orElse(false);
        }
        return true;
    }

    /**
     * 判断当前应用是否在侧边栏展示。
     *
     * @return 展示返回 true，否则返回 false
     */
    public boolean isShown() {
        return heartbeatJudge(DashboardConfig.getHideAppNoMachineMillis());
    }

    /**
     * 判断当前应用是否已无健康机器、需要移除。
     *
     * @return 已失活需移除返回 true，否则返回 false
     */
    public boolean isDead() {
        return !heartbeatJudge(DashboardConfig.getRemoveAppNoMachineMillis());
    }
}
