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
package com.alibaba.csp.sentinel.dashboard.util;

import com.alibaba.csp.sentinel.cluster.ClusterStateManager;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.ClusterClientInfoVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.ClusterGroupEntity;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.ConnectionGroupVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.AppClusterClientStateWrapVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.AppClusterServerStateWrapVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.ClusterClientStateVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.ClusterServerStateVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.ClusterStateSimpleEntity;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.ClusterUniversalStatePairVO;
import com.alibaba.csp.sentinel.dashboard.domain.cluster.state.ClusterUniversalStateVO;
import com.alibaba.csp.sentinel.util.StringUtil;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 将集群通用状态 VO 封装为应用级服务端/客户端状态与集群分组的工具类。
 *
 * @author Eric Zhao
 * @date 2026/11/22
 * @since 1.4.1
 */
public final class ClusterEntityUtils {

    /** 地址（ip:port）中 ip 与端口之间的分隔符。 */
    private static final String ADDRESS_SEPARATOR = ":";

    /** 取不到 IP 时返回的空串。 */
    private static final String IP_NOT_FOUND = "";

    /**
     * 将机器状态封装为应用级 Token 服务端状态：先处理运行在本应用机器上的
     * Token 服务端（含连接数），再处理从客户端配置推断出的外部 Token 服务端
     * （标记为不属于本应用）。
     *
     * @param list 应用内各机器的集群通用状态列表
     * @return 应用级 Token 服务端状态列表
     */
    public static List<AppClusterServerStateWrapVO> wrapToAppClusterServerState(
            List<ClusterUniversalStatePairVO> list) {
        if (list == null || list.isEmpty()) {
            return new ArrayList<>();
        }
        int listSize = list.size();
        int initialCapacity = (int) (listSize / 0.75F + 1.0F);
        Map<String, AppClusterServerStateWrapVO> map = new HashMap<>(initialCapacity);
        Set<String> tokenServerSet = new HashSet<>(initialCapacity);
        // 首轮遍历同步收集客户端状态，供下方识别外部 Token 服务端
        List<ClusterUniversalStateVO> clientStates = new ArrayList<>(listSize);
        // 处理属于本应用的 Token 服务端
        for (ClusterUniversalStatePairVO stateVO : list) {
            ClusterUniversalStateVO state = stateVO.getState();
            if (state == null) {
                continue;
            }

            // 机器未返回模式信息（如客户端版本不支持）时无法判断模式，跳过
            ClusterStateSimpleEntity stateInfo = state.getStateInfo();
            if (stateInfo == null) {
                continue;
            }

            Integer mode = stateInfo.getMode();

            if (Objects.equals(mode, ClusterStateManager.CLUSTER_SERVER)) {
                String ip = stateVO.getIp();
                String serverId = ip + MachineUtils.MACHINE_ID_SEPARATOR + stateVO.getCommandPort();
                ClusterServerStateVO serverStateVO = state.getServer();
                Integer serverStatePort = serverStateVO.getPort();
                map.computeIfAbsent(serverId, v -> {
                    List<ConnectionGroupVO> connections = serverStateVO.getConnection();
                    int connectedCount = connections == null ? 0
                            : connections.stream()
                            .mapToInt(ConnectionGroupVO::getConnectedCount)
                            .sum();
                    return new AppClusterServerStateWrapVO()
                            .setId(serverId)
                            .setIp(ip)
                            .setPort(serverStatePort)
                            .setState(serverStateVO)
                            .setBelongToApp(true)
                            .setConnectedCount(connectedCount);
                });
                tokenServerSet.add(ip + ADDRESS_SEPARATOR + serverStatePort);
            } else if (Objects.equals(mode, ClusterStateManager.CLUSTER_CLIENT)) {
                clientStates.add(state);
            }
        }
        // 处理来自其他应用的 Token 服务端
        for (ClusterUniversalStateVO state : clientStates) {
            ClusterClientStateVO clientState = state.getClient();
            if (clientState == null) {
                continue;
            }
            ClusterClientInfoVO clientConfig = clientState.getClientConfig();
            if (clientConfig == null) {
                continue;
            }
            String serverIp = clientConfig.getServerHost();
            Integer serverPort = clientConfig.getServerPort();
            // 外部 Token 服务端地址缺失或非法时跳过
            if (StringUtil.isBlank(serverIp) || serverPort == null || serverPort <= 0) {
                continue;
            }
            if (tokenServerSet.contains(serverIp + ADDRESS_SEPARATOR + serverPort)) {
                continue;
            }
            // 无法直接获取外部 Token 服务端的命令端口
            String serverId = serverIp + ADDRESS_SEPARATOR + serverPort;
            map.computeIfAbsent(serverId, v -> new AppClusterServerStateWrapVO()
                    .setId(serverId)
                    .setIp(serverIp)
                    .setPort(serverPort)
                    .setBelongToApp(false)
            );
        }
        return new ArrayList<>(map.values());
    }

