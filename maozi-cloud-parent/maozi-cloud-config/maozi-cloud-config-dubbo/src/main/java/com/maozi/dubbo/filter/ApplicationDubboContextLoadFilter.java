package com.maozi.dubbo.filter;

import com.maozi.common.context.AbstractRequestContextHolder;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.context.TestFlowContext;
import com.maozi.common.context.TraceIdContext;
import com.maozi.common.context.VersionContext;
import org.apache.dubbo.rpc.Filter;
import org.apache.dubbo.rpc.Invocation;
import org.apache.dubbo.rpc.Invoker;
import org.apache.dubbo.rpc.Result;
import org.apache.dubbo.rpc.RpcContext;
import org.apache.dubbo.rpc.RpcContextAttachment;
import org.apache.dubbo.rpc.RpcException;

/**
 * Dubbo 服务端链路上下文设置过滤器
 * <p>
 * 在 Dubbo 服务提供者端接收请求时，从 RPC 附件中提取消费者传递的版本号、
 * 测试流量标记、当前登录用户信息和链路追踪 ID，设置到当前线程的对应上下文；
 * 请求处理完成后在 finally 块中清理线程上下文，防止线程池复用时数据泄漏。
 * 通过 Dubbo SPI 机制加载，需在 resources/META-INF/dubbo 目录下配置。
 * </p>
 *
 * @author maozi
 * @date 2026/11/13
 * @see ApplicationDubboContextTransmitFilter
 * @see Filter
 */
public class ApplicationDubboContextLoadFilter implements Filter {

    /**
     * 拦截 Dubbo 服务端调用，从 RPC 附件恢复线程上下文并在调用结束后统一清理
     * <p>
     * 上下文初始化与目标调用均处于 try-finally 保护内，避免初始化中途异常或业务异常导致线程上下文泄漏。
     * </p>
     *
     * @param invoker    Dubbo 调用器
     * @param invocation 调用信息
     * @return 调用结果 {@link Result}
     * @throws RpcException RPC 调用异常
     */
    @Override
    public Result invoke(Invoker<?> invoker, Invocation invocation) throws RpcException {

        RpcContextAttachment serverAttachment = RpcContext.getServerAttachment();

        try {

            // 从服务端 RPC 附件恢复版本号、测试流量、用户信息（反序列化 JSON）及追踪 ID（同步写入 MDC）
            VersionContext.CONTEXT.set(serverAttachment.getAttachment(VersionContext.KEY));

            TestFlowContext.CONTEXT.set(serverAttachment.getAttachment(TestFlowContext.KEY));

            CurrentUserInfoContext.CONTEXT.set(serverAttachment.getAttachment(CurrentUserInfoContext.KEY));

            TraceIdContext.CONTEXT.set(serverAttachment.getAttachment(TraceIdContext.KEY));

            return invoker.invoke(invocation);

        } finally {
            // 统一清理线程上下文，防止线程池复用导致数据泄漏
            AbstractRequestContextHolder.clearContext();
        }

    }

}
