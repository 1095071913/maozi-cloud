package com.maozi.feign.config;

import com.maozi.common.context.ApplicationEnvironmentContext;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;

/**
 * Feign 自动配置
 * <p>
 * 通过 {@link EnableFeignClients} 开启 OpenFeign 声明式 HTTP 客户端能力，
 * 并指定扫描 {@code com.maozi.*.*.api.rest} 包下的 {@code @FeignClient} 接口
 * （缺省时仅扫描本类所在包，需显式指定才能注册其它模块的客户端）。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Configuration
@EnableFeignClients(basePackages = ApplicationEnvironmentContext.PACKAGE_PREFIX + ".*.*.api.rest")
public class FeignAutoConfiguration {}