    /**
     * 将机器状态封装为应用级 Token 客户端状态，每台运行在 Token 客户端模式的机器生成一个条目。
     *
     * @param list 应用内各机器的集群通用状态列表
     * @return 应用级 Token 客户端状态列表
     */
    public static List<AppClusterClientStateWrapVO> wrapToAppClusterClientState(
            List<ClusterUniversalStatePairVO> list) {
        if (list == null || list.isEmpty()) {
            return new ArrayList<>();
        }
        Map<String, AppClusterClientStateWrapVO> map = new HashMap<>((int) (list.size() / 0.75F + 1.0F));
        for (ClusterUniversalStatePairVO stateVO : list) {
            ClusterUniversalStateVO state = stateVO.getState();
            if (state == null) {
                continue;
            }

            // 机器未返回模式信息（如客户端版本不支持）时无法判断模式，跳过
            ClusterStateSimpleEntity stateInfo = state.getStateInfo();
            if (stateInfo == null) {
                continue;
            }

            Integer mode = stateInfo.getMode();

            if (Objects.equals(mode, ClusterStateManager.CLUSTER_CLIENT)) {
                String ip = stateVO.getIp();
                Integer commandPort = stateVO.getCommandPort();
                String clientId = ip + MachineUtils.MACHINE_ID_SEPARATOR + commandPort;
                ClusterClientStateVO clientStateVO = state.getClient();
                map.computeIfAbsent(clientId, v -> new AppClusterClientStateWrapVO()
                        .setId(clientId)
                        .setIp(ip)
                        .setState(clientStateVO)
                        .setCommandPort(commandPort)
                );
            }
        }
        return new ArrayList<>(map.values());
    }

