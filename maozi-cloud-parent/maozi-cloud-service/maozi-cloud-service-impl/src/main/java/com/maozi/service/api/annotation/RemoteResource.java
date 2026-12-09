package com.maozi.service.api.annotation;

import jakarta.annotation.Resource;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 远程资源消费者注解
 * <p>
 * 组合 {@link Resource}，用于声明 Dubbo RPC 远程依赖（消费端），与 {@link RemoteService} 成对使用。
 * 分布式部署下由 {@code RemoteResourceBeanPostProcessor} 注入 Dubbo 代理，
 * 单体部署下由 {@code LocalRemoteResourceBeanPostProcessor} 注入本地 Spring Bean。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/6/25
 * @see RemoteService
 */
@Documented
@Resource
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.METHOD, ElementType.ANNOTATION_TYPE})
public @interface RemoteResource {
}
