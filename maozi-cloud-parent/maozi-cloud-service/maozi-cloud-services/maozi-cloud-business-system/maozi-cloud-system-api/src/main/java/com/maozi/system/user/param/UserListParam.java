package com.maozi.system.user.param;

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
 * 用户列表查询参数
 * <p>
 * 支持按用户名称前缀模糊查询与自定义排序，默认按创建时间倒序排列。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
public class UserListParam implements OrderParam, Serializable {

    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 用户名称（前缀模糊查询） */
    @Schema(description = "名称")
    @QueryPlugin(value = QueryBaseTypeEnum.LIKE)
    private String name;

    /** 排序字段映射，key 为字段名，value 为排序方向（true 降序、false 升序、null 不排序） */
    private Map<String, Boolean> orderFieldMap;

    /** 升序排序字段映射 */
    private Map<String, List<String>> orderAscFieldsMap;

    /** 降序排序字段映射 */
    private Map<String, List<String>> orderDescFieldsMap;

    /** 主排序字段映射，未设置时按默认规则兜底 */
    private Map<String, Map<String, Boolean>> orderMainFieldsMap;

    /**
     * 获取主排序字段映射，未设置时默认按创建时间倒序
     * <p>
     * 对默认表别名做非空兜底，避免配置未注入时出现 null 键。
     * </p>
     *
     * @return 主排序字段映射
     */
    @Override
    public Map<String, Map<String, Boolean>> getOrderMainFieldsMap() {
        if (orderMainFieldsMap == null) {
            orderMainFieldsMap = new LinkedHashMap<>(1);
            orderMainFieldsMap.put(
                    Objects.requireNonNullElse(QueryEnvironmentContext.defaultOrderKey, ""),
                    Collections.singletonMap(CREATE_TIME_KEY, Boolean.TRUE));
        }
        return orderMainFieldsMap;
    }

}
