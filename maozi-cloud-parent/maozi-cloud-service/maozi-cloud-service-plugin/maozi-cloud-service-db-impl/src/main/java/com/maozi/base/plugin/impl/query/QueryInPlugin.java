package com.maozi.base.plugin.impl.query;

import com.github.yulichang.wrapper.MPJLambdaWrapper;
import com.maozi.base.plugin.BaseQueryPlugin;
import com.maozi.common.ObjectUtil;

import java.util.Collection;

/**
 * IN 查询条件插件
 * <p>
 * 实现 {@code WHERE field IN (data)} 的 SQL 条件拼接：
 * 集合按集合重载传递，数组按可变参数逐元素传递，null 或空集合不拼接条件。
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
     * @param data 条件值（集合或数组），为 null 时不拼接条件
     */
    @Override
    public void apply(MPJLambdaWrapper<?> wrapper, String field, Object data) {

        // 集合必须显式转给集合重载：形参静态类型为 Object 时会匹配到可变参数重载，整个集合被当作一个参数绑定
        if (data instanceof Collection<?> collection) {
            // 空集合不拼接 IN 条件，否则会生成非法 SQL（IN ()）
            if (!collection.isEmpty()) {
                wrapper.in(field, collection);
            }
            return;
        }

        // 对象数组必须显式转给数组参数，避免因形参静态类型为 Object 被整体打包为单元素二维数组；空数组不拼接 IN 条件
        if (data instanceof Object[] array) {
            if (array.length > 0) {
                wrapper.in(field, array);
            }
            return;
        }

        // 单值按可变参数传递；null 不拼接条件
        if (ObjectUtil.isNotNull(data)) {
            wrapper.in(field, data);
        }

    }

}
