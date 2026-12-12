package com.maozi.service.annotation.permission;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 接口访问权限注解
 * <p>
 * 替代 {@code @PreAuthorize("hasAuthority('...')")} 的冗长写法，只需传入权限标识本身，
 * 如 {@code @RequiresPermission("system:client:get")}。用户拥有 {@code value} 中
 * 任意一个权限即允许访问，全部未命中时拒绝。
 * </p>
 * <p>
 * 校验由 maozi-cloud-config-oauth 模块注册的方法安全拦截器执行，
 * 支持标注在接口方法上（实现类自动继承校验）。
 * </p>
 *
 * @author maozi
 * @date 2026/12/13
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface RequiresPermission {

    /** 所需权限标识列表，拥有其中任意一个即允许访问 */
    String[] value();

}
