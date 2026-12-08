package com.maozi.oauth.client.param;

import com.maozi.base.param.plugin.OrderParam;
import com.maozi.base.plugin.context.QueryEnvironmentContext;
import com.maozi.base.plugin.query.QueryBaseTypeEnum;
import com.maozi.base.plugin.query.QueryPlugin;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.io.Serial;
import java.io.Serializable;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 客户端列表查询参数
 * <p>
 * 用于OAuth客户端分页列表查询的请求参数，支持按名称模糊搜索和排序功能。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
public class ClientListParam implements OrderParam, Serializable {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 客户端名称，支持前缀模糊查询 */
    @Schema(description = "名称")
    @QueryPlugin(value = QueryBaseTypeEnum.LIKE, field = "client_name")
    private String name;

    /** 排序字段映射，key为字段名，value为排序方向（true 降序、false 升序、null 不排序） */
    private Map<String, Boolean> orderFieldMap;

    /** 升序排序字段映射，key为主表别名，value为该表下需要升序排序的字段列表 */
    private Map<String, List<String>> orderAscFieldsMap;

    /** 降序排序字段映射，key为主表别名，value为该表下需要降序排序的字段列表 */
    private Map<String, List<String>> orderDescFieldsMap;

    /** 主排序字段映射，key为主表别名，value为该表下可排序字段及默认排序方向配置
     * （true 降序、false 升序），未设置时按默认规则兜底 */
    private Map<String, Map<String, Boolean>> orderMainFieldsMap;

    /**
     * 获取主排序字段映射，未设置时按默认规则兜底（默认表别名 + 创建时间降序）
     *
     * @return 主排序字段映射
     */
    @Override
    public Map<String, Map<String, Boolean>> getOrderMainFieldsMap() {
        if (orderMainFieldsMap == null) {
            // 兼顾表别名非空兜底与 Dubbo Hessian2 序列化（避免 Map.of 的 ImmutableCollections）
            orderMainFieldsMap = new LinkedHashMap<>(1);
            orderMainFieldsMap.put(
                    Objects.requireNonNullElse(QueryEnvironmentContext.defaultOrderKey, ""),
                    Collections.singletonMap(CREATE_TIME_KEY, Boolean.TRUE));
        }
        return orderMainFieldsMap;
    }

}
