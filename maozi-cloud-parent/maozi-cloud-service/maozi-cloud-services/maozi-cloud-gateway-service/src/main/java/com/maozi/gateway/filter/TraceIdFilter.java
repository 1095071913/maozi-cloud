package com.maozi.gateway.filter;

import com.maozi.common.ObjectUtil;
import com.maozi.common.context.TraceIdContext;
import com.maozi.gateway.utils.WebUtil;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 链路追踪 ID 全局过滤器。
 * <p>
 * 在网关入口处生成或继承请求头 {@link TraceIdContext#KEY} 中的链路追踪 ID 并
 * 注入下游路由请求头，实现网关到微服务的全链路追踪。当 OpenTelemetry 未生成
 * 有效 Span（traceId 为占位值）时采用自定义策略：优先复用请求头已有的 traceId，
 * 缺失时生成 UUID。
 * </p>
 * <p>
 * 注意：本过滤器只改写请求头，不向 ThreadLocal/MDC 写入 traceId。
 * 过滤器链是响应式链路，写入与清理可能发生在不同线程，跨线程使用 ThreadLocal 会造成残留；
 * 需要 traceId 的日志点（请求日志、响应日志、异常处理）各自从请求头解析并在同步代码块内就地写入、清理 MDC。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class TraceIdFilter implements GlobalFilter, Ordered {

    /**
     * 过滤器核心逻辑。
     * <p>
     * 1. 判断 OpenTelemetry 是否已存在有效链路追踪；
     * 2. 若不存在，则复用或生成 traceId，并写入请求头供下游路由服务延续链路。
     * </p>
     *
     * @param exchange 服务端 Web 交换上下文
     * @param chain    网关过滤器链
     * @return 过滤器链执行结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        // 解析自定义链路追踪 ID：OpenTelemetry 已接管时返回 null，直接放行
        ServerHttpRequest request = exchange.getRequest();
        String traceId = WebUtil.resolveTraceId(request);
        if (ObjectUtil.isNull(traceId)) {
            return chain.filter(exchange);
        }

        // 将 traceId 写入请求头，供下游路由服务延续链路
        ServerHttpRequest mutatedRequest = request.mutate()
                .header(TraceIdContext.KEY, traceId)
                .build();

        return chain.filter(exchange.mutate().request(mutatedRequest).build());

    }

    /**
     * 获取过滤器执行顺序。
     * <p>
     * 设置为 HIGHEST_PRECEDENCE，确保在请求进入网关的第一时间建立链路追踪上下文，
     * 使后续过滤器（如请求日志记录）的日志可关联到 traceId。
     * </p>
     *
     * @return 过滤器顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

}
