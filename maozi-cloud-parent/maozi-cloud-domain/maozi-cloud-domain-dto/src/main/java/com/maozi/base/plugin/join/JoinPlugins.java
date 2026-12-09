package com.maozi.base.plugin.join;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * JOIN 关联查询插件集合注解
 * <p>
 * 标注在查询参数类上，声明一组 {@link JoinPlugin} 关联配置，
 * 构建动态查询时按声明顺序依次拼接 JOIN 语句。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface JoinPlugins {

    /** JOIN 关联配置数组 */
    JoinPlugin[] value();

}
