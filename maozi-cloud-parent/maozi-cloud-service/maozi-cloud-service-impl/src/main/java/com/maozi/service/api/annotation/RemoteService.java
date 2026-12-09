package com.maozi.service.api.annotation;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 远程服务生产者注解
 * <p>
 * 标注在类或方法上，声明 Dubbo RPC 远程服务生产端实现，与 {@link RemoteResource} 成对使用。
 * 分布式部署下由 {@code RemoteServiceBeanPostProcessor} 暴露为 Dubbo 服务，
 * 单体部署下由 {@code LocalRemoteServiceRegistrar} 注册为本地 Spring Bean。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/6/25
 * @see RemoteResource
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface RemoteService {
}
