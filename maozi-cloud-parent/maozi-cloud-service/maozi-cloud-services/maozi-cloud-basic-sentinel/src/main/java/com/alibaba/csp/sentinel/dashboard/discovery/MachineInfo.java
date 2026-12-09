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

import java.util.Comparator;
import java.util.Objects;

/**
 * 机器信息，即应用的一个 Sentinel 客户端实例。
 *
 * @author maozi
 * @date 2026/11/22
 */
public class MachineInfo implements Comparable<MachineInfo> {

    /** 按端口、应用名、IP 顺序比较的空安全比较器，与 {@link #equals(Object)} 区分大小写口径保持一致。 */
    private static final Comparator<MachineInfo> MACHINE_COMPARATOR = Comparator
            .comparing(MachineInfo::getPort, Comparator.nullsFirst(Integer::compareTo))
            .thenComparing(MachineInfo::getApp, Comparator.nullsFirst(String::compareTo))
            .thenComparing(MachineInfo::getIp, Comparator.nullsFirst(String::compareTo));

    /** 应用名。 */
    private String app;
    /** 应用类型。 */
    private Integer appType;
    /** 机器主机名。 */
    private String hostname;
    /** 机器 IP 地址。 */
    private String ip;
    /** 机器命令端口。 */
    private Integer port;
    /** 最近一次心跳时间戳。 */
    private Long lastHeartbeat;
    /** 最近一次心跳消息携带的版本号。 */
    private Long heartbeatVersion;

    /** Sentinel 客户端版本（0.2.0 起支持）。 */
    private String version;

    /**
     * 根据应用名、IP、端口构建机器信息。
     *
     * @param app  应用名
     * @param ip   机器 IP
     * @param port 机器命令端口
     * @return 构建得到的机器信息
     */
    public static MachineInfo of(String app, String ip, Integer port) {
        MachineInfo machineInfo = new MachineInfo();
        machineInfo.setApp(app);
        machineInfo.setIp(ip);
        machineInfo.setPort(port);
        return machineInfo;
    }

    /**
     * 获取 {@code ip:port} 形式的机器地址。
     *
     * @return {@code ip:port} 格式字符串
     */
    public String toHostPort() {
        return ip + ":" + port;
    }

    /** 获取机器命令端口。 */
    public Integer getPort() {
        return port;
    }

    /** 设置机器命令端口。 */
    public void setPort(Integer port) {
        this.port = port;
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

    /** 获取机器主机名。 */
    public String getHostname() {
        return hostname;
    }

    /** 设置机器主机名。 */
    public void setHostname(String hostname) {
        this.hostname = hostname;
    }

    /** 获取机器 IP 地址。 */
    public String getIp() {
        return ip;
    }

    /** 设置机器 IP 地址。 */
    public void setIp(String ip) {
        this.ip = ip;
    }

    /** 获取心跳版本号，未设置时返回 0。 */
    public long getHeartbeatVersion() {
        return heartbeatVersion == null ? 0L : heartbeatVersion;
    }

    /** 设置心跳版本号。 */
    public void setHeartbeatVersion(long heartbeatVersion) {
        this.heartbeatVersion = heartbeatVersion;
    }

    /** 获取 Sentinel 客户端版本。 */
    public String getVersion() {
        return version;
    }

    /** 设置 Sentinel 客户端版本并返回当前对象。 */
    public MachineInfo setVersion(String version) {
        this.version = version;
        return this;
    }

    /**
     * 判断机器是否健康（最近一次心跳距当前时间小于不健康阈值）。
     *
     * @return 健康返回 true，否则返回 false
     */
    public boolean isHealthy() {
        long delta = System.currentTimeMillis() - getLastHeartbeat();
        return delta < DashboardConfig.getUnhealthyMachineMillis();
    }

    /** 获取最近一次心跳时间戳，未设置时返回 0。 */
    public long getLastHeartbeat() {
        return lastHeartbeat == null ? 0L : lastHeartbeat;
    }

    /** 设置最近一次心跳时间戳。 */
    public void setLastHeartbeat(long lastHeartbeat) {
        this.lastHeartbeat = lastHeartbeat;
    }

    /**
     * 先按端口比较，再按应用名、IP（区分大小写，与 {@link #equals(Object)} 一致）比较。
     *
     * @param o 待比较的另一台机器
     * @return 负数、0 或正数，分别表示小于、等于或大于目标机器
     */
    @Override
    public int compareTo(MachineInfo o) {
        if (this == o) {
            return 0;
        }
        if (o == null) {
            return 1;
        }
        return MACHINE_COMPARATOR.compare(this, o);
    }

    /** 返回包含机器全部字段的字符串表示。 */
    @Override
    public String toString() {
        return new StringBuilder("MachineInfo {")
                .append("app='").append(app).append('\'')
                .append(", appType=").append(appType)
                .append(", hostname='").append(hostname).append('\'')
                .append(", ip='").append(ip).append('\'')
                .append(", port=").append(port)
                .append(", heartbeatVersion=").append(heartbeatVersion)
                .append(", lastHeartbeat=").append(lastHeartbeat)
                .append(", version='").append(version).append('\'')
                .append(", healthy=").append(isHealthy())
                .append('}').toString();
    }

    /**
     * 两台机器的 app、ip、port 均相同则视为相等。
     *
     * @param o 待比较对象
     * @return 相等返回 true，否则返回 false
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof MachineInfo)) {
            return false;
        }
        MachineInfo that = (MachineInfo) o;
        return Objects.equals(app, that.app)
                && Objects.equals(ip, that.ip)
                && Objects.equals(port, that.port);
    }

    /** 由 app、ip、port 计算哈希值。 */
    @Override
    public int hashCode() {
        return Objects.hash(app, ip, port);
    }

    /**
     * 用于日志输出的机器信息。
     *
     * @return "app|ip|port|version" 格式的紧凑日志字符串
     */
    public String toLogString() {
        return app + "|" + ip + "|" + port + "|" + version;
    }
}
