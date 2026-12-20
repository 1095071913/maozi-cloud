package com.maozi.dubbo.router;

import com.maozi.common.CollectionUtils;
import com.maozi.common.context.VersionContext;
import com.maozi.dubbo.provider.ProviderFirstParams;
import org.apache.commons.lang3.StringUtils;
import org.apache.dubbo.common.URL;
import org.apache.dubbo.rpc.Invocation;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.RpcException;
import org.apache.dubbo.rpc.cluster.router.AbstractRouter;
import org.apache.dubbo.rpc.cluster.router.RouterResult;

import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Dubbo 灰度路由器
 * <p>
 * 根据 {@link VersionContext} 中的请求版本号，优先路由至 {@code application.version}
 * 匹配的灰度实例，无匹配节点时回退至默认主版本实例。由 {@link RouterFactory} 通过 SPI 创建。
 * </p>
 *
 * @author maozi
 * @date 2026/11/13
 * @see AbstractRouter
 * @see RouterFactory
 * @see VersionContext
 */
public class GrayRouter extends AbstractRouter {

    /**
     * 根据请求版本号将可用服务实例分为灰度节点和主版本节点两组，
     * 优先返回灰度节点列表，若无灰度节点则返回主版本节点列表
     *
     * @param invokers           可用的服务调用者列表，包含所有已注册的服务实例
     * @param url                服务 URL，包含服务接口、分组、版本等元数据
     * @param invocation         调用信息，包含方法名、参数类型、参数值等
     * @param needToPrintMessage 是否需要打印路由信息（用于调试和日志）
     * @param <T>                服务接口类型
     * @return {@link RouterResult} 包含路由后的服务调用者列表
     * @throws RpcException RPC 调用异常
     */
    @Override
    public <T> RouterResult<Invoker<T>> route(List<Invoker<T>> invokers, URL url, Invocation invocation,
            boolean needToPrintMessage) throws RpcException {

        // 无可用实例时直接返回空路由结果，避免空指针及无效分组分配
        if (CollectionUtils.isEmpty(invokers)) {
            return new RouterResult<>(Collections.emptyList());
        }

        String version = VersionContext.CONTEXT.get();

        // 按实例数预分配容量，分别收集主版本兜底节点与灰度匹配节点
        int invokerSize = invokers.size();
        List<Invoker<T>> mainApplicationClients = CollectionUtils.newArrayList(invokerSize);
        List<Invoker<T>> grayApplicationClients = CollectionUtils.newArrayList(invokerSize);

        boolean hasVersion = StringUtils.isNotBlank(version);

        // 遍历可用实例，按 application.version 分组
        invokers.forEach(invoker -> {

            String clientApplicationVersion =
                    invoker.getUrl().getParameter(ProviderFirstParams.APPLICATION_VERSION_KEY);

            // 命中请求版本归入灰度节点
            if (hasVersion && Objects.equals(version, clientApplicationVersion)) {
                grayApplicationClients.add(invoker);
            }

            // 默认版本归入主版本兜底节点
            if (VersionContext.APPLICATION_DEFAULT_VERSION.equals(clientApplicationVersion)) {
                mainApplicationClients.add(invoker);
            }

        });

        // 优先返回灰度节点，无匹配节点时回退主版本节点
        return new RouterResult<>(CollectionUtils.isNotEmpty(grayApplicationClients)
                ? grayApplicationClients : mainApplicationClients);

    }

}
