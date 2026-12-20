package com.maozi.service.plugin.impl.query;

import com.github.yulichang.wrapper.MPJLambdaWrapper;
import com.maozi.service.plugin.BaseQueryPlugin;

/**
 * 右模糊匹配查询条件插件
 * <p>
 * 实现 {@code WHERE field LIKE 'data%'} 的 SQL 条件拼接（前缀匹配）。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class QueryLikePlugin extends BaseQueryPlugin {

    /**
     * 应用右模糊匹配条件（前缀匹配，SQL 为 {@code field LIKE 'value%'}）
     * <p>
     * 页面搜索禁止左模糊或全模糊（无法利用索引，且易被恶意输入拖慢查询），
     * 如确需全模糊检索应接入搜索引擎。
     * </p>
     *
     * @param wrapper MyBatis-Plus-Join Lambda 包装器
     * @param field 字段名
     * @param data 条件值
     */
    @Override
    public void apply(MPJLambdaWrapper<?> wrapper, String field, Object data) {
        wrapper.likeRight(field, data);
    }

}
