package com.maozi.service.plugin.type;

import com.maozi.service.plugin.BaseQueryPlugin;
import com.maozi.service.plugin.impl.query.QueryEqPlugin;
import com.maozi.service.plugin.impl.query.QueryGePlugin;
import com.maozi.service.plugin.impl.query.QueryInPlugin;
import com.maozi.service.plugin.impl.query.QueryLePlugin;
import com.maozi.service.plugin.impl.query.QueryLikePlugin;
import com.maozi.service.plugin.impl.query.QueryNePlugin;
import com.maozi.base.plugin.query.QueryBaseTypeEnum;
import lombok.Getter;

/**
 * 查询类型枚举
 * <p>
 * 定义支持的查询条件类型及其对应的插件实现。
 * 包括：等于（EQ）、右模糊匹配（LIKE）、IN 查询、不等于（NE）、
 * 大于等于（GE）、小于等于（LE）六种查询类型。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Getter
public enum QueryTypeEnum {

    /** 等于 */
    EQ(QueryBaseTypeEnum.EQ, new QueryEqPlugin()),

    /** 右模糊匹配（前缀匹配） */
    LIKE(QueryBaseTypeEnum.LIKE, new QueryLikePlugin()),

    /** IN 查询 */
    IN(QueryBaseTypeEnum.IN, new QueryInPlugin()),

    /** 不等于 */
    NE(QueryBaseTypeEnum.NE, new QueryNePlugin()),

    /** 大于等于 */
    GE(QueryBaseTypeEnum.GE, new QueryGePlugin()),

    /** 小于等于 */
    LE(QueryBaseTypeEnum.LE, new QueryLePlugin()),

    ;

    /** 查询基础类型 */
    private final QueryBaseTypeEnum type;

    /** 查询插件实例 */
    private final BaseQueryPlugin queryPlugin;

    /**
     * 按查询基础类型和查询插件实例构造枚举实例
     *
     * @param type 查询基础类型
     * @param queryPlugin 查询插件实例
     */
    QueryTypeEnum(QueryBaseTypeEnum type, BaseQueryPlugin queryPlugin) {

        this.type = type;

        this.queryPlugin = queryPlugin;

    }

    /**
     * 根据类型字符串获取查询类型枚举
     *
     * @param type 类型字符串
     * @return 对应的查询类型枚举，未匹配时返回 null
     */
    public static QueryTypeEnum get(String type) {

        QueryTypeEnum[] queryTypes = QueryTypeEnum.values();

        for (QueryTypeEnum queryType : queryTypes) {

            if (queryType.getType().getType().equals(type)) {
                return queryType;
            }

        }

        return null;

    }

}
