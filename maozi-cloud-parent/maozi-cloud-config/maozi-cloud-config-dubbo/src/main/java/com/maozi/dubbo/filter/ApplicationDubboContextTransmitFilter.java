package com.maozi.dubbo.filter;

import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.context.TestFlowContext;
import com.maozi.common.context.TraceIdContext;
import com.maozi.common.context.VersionContext;
import org.apache.commons.lang3.StringUtils;
import org.apache.dubbo.rpc.Filter;
import org.apache.dubbo.rpc.Invocation;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.Result;
import org.apache.dubbo.rpc.RpcContext;
import org.apache.dubbo.rpc.RpcContextAttachment;
import org.apache.dubbo.rpc.RpcException;

/**
 * Dubbo 消费端链路上下文传递过滤器
 * <p>
 * 发起 RPC 调用时将当前线程的版本号、测试流量标记、用户信息及链路追踪 ID 写入 RPC 附件，
 * 与提供者端 {@link ApplicationDubboContextLoadFilter} 配合实现跨服务上下文传播。
 * 通过 Dubbo SPI 加载。
 * </p>
 *
 * @author maozi
 * @date 2026/11/13
 * @see ApplicationDubboContextLoadFilter
 * @see Filter
 */
public class ApplicationDubboContextTransmitFilter implements Filter {

    /**
     * 拦截 Dubbo 消费端调用，将当前线程的链路上下文信息写入 RPC 附件，
     * 随请求传递到服务提供者端
     *
     * @param invoker    Dubbo 调用器，封装了被调用的远程服务信息
     * @param invocation 调用信息，包含方法名、参数类型、参数值等
     * @return 调用结果 {@link Result}，包含远程服务的返回值或异常信息
     * @throws RpcException RPC 调用异常
     */
    @Override
    public Result invoke(Invoker<?> invoker, Invocation invocation) throws RpcException {

        // 将当前线程的链路上下文写入客户端 RPC 附件，透传至服务提供者
        RpcContextAttachment clientAttachment = RpcContext.getClientAttachment();

        clientAttachment.setAttachment(VersionContext.KEY, VersionContext.CONTEXT.get());

        clientAttachment.setAttachment(TestFlowContext.KEY, TestFlowContext.CONTEXT.get());

        // 存在登录用户时写入用户信息 JSON
        String currentUserInfoJson = CurrentUserInfoContext.CONTEXT.getJson();
        if (StringUtils.isNotEmpty(currentUserInfoJson)) {
            clientAttachment.setAttachment(CurrentUserInfoContext.KEY, currentUserInfoJson);
        }

        clientAttachment.setAttachment(TraceIdContext.KEY, TraceIdContext.CONTEXT.get());

        return invoker.invoke(invocation);

    }

}
