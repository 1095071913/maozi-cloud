package com.maozi.redis.config;

import io.micrometer.core.instrument.binder.commonspool2.CommonsObjectPool2Metrics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redis 连接池监控指标配置（前瞻性布防，当前零开销）
 * <p>
 * 背景：Lettuce 默认共享单连接，常规读写（GET/SET 等）不经过连接池，池为懒创建——
 * 仅在首次出现独占连接场景（MULTI/EXEC 事务、BLPOP 等阻塞命令、Pub/Sub 订阅）时
 * 才实例化；当前项目无此类场景，故本配置暂不产出任何指标。
 * 未来一旦引入，池对象创建并注册 MBean 时，commons.pool2.* 指标
 * （活跃/空闲/等待连接数等）会基于 JMX 通知自动出现在 Prometheus 端点，无需改代码。
 * </p>
 * <p>
 * 声明方式：仅注册为 Bean，绑定动作由 Spring Boot 的 MeterBinder 自动装配机制
 * 在 MeterRegistry 就绪后执行（与 HikariCP 指标机制一致），避免绑定失效；
 * 同时由容器持有强引用，防止其弱引用指标被垃圾回收。
 * </p>
 *
 * @author maozi
 * @date 2026/12/10
 */
@Configuration
public class RedisPoolMetricsConfig {

    /**
     * 注册 commons-pool2 连接池指标绑定器
     *
     * @return commons-pool2 连接池指标绑定器
     */
    @Bean
    public CommonsObjectPool2Metrics commonsObjectPool2Metrics() {
        return new CommonsObjectPool2Metrics();
    }

}
