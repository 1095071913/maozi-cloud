package com.maozi.base.plugin.query;

import com.maozi.common.constant.SymbolConstants;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 查询插件注解
 * <p>
 * 标注在查询参数字段上，声明动态查询条件的构建方式（操作符、列名、表别名及嵌套参数递归解析）。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Target(ElementType.FIELD)
@Retention(RetentionPolicy.RUNTIME)
public @interface QueryPlugin {

    /** 查询列名，默认空字符串（为空时使用被注解字段名） */
    String field() default SymbolConstants.EMPTY;

    /** 查询类型（{@code nest} 为 {@code true} 时不参与条件拼接） */
    QueryBaseTypeEnum value();

    /** 是否为嵌套查询参数，默认 {@code false}（为 {@code true} 时以 {@code tableName} 为表别名递归解析内部字段） */
    boolean nest() default false;

    /** 关联表别名，默认空字符串（非空时覆盖外层表别名前缀） */
    String tableName() default SymbolConstants.EMPTY;

}
