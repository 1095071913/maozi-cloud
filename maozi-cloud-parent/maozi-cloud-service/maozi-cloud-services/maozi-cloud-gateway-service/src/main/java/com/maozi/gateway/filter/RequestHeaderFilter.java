package com.maozi.gateway.filter;

import com.maozi.common.context.CurrentUserInfoContext;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * 请求头安全过滤全局过滤器
 * <p>
 * {@link CurrentUserInfoContext#KEY}（{@code X-CurrentUserInfo}）仅用于内部服务间透传用户身份。
 * 本过滤器在请求进入网关时第一时间清除外部携带的该请求头，防止外部伪造身份，
 * 确保下游服务仅经认证鉴权后获取真实用户信息。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class RequestHeaderFilter implements GlobalFilter, Ordered {

    /**
     * 移除外部请求中的 {@link CurrentUserInfoContext#KEY} 请求头后继续执行过滤器链
     *
     * @param exchange 服务端 Web 交换上下文
     * @param chain    网关过滤器链
     * @return 过滤器链执行结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                .headers(headers -> headers.remove(CurrentUserInfoContext.KEY))
                .build();

        return chain.filter(exchange.mutate().request(mutatedRequest).build());

    }

    /**
     * 返回最高优先级，确保先于其他过滤器清除敏感请求头
     *
     * @return 过滤器顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

}
