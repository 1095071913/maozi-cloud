package com.maozi.base.plugin.context;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.context.config.annotation.RefreshScope;
import org.springframework.context.annotation.ScopedProxyMode;
import org.springframework.stereotype.Component;

/**
 * 查询环境上下文
 * <p>
 * 维护查询相关的全局配置并通过 {@link RefreshScope} 支持动态刷新；
 * 配置项 {@code mybatis-plus-join.table-alias}（定义于 {@code boot-db.yml}，缺省为空字符串）
 * 注入为默认主表别名，用于关联查询列名及排序字段前缀。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
@RefreshScope(proxyMode = ScopedProxyMode.NO)
public class QueryEnvironmentContext {

    /** 默认主表别名，由 {@code mybatis-plus-join.table-alias} 注入（volatile 保证刷新可见） */
    public static volatile String defaultOrderKey;

    /**
     * 将配置注入的默认表别名写入静态变量，供全局静态读取
     *
     * @param defaultOrderKey 配置注入的默认表别名
     */
    @Value("${mybatis-plus-join.table-alias:}")
    public void setDefaultTableAlias(String defaultOrderKey) {
        QueryEnvironmentContext.defaultOrderKey = defaultOrderKey;
    }

}
