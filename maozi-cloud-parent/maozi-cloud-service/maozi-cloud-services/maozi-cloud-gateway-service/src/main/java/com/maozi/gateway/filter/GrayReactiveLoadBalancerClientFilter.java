package com.maozi.gateway.filter;

import com.maozi.discovery.config.GrayRoundRobinLoadBalancer;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultRequest;
import org.springframework.cloud.client.loadbalancer.LoadBalancerUriTools;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.Response;
import org.springframework.cloud.gateway.config.GatewayLoadBalancerProperties;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.ReactiveLoadBalancerClientFilter;
import org.springframework.cloud.gateway.support.DelegatingServiceInstance;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

import static org.springframework.cloud.gateway.support.ServerWebExchangeUtils.GATEWAY_SCHEME_PREFIX_ATTR;

/**
 * 灰度发布响应式负载均衡客户端过滤器
 * <p>
 * 继承 {@link ReactiveLoadBalancerClientFilter}，将负载均衡策略替换为
 * {@link GrayRoundRobinLoadBalancer} 以按请求头灰度标识轮询选点；沿用父类顺序常量
 * {@code LOAD_BALANCER_CLIENT_FILTER_ORDER}（10150），在路由转发前完成实例选择。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class GrayReactiveLoadBalancerClientFilter extends ReactiveLoadBalancerClientFilter {

    /** 负载均衡 URI 协议 scheme */
    private static final String SCHEME_LB = "lb";

    /** 负载均衡器缓存的初始容量（按网关路由的微服务数量预估） */
    private static final int LOAD_BALANCER_CACHE_INITIAL_CAPACITY = 16;

    /** 负载均衡客户端工厂，用于获取服务实例列表 */
    private final LoadBalancerClientFactory grayClientFactory;

    /**
     * 各服务的灰度轮询负载均衡器缓存，键为服务ID。
     * 轮询位置保存在负载均衡器实例内部，必须跨请求复用同一实例才能实现轮询
     */
    private final Map<String, GrayRoundRobinLoadBalancer> loadBalancerCache =
            new ConcurrentHashMap<>(LOAD_BALANCER_CACHE_INITIAL_CAPACITY);

    /**
     * 构造灰度负载均衡过滤器。
     *
     * @param clientFactory 负载均衡客户端工厂
     * @param properties    网关负载均衡属性配置
     */
    public GrayReactiveLoadBalancerClientFilter(LoadBalancerClientFactory clientFactory,
            GatewayLoadBalancerProperties properties) {
        super(clientFactory, properties);
        this.grayClientFactory = clientFactory;
    }

    /**
     * 对 lb 协议路由执行灰度负载均衡选点并重构目标请求 URL，非 lb 路由直接放行
     *
     * @param exchange 服务端 Web 交换上下文
     * @param chain    网关过滤器链
     * @return 过滤器链执行结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        URI url = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
        if (Objects.isNull(url)) {
            return chain.filter(exchange);
        }

        String schemePrefix = exchange.getAttribute(GATEWAY_SCHEME_PREFIX_ATTR);
        String scheme = url.getScheme();

        // 非 lb 协议路由直接放行
        boolean isLoadBalancerRoute = SCHEME_LB.equals(scheme) || SCHEME_LB.equals(schemePrefix);
        if (!isLoadBalancerRoute) {
            return chain.filter(exchange);
        }

        // 记录原始请求 URL，并经灰度负载均衡器选择目标实例
        ServerWebExchangeUtils.addOriginalRequestUrl(exchange, url);

        return this.choose(exchange).doOnNext(response -> {

            if (!response.hasServer()) {
                throw NotFoundException.create(true, "服务不存在");
            }

            URI uri = exchange.getRequest().getURI();

            String overrideScheme = null;
            if (schemePrefix != null) {
                overrideScheme = scheme;
            }

            // 基于选中实例重构实际请求 URL 并写回 Exchange 属性
            DelegatingServiceInstance serviceInstance =
                    new DelegatingServiceInstance(response.getServer(), overrideScheme);
            URI requestUrl = this.reconstructURI(serviceInstance, uri);
            exchange.getAttributes().put(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR, requestUrl);

        }).then(chain.filter(exchange));

    }

    /**
     * 从缓存获取对应服务的 {@link GrayRoundRobinLoadBalancer} 实例并选择目标服务节点
     *
     * @param exchange 服务端 Web 交换上下文
     * @return 包含选中服务实例的响应 Mono；请求 URL 属性缺失时返回空 Mono
     */
    private Mono<Response<ServiceInstance>> choose(ServerWebExchange exchange) {
        URI uri = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
        if (Objects.isNull(uri)) {
            return Mono.empty();
        }

        // 按服务 ID 缓存负载均衡器：避免每次新建实例导致轮询位置重置、退化为随机
        GrayRoundRobinLoadBalancer loadBalancer = loadBalancerCache.computeIfAbsent(uri.getHost(),
                serviceId -> new GrayRoundRobinLoadBalancer(
                        grayClientFactory.getLazyProvider(serviceId, ServiceInstanceListSupplier.class)));

        return loadBalancer.choose(this.createRequest(exchange));
    }

    /**
     * 将 HTTP 请求头封装为负载均衡请求，供灰度负载均衡器读取灰度标识
     *
     * @param exchange 服务端 Web 交换上下文
     * @return 包含 HTTP 请求头的负载均衡请求
     */
    private Request<?> createRequest(ServerWebExchange exchange) {
        HttpHeaders headers = exchange.getRequest().getHeaders();
        return new DefaultRequest<>(headers);
    }

    /**
     * 将原始请求 URI 的主机和端口替换为实际服务实例地址
     *
     * @param serviceInstance 目标服务实例
     * @param original        原始请求 URI
     * @return 重构后的请求 URI
     */
    @Override
    protected URI reconstructURI(ServiceInstance serviceInstance, URI original) {
        return LoadBalancerUriTools.reconstructURI(serviceInstance, original);
    }

}
