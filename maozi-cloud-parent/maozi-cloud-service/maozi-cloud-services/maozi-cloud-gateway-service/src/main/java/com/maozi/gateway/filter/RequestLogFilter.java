package com.maozi.gateway.filter;

import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.enums.LogCommonTypeEnum;
import com.maozi.gateway.config.ServerHttpResponseAgent;
import com.maozi.gateway.utils.WebUtils;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 请求日志全局过滤器。
 * <p>
 * 在网关层面收集每个请求的基本信息（IP、类型、URL、方法），
 * 并通过 {@link ServerHttpResponseAgent} 代理响应对象，
 * 在响应返回时由代理统一输出网关请求日志。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class RequestLogFilter implements GlobalFilter, Ordered {

    /** 入口日志 Map 的初始容量 */
    private static final int LOG_MAP_INITIAL_CAPACITY = 8;

    /**
     * 收集请求基本信息并用 {@link ServerHttpResponseAgent} 包装响应，在响应写入时统一记录日志
     *
     * @param exchange 服务端 Web 交换上下文
     * @param chain    网关过滤器链
     * @return 过滤器链执行结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        Map<String, String> logs = new LinkedHashMap<>(LOG_MAP_INITIAL_CAPACITY);
        ServerHttpRequest request = exchange.getRequest();

        // 收集请求基本信息，交由 ServerHttpResponseAgent 在响应阶段统一输出日志
        logs.put(LogTagConstants.IP, WebUtils.getRequestHost(request));
        logs.put(LogTagConstants.TYPE, LogCommonTypeEnum.GATEWAY.getDesc());
        logs.put(LogTagConstants.URL, request.getURI().toString());
        logs.put(LogTagConstants.METHOD, Objects.requireNonNull(request.getMethod()).toString());

        return chain.filter(exchange.mutate()
                .response(new ServerHttpResponseAgent(logs, exchange.getResponse(), request))
                .build());

    }

    /**
     * 返回过滤器执行顺序：排在最高优先级之后第 1 位，确保先于业务与路由过滤器包装响应
     *
     * @return 过滤器顺序值
     */
    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 1;
    }

}
