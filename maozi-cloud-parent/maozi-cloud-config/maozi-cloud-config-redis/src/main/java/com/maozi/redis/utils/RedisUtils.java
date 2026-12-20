package com.maozi.redis.utils;

import cn.hutool.extra.spring.SpringUtil;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.context.ApplicationEnvironmentContext;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Redis 工具类
 * <p>
 * 提供 Redis 客户端实例和全局键前缀常量。
 * 键前缀格式为 {@code maozi-cloud:<服务名>:}，确保不同服务的键互不冲突。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/5/8
 */
public final class RedisUtils {

    /** Redis 全局键前缀，格式：{@code maozi-cloud:{服务名}:} */
    public static final String REDIS_KEY_PREFIX;

    /** Redis 项目前缀 */
    private static final String REDIS_KEY_PROJECT_PREFIX = "maozi-cloud";

    /** StringRedisTemplate 客户端实例 */
    private static final StringRedisTemplate REDIS_CLIENT;

    /** 私有构造器，防止工具类被实例化 */
    private RedisUtils() {}

    /*
     * 类加载时通过 SpringUtil 获取 StringRedisTemplate Bean，并基于服务名拼接全局键前缀。
     * 注意：本类的首次访问必须晚于 Spring 容器就绪，否则 SpringUtil.getBean 会因上下文未注入而抛出异常。
     */
    static {
        REDIS_CLIENT = SpringUtil.getBean(StringRedisTemplate.class);

        REDIS_KEY_PREFIX = REDIS_KEY_PROJECT_PREFIX + SymbolConstants.COLON
                + ApplicationEnvironmentContext.serviceName + SymbolConstants.COLON;
    }

    /**
     * 获取全局共用的 StringRedisTemplate 客户端实例
     *
     * @return StringRedisTemplate 实例（在类加载时通过 Spring 容器获取）
     */
    public static StringRedisTemplate getRedisClient() {
        return REDIS_CLIENT;
    }

}