    /**
     * 将机器状态按 Token 服务端地址分组为集群分组：每台服务端机器创建一个分组，
     * 随后把每个 Token 客户端加入其指向服务端的分组（服务端不在机器列表中时隐式创建分组）。
     *
     * @param list 应用内各机器的集群通用状态列表
     * @return 集群分组实体列表
     */
    public static List<ClusterGroupEntity> wrapToClusterGroup(List<ClusterUniversalStatePairVO> list) {
        if (list == null || list.isEmpty()) {
            return new ArrayList<>();
        }
        int listSize = list.size();
        Map<String, ClusterGroupEntity> map = new HashMap<>((int) (listSize / 0.75F + 1.0F));
        // 首轮先建立服务端分组并暂存客户端绑定信息，待全部服务端就绪后再挂载
        List<ClientBinding> pendingClients = new ArrayList<>(listSize);
        for (ClusterUniversalStatePairVO stateVO : list) {
            ClusterUniversalStateVO state = stateVO.getState();
            if (state == null) {
                continue;
            }

            // 机器未返回模式信息（如客户端版本不支持）时无法判断模式，跳过
            ClusterStateSimpleEntity stateInfo = state.getStateInfo();
            if (stateInfo == null) {
                continue;
            }

            Integer mode = stateInfo.getMode();
            if (Objects.equals(mode, ClusterStateManager.CLUSTER_SERVER)) {
                ClusterServerStateVO serverStateVO = state.getServer();
                if (serverStateVO == null) {
                    continue;
                }
                Integer port = serverStateVO.getPort();
                if (port == null || port <= 0) {
                    continue;
                }
                String ip = stateVO.getIp();
                String serverAddress = getIp(ip);
                String targetAddress = serverAddress + ADDRESS_SEPARATOR + port;
                map.computeIfAbsent(targetAddress, v -> {
                    ClusterGroupEntity group = new ClusterGroupEntity();
                    group.setBelongToApp(true);
                    group.setMachineId(ip + MachineUtils.MACHINE_ID_SEPARATOR + stateVO.getCommandPort());
                    group.setIp(ip);
                    group.setPort(port);
                    return group;
                });
            } else if (Objects.equals(mode, ClusterStateManager.CLUSTER_CLIENT)) {
                ClusterClientStateVO targetClientState = state.getClient();
                if (targetClientState == null) {
                    continue;
                }
                ClusterClientInfoVO targetClientConfig = targetClientState.getClientConfig();
                if (targetClientConfig == null) {
                    continue;
                }
                String targetServer = targetClientConfig.getServerHost();
                Integer targetPort = targetClientConfig.getServerPort();
                if (StringUtil.isBlank(targetServer) || targetPort == null || targetPort <= 0) {
                    continue;
                }
                String clientId = stateVO.getIp() + MachineUtils.MACHINE_ID_SEPARATOR + stateVO.getCommandPort();
                pendingClients.add(new ClientBinding(targetServer, targetPort, clientId));
            }
        }
        // 待全部服务端分组建立完毕后再挂载客户端，确保本应用服务端
        // 优先保留带命令端口的 machineId
        for (ClientBinding pendingClient : pendingClients) {
            String targetServer = pendingClient.targetServer;
            Integer targetPort = pendingClient.targetPort;
            String targetAddress = targetServer + ADDRESS_SEPARATOR + targetPort;
            ClusterGroupEntity group = map.computeIfAbsent(targetAddress, v -> {
                ClusterGroupEntity serverGroup = new ClusterGroupEntity();
                serverGroup.setBelongToApp(true);
                serverGroup.setMachineId(targetServer);
                serverGroup.setIp(targetServer);
                serverGroup.setPort(targetPort);
                return serverGroup;
            });
            group.getClientSet().add(pendingClient.clientId);
        }
        return new ArrayList<>(map.values());
    }

    /**
     * 返回 {@code ip:port} 字符串的 IP 部分，不含冒号时返回整个字符串。
     *
     * @param str IP 或 {@code ip:port} 格式字符串
     * @return 提取出的 IP；取不到时返回空串
     */
    private static String getIp(String str) {
        if (!str.contains(ADDRESS_SEPARATOR)) {
            return str;
        }
        String[] segments = str.split(ADDRESS_SEPARATOR);

        // 按 split 结果做索引访问前先校验长度：字符串仅由分隔符组成（如 ":"）时
        // 结果为空数组
        return segments.length > 0 ? segments[0] : IP_NOT_FOUND;
    }

    /** 私有构造方法，防止实例化。 */
    private ClusterEntityUtils() {}

    /**
     * 待挂载到 Token 服务端分组的客户端绑定信息（首轮遍历暂存，避免二次遍历重复取值）。
     *
     * @author maozi
     * @date 2026/12/19
     */
    private static final class ClientBinding {
        /** 目标服务端主机地址。 */
        private final String targetServer;
        /** 目标服务端端口。 */
        private final Integer targetPort;
        /** 客户端机器标识（ip@commandPort）。 */
        private final String clientId;

        /**
         * 构造客户端绑定信息。
         *
         * @param targetServer 目标服务端主机地址
         * @param targetPort   目标服务端端口
         * @param clientId     客户端机器标识（{@code ip@commandPort}）
         */
        private ClientBinding(String targetServer, Integer targetPort, String clientId) {
            this.targetServer = targetServer;
            this.targetPort = targetPort;
            this.clientId = clientId;
        }
    }
}
