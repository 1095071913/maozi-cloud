package com.maozi.redis.config;

import io.micrometer.core.instrument.binder.commonspool2.CommonsObjectPool2Metrics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redis 连接池监控指标配置（前瞻性布防，当前零开销）
 * <p>
 * 背景：Lettuce 默认共享单连接模式，常规读写（GET/SET 等）不经过连接池，
 * 池为懒创建——仅在首次出现独占连接场景时才实例化，当前项目无此类场景
 * （MULTI/EXEC 事务、BLPOP 等阻塞命令、Pub/Sub 订阅），故本配置当前不产出任何指标。
 * </p>
 * <p>
 * 价值：本配置基于 JMX 通知动态发现连接池——未来一旦有代码引入上述独占连接场景，
 * 池对象创建并注册 MBean 时，commons.pool2.* 指标（活跃/空闲/等待连接数等）
 * 会自动出现在 Prometheus 端点，无需再改代码。届时若需面板可在 Grafana 补充。
 * </p>
 * <p>
 * 声明方式：仅注册为 Bean，绑定动作由 Spring Boot 的 MeterBinder 自动装配机制
 * 在 MeterRegistry 就绪后执行（与 HikariCP 指标机制一致），
 * 避免 Bean 初始化早于 Actuator 的 MeterRegistry 就绪导致绑定失效；
 * 以 Bean 形式存在同时由容器持有强引用，防止其弱引用指标被垃圾回收。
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
