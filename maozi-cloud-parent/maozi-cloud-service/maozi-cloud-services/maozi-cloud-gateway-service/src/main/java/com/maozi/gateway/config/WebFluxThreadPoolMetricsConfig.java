package com.maozi.gateway.config;

import com.maozi.common.constant.SymbolConstants;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.web.embedded.netty.NettyReactiveWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import reactor.core.scheduler.Schedulers;

/**
 * WebFlux 线程池监控指标配置
 * <p>
 * 网关基于 WebFlux/Netty，线程模型为事件循环（reactor-http-nio）而非传统线程池，
 * 相关指标默认均未开启，此处显式启用两部分：
 * <ul>
 *     <li>Reactor 调度器指标：{@link Schedulers#enableMetrics()} 开启后，
 *     parallel / single / boundedElastic 等调度线程池以 executor_* 指标暴露（name 标签区分调度器）</li>
 *     <li>Netty EventLoop 指标：{@code HttpServer.metrics(true, uriMapper)} 开启后，
 *     reactor.netty.eventloop.pending.tasks（事件循环待处理任务数，饱和度核心信号）
 *     与 reactor.netty.tcp.* 连接指标随 channel 建立自动注册；
 *     uriMapper 必须做路径模板归一化，防止带资源 ID 的路径导致标签基数爆炸</li>
 * </ul>
 * 转发客户端（HttpClient）侧的指标经 Nacos 配置
 * {@code spring.cloud.gateway.httpclient.metrics=true} 开启。
 * </p>
 *
 * @author maozi
 * @date 2026/12/10
 */
@Configuration
public class WebFluxThreadPoolMetricsConfig {

    /** URI 标签未知占位值 */
    private static final String UNKNOWN = "UNKNOWN";

    /** 路径模板通配后缀（如 /a/b/**） */
    private static final String PATH_WILDCARD_SUFFIX = "/**";

    /** 路径模板所需的最小段数（前导空段加前两段路径） */
    private static final int PATH_TEMPLATE_MIN_SECTION_COUNT = 3;

    /**
     * 开启 Reactor 调度器线程池指标（注册到 Micrometer 全局注册表，
     * Spring Boot 已将业务 MeterRegistry 桥接至全局注册表）
     */
    @PostConstruct
    public void enableSchedulerMetrics() {
        Schedulers.enableMetrics();
    }

    /**
     * 开启 Netty HTTP 服务端指标（事件循环 pending tasks 与 TCP 连接指标）
     * <p>
     * URI 标签必须做路径模板归一化（取前两段路径加通配）：
     * 若保留原始路径，带资源 ID 的接口（如 /oauth/client/496/update）每个 ID 都会生成
     * 独立的 Timer 及配套对象，压测/遍历场景下标签基数爆炸曾导致网关堆内存耗尽（OOM），
     * 归一化后所有 ID 共享 /oauth/client/** 一个系列，基数收敛到路由级别。
     * </p>
     *
     * @return Netty 响应式 Web 服务器工厂定制器
     */
    @Bean
    public WebServerFactoryCustomizer<NettyReactiveWebServerFactory> nettyServerMetricsCustomizer() {
        return factory -> factory.addServerCustomizers(
                httpServer -> httpServer.metrics(true, WebFluxThreadPoolMetricsConfig::normalizeUri));
    }

    /**
     * URI 路径模板归一化：取前两段路径加通配后缀
     * <p>
     * 如 {@code /oauth/client/496/update} 归一化为 {@code /oauth/client/**}，
     * 与 {@code MicrometerConfiguration} 中 Spring 请求观测指标的 URI 归一化策略保持一致。
     * </p>
     *
     * @param uri 原始请求路径
     * @return 归一化后的路径模板
     */
    private static String normalizeUri(String uri) {

        if (uri == null || uri.isEmpty()) {
            return UNKNOWN;
        }

        String[] pathSection = uri.split(SymbolConstants.SLASH);

        return pathSection.length >= PATH_TEMPLATE_MIN_SECTION_COUNT
                ? SymbolConstants.SLASH + pathSection[1] + SymbolConstants.SLASH + pathSection[2] + PATH_WILDCARD_SUFFIX
                : uri;
    }

}
