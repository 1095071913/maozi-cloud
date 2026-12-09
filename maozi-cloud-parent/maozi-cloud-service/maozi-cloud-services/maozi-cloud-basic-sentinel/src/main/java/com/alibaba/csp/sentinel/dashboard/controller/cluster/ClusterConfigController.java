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
package com.alibaba.csp.sentinel.dashboard.controller.cluster;

import com.alibaba.csp.sentinel.cluster.ClusterStateManager;
import com.alibaba.csp.sentinel.dashboard.client.CommandNotFoundException;
import com.alibaba.csp.sentinel.dashboard.datasource.entity.SentinelVersion;
import com.alibaba.csp.sentinel.dashboard.discovery.AppManagement;
import com.alibaba.csp.sentinel.dashboard.domain.Result;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.request.ClusterClientModifyRequest;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.request.ClusterModifyRequest;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.request.ClusterServerModifyRequest;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.AppClusterClientStateWrapVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.AppClusterServerStateWrapVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.ClusterUniversalStatePairVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.ClusterUniversalStateVO;
import com.alibaba.csp.sentinel.dashboard.service.ClusterConfigService;
import com.alibaba.csp.sentinel.dashboard.util.ClusterEntityUtils;
import com.alibaba.csp.sentinel.dashboard.util.VersionUtils;
import com.alibaba.csp.sentinel.util.StringUtil;
import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * 查询与修改机器集群状态及配置的控制器。
 *
 * @author Eric Zhao
 * @date 2026/11/22
 * @since 1.4.0
 */
@RestController
@RequestMapping(value = "/cluster")
public class ClusterConfigController {

    /** 客户端版本不支持集群流控时返回的错误码。 */
    private static final int CODE_UNSUPPORTED_CLIENT = 4041;

    /** 修改请求报文中集群模式字段的 JSON 字段名。 */
    private static final String KEY_MODE = "mode";

    /** 集群模式参数非法提示。 */
    private static final String INVALID_MODE_MSG = "invalid mode";

    /** 应用名称为空时的错误提示。 */
    private static final String APP_EMPTY_MSG = "app cannot be null or empty";

    /** 集群操作超时提示。 */
    private static final String CLUSTER_OP_TIMEOUT_MSG = "cluster operation timed out";

    /** 修改集群配置失败时的日志文案。 */
    private static final String MODIFY_CONFIG_ERROR_LOG = "Error when modifying cluster config";

    /** 拉取集群状态失败时的日志文案。 */
    private static final String FETCH_STATE_ERROR_LOG = "Error when fetching cluster state";

    /** 拉取应用集群服务端状态失败时的日志模板。 */
    private static final String FETCH_SERVER_STATE_ERROR_LOG = "Error when fetching cluster server state of app: {}";

    /** 拉取应用集群客户端状态失败时的日志模板。 */
    private static final String FETCH_CLIENT_STATE_ERROR_LOG =
            "Error when fetching cluster token client state of app: {}";

    /** 拉取应用集群状态失败时的日志模板。 */
    private static final String FETCH_APP_STATE_ERROR_LOG = "Error when fetching cluster state of app: {}";

    /** 集群操作等待超时时间（秒），避免异步回调异常时长时间占用 Web 线程。 */
    private static final long CLUSTER_OP_TIMEOUT_SECONDS = 10L;

    /** 合法 TCP/UDP 端口的最大值。 */
    private static final int MAX_PORT = 65535;

    /** 支持集群流控的最低 Sentinel 客户端版本（1.4.0）。 */
    private static final SentinelVersion MIN_SUPPORTED_VERSION =
            new SentinelVersion().setMajorVersion(1).setMinorVersion(4);

    /** 日志记录器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(ClusterConfigController.class);

    /** 用于查询应用机器的应用管理服务。 */
    private final AppManagement appManagement;

    /** 拉取集群状态与修改集群配置的服务。 */
    private final ClusterConfigService clusterConfigService;

