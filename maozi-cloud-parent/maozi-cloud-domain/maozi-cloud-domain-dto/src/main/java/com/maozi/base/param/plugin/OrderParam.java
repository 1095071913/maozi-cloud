package com.maozi.base.param.plugin;

import cn.hutool.core.util.StrUtil;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.maozi.common.CollectionUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.constant.SymbolConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import org.apache.commons.lang3.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * 排序参数接口
 * <p>
 * 定义多表多字段排序契约：结合前端排序规则（{@link #getOrderFieldMap()}）与各表可排序字段配置
 * （{@link #getOrderMainFieldsMap()}），由 {@link #initOrderParam()} 按升序/降序分组并转为下划线 SQL 排序字段。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface OrderParam {

    /** 排序字段 key：创建时间（构建排序条件时转为列名 create_time） */
    String CREATE_TIME_KEY = "createTime";

    /** 排序字段 key：更新时间（构建排序条件时转为列名 update_time） */
    String UPDATE_TIME_KEY = "updateTime";

    /**
     * 获取前端传入的排序字段映射
     * <p>
     * 允许返回 {@code null} 或空 Map，表示全部使用默认排序规则。
     * </p>
     *
     * @return key 为排序字段名，value 为排序方向（{@code true} 降序、{@code false} 升序、{@code null} 不排序）
     */
    @Schema(description = "排序组件 key:排序字段"
            + " value: true降序、false升序、null不做排序、空字符串字段")
    Map<String, Boolean> getOrderFieldMap();

    /**
     * 获取各表可排序字段及默认排序方向映射
     * <p>
     * 实现类须保证外层及内层 Map 均非 {@code null}（否则 {@link #initOrderParam()} 会抛出空指针异常）。
     * </p>
     *
     * @return key 为表别名，value 为该表可排序字段及默认排序方向（{@code true} 降序、{@code false} 升序、{@code null} 默认不排序）
     */
    @JsonIgnore
    Map<String, Map<String, Boolean>> getOrderMainFieldsMap();

    /**
     * 获取升序排序字段映射（由 {@link #initOrderParam()} 计算并写入）
     *
     * @return key 为表别名，value 为该表升序 SQL 排序字段列表
     */
    @JsonIgnore
    Map<String, List<String>> getOrderAscFieldsMap();

    /**
     * 设置升序排序字段映射（供 {@link #initOrderParam()} 回写结果）
     *
     * @param orderAscFieldsMap key 为表别名、value 为升序 SQL 排序字段列表的映射
     */
    @JsonIgnore
    void setOrderAscFieldsMap(Map<String, List<String>> orderAscFieldsMap);

    /**
     * 获取降序排序字段映射（由 {@link #initOrderParam()} 计算并写入）
     *
     * @return key 为表别名，value 为该表降序 SQL 排序字段列表
     */
    @JsonIgnore
    Map<String, List<String>> getOrderDescFieldsMap();

    /**
     * 设置降序排序字段映射（供 {@link #initOrderParam()} 回写结果）
     *
     * @param orderDescFieldsMap key 为表别名、value 为降序 SQL 排序字段列表的映射
     */
    @JsonIgnore
    void setOrderDescFieldsMap(Map<String, List<String>> orderDescFieldsMap);

    /**
     * 初始化排序参数
     * <p>
     * 遍历 {@link #getOrderMainFieldsMap()}，优先采用前端排序方向，按升序/降序分组并转为
     * {@code 下划线表别名.下划线字段名} 格式（表别名为空时退化为空字符串），回写至升降序字段映射。
     * </p>
     */
    default void initOrderParam() {

        Map<String, Map<String, Boolean>> orderMainFieldsMap = getOrderMainFieldsMap();

        int orderMainFieldsMapSize = orderMainFieldsMap.size();

        Map<String, List<String>> orderAscFieldsMap = CollectionUtils.newHashMap(orderMainFieldsMapSize);

        Map<String, List<String>> orderDescFieldsMap = CollectionUtils.newHashMap(orderMainFieldsMapSize);

        // 前端未传排序规则时以空 Map 兜底，避免循环内判空
        Map<String, Boolean> orderFieldMap = getOrderFieldMap();
        if (CollectionUtils.isEmpty(orderFieldMap)) {
            orderFieldMap = Collections.emptyMap();
        }

        for (Map.Entry<String, Map<String, Boolean>> orderMainEntry : orderMainFieldsMap.entrySet()) {

            String key = orderMainEntry.getKey();

            Map<String, Boolean> orderMainFields = orderMainEntry.getValue();

            int orderMainFieldsSize = orderMainFields.size();

            List<String> orderAscFields = CollectionUtils.newArrayList(orderMainFieldsSize);

            List<String> orderDescFields = CollectionUtils.newArrayList(orderMainFieldsSize);

            // 表别名转下划线，供内层字段拼接复用
            boolean keyEmpty = StringUtils.isEmpty(key);
            String underlineCase = StrUtil.toUnderlineCase(key);

            for (Map.Entry<String, Boolean> orderMainFieldEntry : orderMainFields.entrySet()) {

                String orderMainField = orderMainFieldEntry.getKey();

                // 优先采用前端传入的排序方向，未传该字段时回退到默认方向
                Boolean orderMainFieldValue =
                        orderFieldMap.getOrDefault(orderMainField, orderMainFieldEntry.getValue());

                if (ObjectUtils.isNotNull(orderMainFieldValue)) {

                    // 表别名非空时拼接为 "下划线表别名.下划线字段名"，为空时退化为空字符串
                    String field = keyEmpty
                            ? underlineCase
                            : String.join(SymbolConstants.DOT, underlineCase, StrUtil.toUnderlineCase(orderMainField));

                    if (orderMainFieldValue) {
                        orderDescFields.add(field);
                    } else {
                        orderAscFields.add(field);
                    }

                }

            }

            orderAscFieldsMap.put(key, orderAscFields);

            orderDescFieldsMap.put(key, orderDescFields);

        }

        setOrderAscFieldsMap(orderAscFieldsMap);

        setOrderDescFieldsMap(orderDescFieldsMap);

    }

}
