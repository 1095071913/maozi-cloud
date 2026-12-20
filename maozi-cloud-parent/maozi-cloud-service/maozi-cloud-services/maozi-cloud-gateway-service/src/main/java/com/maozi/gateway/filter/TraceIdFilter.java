package com.maozi.gateway.filter;

import com.maozi.common.ObjectUtils;
import com.maozi.common.context.TraceIdContext;
import com.maozi.gateway.utils.WebUtils;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 链路追踪 ID 全局过滤器
 * <p>
 * 当 OpenTelemetry 未生成有效 Span 时，复用或生成 {@link TraceIdContext#KEY} 并写入下游请求头。
 * 本过滤器不操作 ThreadLocal/MDC，避免响应式链路跨线程造成残留；各日志与异常处理点
 * 在同步代码块内自行从请求头解析并清理 MDC。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class TraceIdFilter implements GlobalFilter, Ordered {

    /**
     * OpenTelemetry 未接管链路追踪时，将解析或生成的 traceId 写入下游请求头
     *
     * @param exchange 服务端 Web 交换上下文
     * @param chain    网关过滤器链
     * @return 过滤器链执行结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        // OpenTelemetry 已接管时返回 null，直接放行
        ServerHttpRequest request = exchange.getRequest();
        String traceId = WebUtils.resolveTraceId(request);
        if (ObjectUtils.isNull(traceId)) {
            return chain.filter(exchange);
        }

        // 写入请求头供下游路由服务延续链路
        ServerHttpRequest mutatedRequest = request.mutate()
                .header(TraceIdContext.KEY, traceId)
                .build();

        return chain.filter(exchange.mutate().request(mutatedRequest).build());

    }

    /**
     * 返回最高优先级，确保在日志等后续过滤器执行前注入 traceId 请求头
     *
     * @return 过滤器顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

}