    /**
     * 注入应用管理与集群配置服务。
     *
     * @param appManagement         应用与机器管理服务
     * @param clusterConfigService  集群配置服务
     */
    public ClusterConfigController(AppManagement appManagement, ClusterConfigService clusterConfigService) {
        this.appManagement = appManagement;
        this.clusterConfigService = clusterConfigService;
    }

    /**
     * 修改单个机器的集群配置：原始 JSON 报文按 "mode" 字段分发为客户端或
     * 服务端 {@link ClusterModifyRequest} 后应用。
     *
     * @param payload 原始 JSON 请求报文
     * @return 修改结果
     */
    @PostMapping("/config/modify_single")
    public Result<Boolean> apiModifyClusterConfig(@RequestBody String payload) {
        if (StringUtil.isBlank(payload)) {
            return Result.ofFail(Result.CODE_ERROR, "empty request body");
        }
        try {
            JSONObject body = JSON.parseObject(payload);

            // payload 字面量为 "null" 时解析结果为 null，直接按参数非法处理
            if (body == null) {
                return Result.ofFail(Result.CODE_ERROR, "invalid parameter");
            }

            if (body.containsKey(KEY_MODE)) {
                // mode 字段为 null 时自动拆箱会抛 NPE，先取出判空
                Integer mode = body.getInteger(KEY_MODE);
                if (mode == null) {
                    return Result.ofFail(Result.CODE_ERROR, INVALID_MODE_MSG);
                }

                switch (mode) {
                    case ClusterStateManager.CLUSTER_CLIENT:
                        return modifyClientConfig(payload);
                    case ClusterStateManager.CLUSTER_SERVER:
                        return modifyServerConfig(payload);
                    default:
                        return Result.ofFail(Result.CODE_ERROR, INVALID_MODE_MSG);
                }
            }
            return Result.ofFail(Result.CODE_ERROR, "invalid parameter");
        } catch (ExecutionException ex) {
            Throwable cause = extractCause(ex);
            LOGGER.error(MODIFY_CONFIG_ERROR_LOG, cause);
            return errorResponse(cause);
        } catch (InterruptedException ex) {
            return onInterrupted(LOGGER, MODIFY_CONFIG_ERROR_LOG, ex);
        } catch (TimeoutException ex) {
            LOGGER.error("Timeout after {}s when modifying cluster config", CLUSTER_OP_TIMEOUT_SECONDS, ex);
            return Result.ofFail(Result.CODE_ERROR, CLUSTER_OP_TIMEOUT_MSG);
        } catch (Exception ex) {
            LOGGER.error(MODIFY_CONFIG_ERROR_LOG, ex);
            return Result.ofFail(Result.CODE_ERROR, ex.getMessage());
        }
    }

