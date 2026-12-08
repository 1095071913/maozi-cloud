package com.maozi.lock.config;

import com.maozi.lock.properties.LockRedissonProperties;
import io.netty.channel.EventLoopGroup;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.util.concurrent.DefaultThreadFactory;
import jakarta.annotation.Resource;
import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Redisson 客户端配置类
 * <p>
 * 根据配置自动创建 Redisson 客户端实例，支持单节点和集群两种模式。
 * 使用受 Spring 容器生命周期托管的 NIO 事件循环组提高网络通信性能，
 * 避免停机或上下文刷新时泄漏 Netty 线程与 Selector。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Configuration
public class RedissonConfig {

    /** Redis 逻辑库默认编号（配置缺失时的兜底值，与 Redisson 官方默认一致） */
    private static final int DEFAULT_DATABASE = 0;

    /** Redisson Netty 工作线程名前缀 */
    private static final String NETTY_THREAD_POOL_NAME = "redisson-netty";

    /** 分布式锁配置属性 */
    @Resource
    private LockRedissonProperties lockRedissonProperties;

    /**
     * 创建受 Spring 托管的 Redisson Netty NIO 事件循环组
     * <p>
     * Redisson 不会关闭外部传入的 EventLoopGroup，因此交由 Spring 容器托管销毁：
     * 因 {@link #redisson(EventLoopGroup)} 依赖本 Bean，容器停机时会先调用
     * {@code RedissonClient.shutdown()}，再调用 {@code shutdownGracefully()} 释放线程组与 Selector。
     * </p>
     *
     * @return Netty 事件循环组实例
     */
    @Bean(destroyMethod = "shutdownGracefully")
    @ConditionalOnMissingBean(name = "redissonEventLoopGroup")
    public EventLoopGroup redissonEventLoopGroup() {
        return new NioEventLoopGroup(
                Runtime.getRuntime().availableProcessors(),
                new DefaultThreadFactory(NETTY_THREAD_POOL_NAME, true));
    }

    /**
     * 创建 Redisson 客户端 Bean
     * <p>
     * 当配置了集群节点地址时使用集群模式，否则使用单节点模式。
     * </p>
     *
     * @param redissonEventLoopGroup 受容器托管的 Netty 事件循环组
     * @return RedissonClient 实例
     */
    @Bean(destroyMethod = "shutdown")
    @ConditionalOnMissingBean
    public RedissonClient redisson(EventLoopGroup redissonEventLoopGroup) {

        Config config = new Config();

        String password = lockRedissonProperties.getPassword();

        // 缓存集群节点地址，避免同一方法内重复调用；空数组与 null 均回退到单节点模式
        String[] nodeAddresses = lockRedissonProperties.getNodeAddresses();
        if (nodeAddresses != null && nodeAddresses.length > 0) {
            // 集群模式：配置多个 Redis 节点地址和密码
            config.useClusterServers()
                    .setPassword(password)
                    .addNodeAddress(nodeAddresses);
        } else {
            Integer database = lockRedissonProperties.getDatabase();
            // 单节点模式：配置单个 Redis 地址、数据库编号和密码
            // （逻辑库未配置时默认 0，避免自动拆箱 NPE）
            config.useSingleServer()
                    .setAddress(lockRedissonProperties.getAddress())
                    .setDatabase(database == null ? DEFAULT_DATABASE : database)
                    .setPassword(password);
        }

        // 复用受 Spring 托管的 Netty NIO 事件循环组
        config.setEventLoopGroup(redissonEventLoopGroup);

        return Redisson.create(config);

    }

}
