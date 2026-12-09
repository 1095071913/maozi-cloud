package com.maozi.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Map;

/**
 * 重试时恢复 lb:// 地址的负载均衡重选过滤器。
 * <p>
 * 首次请求记录原始 lb:// 地址；重试时将已被替换的具体节点地址恢复为 lb://，
 * 让 ReactiveLoadBalancerClientFilter 重新选节点（轮询），实现 A 不可用时重试到 B。
 * </p>
 *
 * @author maozi
 * @date 2026/09/29
 */
@Component
public class RetryReselectInstanceFilter implements GlobalFilter, Ordered {

    /** 本 exchange 首次解析前的 lb 地址 */
    public static final String ORIGINAL_LB_URL_ATTR = "gatewayOriginalLbUrl";

    /** 负载均衡 URI 协议 scheme */
    private static final String SCHEME_LB = "lb";

    /** 过滤器顺序：须小于负载均衡过滤器（10150），大于 Retry（2） */
    private static final int FILTER_ORDER = 10140;

    /**
     * 返回过滤器执行顺序（10140：介于 Retry 的 2 与负载均衡过滤器的 10150 之间）
     *
     * @return 过滤器顺序值
     */
    @Override
    public int getOrder() {
        return FILTER_ORDER;
    }

    /**
     * 首次请求记录原始 lb:// 地址，重试时将已解析的具体节点地址恢复为原始 lb:// 地址
     *
     * @param exchange 当前请求上下文
     * @param chain 过滤器链
     * @return 过滤器链执行结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        URI url = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);

        Map<String, Object> attributes = exchange.getAttributes();

        URI originalLbUrl = exchange.getAttribute(ORIGINAL_LB_URL_ATTR);

        if (url != null && SCHEME_LB.equals(url.getScheme())) {
            // 首次尝试：负载均衡尚未解析，保存原始 lb:// 地址
            attributes.put(ORIGINAL_LB_URL_ATTR, url);

        } else if (url != null && originalLbUrl != null) {
            // 重试场景：地址已被替换为具体节点，恢复为 lb:// 供负载均衡过滤器轮询重选下一个节点
            attributes.put(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR, originalLbUrl);
        }
        return chain.filter(exchange);
    }
}
