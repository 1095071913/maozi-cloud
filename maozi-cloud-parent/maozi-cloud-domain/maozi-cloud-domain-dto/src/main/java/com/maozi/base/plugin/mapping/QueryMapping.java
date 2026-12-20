package com.maozi.base.plugin.mapping;

import com.maozi.common.constant.SymbolConstants;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 查询映射注解
 * <p>
 * 标注在结果对象（VO/DTO）字段上，声明查询列与关联数据的映射方式：
 * 支持服务 Bean 填充（{@code isService + serviceName}）、MPJ 关联对象映射（{@code tableName}）、
 * 以及忽略自动映射（{@code ignore}，配合 {@code tableName}/{@code field} 可自定义查询列）。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface QueryMapping {

    /** 是否通过 Spring 服务 Bean（本地或远程）填充关联数据，默认 {@code false} */
    boolean isService() default false;

    /** 服务 Bean 名称（{@code isService} 为 {@code true} 时必填，默认空字符串） */
    String serviceName() default SymbolConstants.EMPTY;

    /** 关联字段名（服务填充模式下与 {@code functionName} 至少配置其一，默认空字符串） */
    String relationField() default SymbolConstants.EMPTY;

    /** 是否忽略自动映射，默认 {@code false}（为 {@code true} 且指定 {@code tableName} 或 {@code field} 时仍参与查询列生成） */
    boolean ignore() default false;

    /** 自定义服务查询方法名（服务填充模式下非空时优先调用，默认空字符串） */
    String functionName() default SymbolConstants.EMPTY;

    /** 关联表名或表别名（MPJ 关联映射时按表名查找实体，{@code ignore} 列映射时作表别名前缀，默认空字符串） */
    String tableName() default SymbolConstants.EMPTY;

    /** 来源列名（{@code ignore} 为 {@code true} 时覆盖默认下划线字段名，默认空字符串） */
    String field() default SymbolConstants.EMPTY;

}
