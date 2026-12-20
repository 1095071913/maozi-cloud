package com.maozi.base.plugin.join;

import com.maozi.common.constant.SymbolConstants;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * JOIN 关联查询插件注解
 * <p>
 * 声明单条 JOIN 关联配置（关联类型、表名、别名与连接条件），
 * 须配合 {@link JoinPlugins} 标注在查询参数类上生效。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface JoinPlugin {

    /** 关联类型（内连接、左连接、右连接） */
    JoinBaseTypeEnum value();

    /** 关联条件，如 "a.id = b.a_id"（默认空字符串，运行时非空校验） */
    String on() default SymbolConstants.EMPTY;

    /** 关联表名（默认空字符串，运行时非空校验） */
    String tableName() default SymbolConstants.EMPTY;

    /** 关联表别名（默认空字符串，非空时拼接 AS 别名） */
    String tableAlias() default SymbolConstants.EMPTY;

}