    /**
     * 校验并应用客户端模式的集群配置修改请求。
     *
     * @param payload 原始 JSON 请求报文
     * @return 修改结果
     * @throws InterruptedException 等待异步结果被中断时抛出
     * @throws ExecutionException   异步修改集群配置执行失败时抛出
     * @throws TimeoutException     等待异步结果超时时抛出
     */
    private Result<Boolean> modifyClientConfig(String payload)
            throws InterruptedException, ExecutionException, TimeoutException {
        ClusterClientModifyRequest clientRequest = JSON.parseObject(payload, ClusterClientModifyRequest.class);
        Result<Boolean> clientCheckResult = checkValidRequest(clientRequest);
        if (clientCheckResult != null) {
            return clientCheckResult;
        }
        clusterConfigService.modifyClusterClientConfig(clientRequest)
                .get(CLUSTER_OP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return Result.ofSuccess(true);
    }

    /**
     * 校验并应用服务端模式的集群配置修改请求。
     *
     * @param payload 原始 JSON 请求报文
     * @return 修改结果
     * @throws InterruptedException 等待异步结果被中断时抛出
     * @throws ExecutionException   异步修改集群配置执行失败时抛出
     * @throws TimeoutException     等待异步结果超时时抛出
     */
    private Result<Boolean> modifyServerConfig(String payload)
            throws InterruptedException, ExecutionException, TimeoutException {
        ClusterServerModifyRequest serverRequest = JSON.parseObject(payload, ClusterServerModifyRequest.class);
        Result<Boolean> serverCheckResult = checkValidRequest(serverRequest);
        if (serverCheckResult != null) {
            return serverCheckResult;
        }
        clusterConfigService.modifyClusterServerConfig(serverRequest)
                .get(CLUSTER_OP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        return Result.ofSuccess(true);
    }

    /**
     * 将底层原因异常转换为版本不支持结果或通用异常错误结果。
     *
     * @param cause 底层原因异常（非空）
     * @param <T>   结果数据类型
     * @return 对应的错误结果
     */
    private <T> Result<T> errorResponse(Throwable cause) {
        if (isNotSupported(cause)) {
            return unsupportedVersion();
        }
        return Result.ofThrowable(Result.CODE_ERROR, cause);
    }

    /**
     * 提取 ExecutionException 的底层原因异常，原因为空时回退为异常本身。
     *
     * @param ex 异步执行异常
     * @return 底层原因异常（不为 null）
     */
    private static Throwable extractCause(ExecutionException ex) {
        Throwable cause = ex.getCause();
        return cause != null ? cause : ex;
    }

    /**
     * 获取应用指定单台机器的通用集群状态。
     *
     * @param app  应用名称
     * @param ip   机器 IP
     * @param port 机器端口
     * @return 通用集群状态结果
     */
    @GetMapping("/state_single")
    public Result<ClusterUniversalStateVO> apiGetClusterState(@RequestParam String app,
            @RequestParam String ip,
            @RequestParam Integer port) {
        if (StringUtil.isEmpty(app)) {
            return Result.ofFail(Result.CODE_ERROR, APP_EMPTY_MSG);
        }
        if (StringUtil.isEmpty(ip)) {
            return Result.ofFail(Result.CODE_ERROR, "ip cannot be null or empty");
        }
        if (port == null || port <= 0 || port > MAX_PORT) {
            return Result.ofFail(Result.CODE_ERROR, "Invalid parameter: port");
        }
        if (!checkIfSupported(app, ip, port)) {
            return unsupportedVersion();
        }
        try {
            return clusterConfigService.getClusterUniversalState(app, ip, port)
                    .thenApply(Result::ofSuccess)
                    .get(CLUSTER_OP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            Throwable cause = extractCause(ex);
            LOGGER.error(FETCH_STATE_ERROR_LOG, cause);
            return errorResponse(cause);
        } catch (InterruptedException ex) {
            return onInterrupted(LOGGER, FETCH_STATE_ERROR_LOG, ex);
        } catch (TimeoutException ex) {
            LOGGER.error("Timeout after {}s when fetching cluster state, app={}, ip={}, port={}",
                    CLUSTER_OP_TIMEOUT_SECONDS, app, ip, port, ex);
            return Result.ofFail(Result.CODE_ERROR, CLUSTER_OP_TIMEOUT_MSG);
        } catch (Exception ex) {
            LOGGER.error(FETCH_STATE_ERROR_LOG, ex);
            return Result.ofFail(Result.CODE_ERROR, ex.getMessage());
        }
    }

    /**
     * 获取应用全部机器的集群 server 状态。
     *
     * @param app 应用名称
     * @return 集群 server 状态列表结果
     */
    @GetMapping("/server_state/{app}")
    public Result<List<AppClusterServerStateWrapVO>> apiGetClusterServerStateOfApp(@PathVariable String app) {
        if (StringUtil.isEmpty(app)) {
            return Result.ofFail(Result.CODE_ERROR, APP_EMPTY_MSG);
        }
        try {
            return clusterConfigService.getClusterUniversalState(app)
                    .thenApply(ClusterEntityUtils::wrapToAppClusterServerState)
                    .thenApply(Result::ofSuccess)
                    .get(CLUSTER_OP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            Throwable cause = extractCause(ex);
            LOGGER.error(FETCH_SERVER_STATE_ERROR_LOG, app, cause);
            return errorResponse(cause);
        } catch (InterruptedException ex) {
            return onInterruptedForApp(FETCH_SERVER_STATE_ERROR_LOG, app, ex);
        } catch (TimeoutException ex) {
            return onTimeoutForApp("fetching cluster server state", app, ex);
        } catch (Exception ex) {
            LOGGER.error(FETCH_SERVER_STATE_ERROR_LOG, app, ex);
            return Result.ofFail(Result.CODE_ERROR, ex.getMessage());
        }
    }

    /**
     * 获取应用全部机器的集群 token client 状态。
     *
     * @param app 应用名称
     * @return 集群 token client 状态列表结果
     */
    @GetMapping("/client_state/{app}")
    public Result<List<AppClusterClientStateWrapVO>> apiGetClusterClientStateOfApp(@PathVariable String app) {
        if (StringUtil.isEmpty(app)) {
            return Result.ofFail(Result.CODE_ERROR, APP_EMPTY_MSG);
        }
        try {
            return clusterConfigService.getClusterUniversalState(app)
                    .thenApply(ClusterEntityUtils::wrapToAppClusterClientState)
                    .thenApply(Result::ofSuccess)
                    .get(CLUSTER_OP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            Throwable cause = extractCause(ex);
            LOGGER.error(FETCH_CLIENT_STATE_ERROR_LOG, app, cause);
            return errorResponse(cause);
        } catch (InterruptedException ex) {
            return onInterruptedForApp(FETCH_CLIENT_STATE_ERROR_LOG, app, ex);
        } catch (TimeoutException ex) {
            return onTimeoutForApp("fetching cluster token client state", app, ex);
        } catch (Exception ex) {
            LOGGER.error(FETCH_CLIENT_STATE_ERROR_LOG, app, ex);
            return Result.ofFail(Result.CODE_ERROR, ex.getMessage());
        }
    }

    /**
     * 获取应用全部机器的通用集群状态（server 与 client）。
     *
     * @param app 应用名称
     * @return 通用集群状态列表结果
     */
    @GetMapping("/state/{app}")
    public Result<List<ClusterUniversalStatePairVO>> apiGetClusterStateOfApp(@PathVariable String app) {
        if (StringUtil.isEmpty(app)) {
            return Result.ofFail(Result.CODE_ERROR, APP_EMPTY_MSG);
        }
        try {
            return clusterConfigService.getClusterUniversalState(app)
                    .thenApply(Result::ofSuccess)
                    .get(CLUSTER_OP_TIMEOUT_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException ex) {
            Throwable cause = extractCause(ex);
            LOGGER.error(FETCH_APP_STATE_ERROR_LOG, app, cause);
            return errorResponse(cause);
        } catch (InterruptedException ex) {
            return onInterruptedForApp(FETCH_APP_STATE_ERROR_LOG, app, ex);
        } catch (TimeoutException ex) {
            return onTimeoutForApp("fetching cluster state", app, ex);
        } catch (Exception ex) {
            LOGGER.error(FETCH_APP_STATE_ERROR_LOG, app, ex);
            return Result.ofFail(Result.CODE_ERROR, ex.getMessage());
        }
    }

    /**
     * 判断异常是否表示目标 Sentinel 客户端不支持该命令。
     *
     * @param throwable 待判断的异常
     * @return 表示未知命令时返回 true，否则返回 false
     */
    private boolean isNotSupported(Throwable throwable) {
        return throwable instanceof CommandNotFoundException;
    }

    /**
     * 判断机器的客户端版本是否支持集群流控（{@code >= 1.4.0}）；
     * 机器信息不可用或出错时返回 true。
     *
     * @param app  应用名称
     * @param ip   机器 IP
     * @param port 机器端口
     * @return 支持集群流控返回 true，否则返回 false
     */
    private boolean checkIfSupported(String app, String ip, int port) {
        try {
            return Optional.ofNullable(appManagement.getDetailApp(app))
                    .flatMap(appInfo -> appInfo.getMachine(ip, port))
                    .flatMap(machine -> VersionUtils.parseVersion(machine.getVersion())
                            .map(version -> version.greaterOrEqual(MIN_SUPPORTED_VERSION)))
                    .orElse(true);
        } catch (Exception ex) {
            // 出错或无法获取机器信息时降级返回 true，同时记录告警便于排查
            LOGGER.warn("Failed to check cluster flow support for machine, app={}, ip={}, port={}",
                    app, ip, port, ex);
            return true;
        }
    }

    /**
     * 校验修改请求（app/ip/port/mode 及版本支持）；返回首个错误结果，校验通过返回 null。
     *
     * @param request 集群配置修改请求
     * @return 错误结果，校验通过返回 null
     */
    private Result<Boolean> checkValidRequest(ClusterModifyRequest request) {
        String app = request.getApp();
        String ip = request.getIp();
        Integer port = request.getPort();
        Integer mode = request.getMode();
        if (StringUtil.isEmpty(app)) {
            return Result.ofFail(Result.CODE_ERROR, "app cannot be empty");
        }
        if (StringUtil.isEmpty(ip)) {
            return Result.ofFail(Result.CODE_ERROR, "ip cannot be empty");
        }
        if (port == null || port <= 0 || port > MAX_PORT) {
            return Result.ofFail(Result.CODE_ERROR, "invalid port");
        }
        if (mode == null || mode < 0) {
            return Result.ofFail(Result.CODE_ERROR, INVALID_MODE_MSG);
        }
        if (!checkIfSupported(app, ip, port)) {
            return unsupportedVersion();
        }
        return null;
    }

    /**
     * 构造客户端版本不支持集群流控时的错误结果。
     *
     * @param <R> 结果数据类型
     * @return 版本不支持错误结果
     */
    private <R> Result<R> unsupportedVersion() {
        return Result.ofFail(CODE_UNSUPPORTED_CLIENT,
                "Sentinel client not supported for cluster flow control (unsupported version or dependency absent)");
    }

    /**
     * 恢复中断标记，使用占位符记录应用级异常日志并返回失败结果。
     *
     * @param messageTemplate 日志模板（含单个 {} 占位符）
     * @param app             应用名称
     * @param ex              中断异常
     * @param <T>             结果数据类型
     * @return 中断失败结果
     */
    private static <T> Result<T> onInterruptedForApp(String messageTemplate, String app, InterruptedException ex) {
        Thread.currentThread().interrupt();
        LOGGER.error(messageTemplate, app, ex);
        return Result.ofFail(Result.CODE_ERROR, ex.getMessage());
    }

    /**
     * 记录应用级集群操作超时日志并返回超时错误结果。
     *
     * @param operation 操作描述
     * @param app       应用名称
     * @param ex        超时异常
     * @param <T>       结果数据类型
     * @return 超时失败结果
     */
    private static <T> Result<T> onTimeoutForApp(String operation, String app, TimeoutException ex) {
        LOGGER.error("Timeout after {}s when {}, app={}", CLUSTER_OP_TIMEOUT_SECONDS, operation, app, ex);
        return Result.ofFail(Result.CODE_ERROR, CLUSTER_OP_TIMEOUT_MSG);
    }

    /**
     * 恢复中断标记，记录消息与异常并返回失败结果。
     *
     * @param log     日志记录器
     * @param message 失败提示消息
     * @param ex      中断异常
     * @param <T>     结果数据类型
     * @return 中断失败结果
     */
    public static <T> Result<T> onInterrupted(Logger log, String message, InterruptedException ex) {
        Thread.currentThread().interrupt();
        log.error(message, ex);
        return Result.ofFail(Result.CODE_ERROR, ex.getMessage());
    }

}
