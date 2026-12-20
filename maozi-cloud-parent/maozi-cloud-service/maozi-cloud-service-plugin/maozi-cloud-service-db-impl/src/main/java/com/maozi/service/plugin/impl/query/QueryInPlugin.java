package com.maozi.service.plugin.impl.query;

import com.github.yulichang.wrapper.MPJLambdaWrapper;
import com.maozi.service.plugin.BaseQueryPlugin;
import com.maozi.common.ObjectUtils;

import java.util.Collection;

/**
 * IN 查询条件插件
 * <p>
 * 实现 {@code WHERE field IN (data)} 的 SQL 条件拼接：
 * 支持集合、对象数组和单值，null、空集合或空数组不拼接条件。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class QueryInPlugin extends BaseQueryPlugin {

    /**
     * 应用 IN 条件
     *
     * @param wrapper MyBatis-Plus-Join Lambda 包装器
     * @param field 字段名
     * @param data 条件值（集合、对象数组或单值），为 null、空集合或空数组时不拼接条件
     */
    @Override
    public void apply(MPJLambdaWrapper<?> wrapper, String field, Object data) {

        // 显式转给集合重载，避免形参静态类型为 Object 时误匹配可变参数重载；空集合不拼接 IN ()
        if (data instanceof Collection<?> collection) {
            if (!collection.isEmpty()) {
                wrapper.in(field, collection);
            }
            return;
        }

        // 显式转给数组重载，避免被包装为单元素二维数组；空数组不拼接 IN ()
        if (data instanceof Object[] array) {
            if (array.length > 0) {
                wrapper.in(field, array);
            }
            return;
        }

        // 单值按可变参数传递，null 不拼接条件
        if (ObjectUtils.isNotNull(data)) {
            wrapper.in(field, data);
        }

    }

}
