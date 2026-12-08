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

import com.alibaba.csp.sentinel.dashboard.discovery.AppManagement;
import com.alibaba.csp.sentinel.dashboard.discovery.MachineInfo;
import com.alibaba.csp.sentinel.dashboard.domain.Result;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.apache.http.conn.util.InetAddressUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 接收 Sentinel 客户端心跳请求并注册或更新对应机器的控制器。
 *
 * @author maozi
 * @date 2026/11/22
 */
@Controller
@RequestMapping(value = "/registry", produces = MediaType.APPLICATION_JSON_VALUE)
public class MachineRegistryController {

    /** 上报应用名的最大允许长度。 */
    private static final int MAX_APP_NAME_LENGTH = 256;
    /** 上报 IP 地址字符串的最大允许长度。 */
    private static final int MAX_IP_LENGTH = 128;
    /** 上报主机名的最大允许长度。 */
    private static final int MAX_HOSTNAME_LENGTH = 256;
    /** 客户端端口尚未设置时上报的端口值。 */
    private static final int PORT_UNSET = -1;
    /** 机器端口允许的最大值。 */
    private static final int MAX_PORT = 65535;
    /** 客户端未上报版本号时的默认占位值。 */
    private static final String UNKNOWN_VERSION = "unknown";

    /** 日志记录器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(MachineRegistryController.class);

    /** 维护已注册机器的应用管理服务。 */
    private final AppManagement appManagement;

    /**
     * 注入应用管理服务。
     *
     * @param appManagement 应用与机器管理服务
     */
    public MachineRegistryController(AppManagement appManagement) {
        this.appManagement = appManagement;
    }

    /**
     * 接收 Sentinel 客户端心跳：校验上报的 app/ip/port 后注册或更新机器。
     * port 为 -1 表示客户端端口尚未设置，此时拒绝心跳并返回错误结果。
     *
     * @param app           应用名称
     * @param appType       应用类型，默认为 0
     * @param version       心跳版本号（时间戳），为空时取当前系统时间
     * @param clientVersion 客户端 Sentinel 版本号（对应 HTTP 参数 "v"）
     * @param hostname      机器主机名
     * @param ip            机器 IP
     * @param port          机器命令端口
     * @return 注册或更新结果
     */
    @ResponseBody
    @PostMapping("/machine")
    public Result<?> receiveHeartBeat(String app,
            @RequestParam(value = "app_type", required = false, defaultValue = "0") Integer appType,
            Long version,
            @RequestParam(value = "v", required = false) String clientVersion,
            String hostname, String ip, Integer port) {
        if (StringUtil.isBlank(app) || app.length() > MAX_APP_NAME_LENGTH) {
            return Result.ofFail(Result.CODE_ERROR, "invalid appName");
        }
        if (StringUtil.isBlank(ip) || ip.length() > MAX_IP_LENGTH) {
            return Result.ofFail(Result.CODE_ERROR, "invalid ip: " + ip);
        }
        if (!InetAddressUtils.isIPv4Address(ip) && !InetAddressUtils.isIPv6Address(ip)) {
            return Result.ofFail(Result.CODE_ERROR, "invalid ip: " + ip);
        }
        // 端口只允许 -1（客户端尚未设置）或 1~65535
        if (port == null || port < PORT_UNSET || port == 0 || port > MAX_PORT) {
            return Result.ofFail(Result.CODE_ERROR, "invalid port");
        }
        if (hostname != null && hostname.length() > MAX_HOSTNAME_LENGTH) {
            return Result.ofFail(Result.CODE_ERROR, "hostname too long");
        }
        if (port == PORT_UNSET) {
            LOGGER.warn("Receive heartbeat from {} but port not set yet", ip);
            return Result.ofFail(Result.CODE_ERROR, "your port not set yet");
        }
        String sentinelVersion = StringUtil.isBlank(clientVersion) ? UNKNOWN_VERSION : clientVersion;

        // 缓存本次心跳接收时间戳，缺省版本号与最近心跳时间共用，避免同一方法内重复调用
        long currentTime = System.currentTimeMillis();
        long heartbeatVersion = version == null ? currentTime : version;
        try {
            MachineInfo machineInfo = new MachineInfo();
            machineInfo.setApp(app);
            machineInfo.setAppType(appType);
            machineInfo.setHostname(hostname);
            machineInfo.setIp(ip);
            machineInfo.setPort(port);
            machineInfo.setHeartbeatVersion(heartbeatVersion);
            machineInfo.setLastHeartbeat(currentTime);
            machineInfo.setVersion(sentinelVersion);
            appManagement.addMachine(machineInfo);
            return Result.ofSuccessMsg(Result.DEFAULT_SUCCESS_MSG);
        } catch (Exception e) {
            LOGGER.error("Receive heartbeat error", e);
            return Result.ofFail(Result.CODE_ERROR, e.getMessage());
        }
    }
}
