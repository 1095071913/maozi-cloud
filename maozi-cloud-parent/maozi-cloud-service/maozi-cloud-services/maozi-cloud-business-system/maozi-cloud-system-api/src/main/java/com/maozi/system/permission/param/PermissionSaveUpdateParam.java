package com.maozi.system.permission.param;

import com.maozi.system.permission.enums.PermissionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 权限保存/更新参数
 * <p>
 * 新增时校验必填字段；更新时支持部分字段动态更新。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PermissionSaveUpdateParam implements Serializable {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 上级权限 ID，用于构建权限树形结构 */
    @Schema(description = "上级ID")
    private Long parentId;

    /** 权限名称（新增必填） */
    @Schema(description = "名称")
    @NotEmpty(message = "名称不能为空")
    private String name;

    /** 权限图标（新增必填） */
    @Schema(description = "图标")
    @NotEmpty(message = "图标不能为空")
    private String icon;

    /** 权限唯一标识编码（新增必填） */
    @Schema(description = "标识")
    @NotEmpty(message = "标识不能为空")
    private String mark;

    /** 权限在树形结构中的层级深度（新增必填） */
    @Schema(description = "深度")
    @NotNull(message = "深度不能为空")
    private Integer level;

    /** 前端路由路径 */
    @Schema(description = "路由")
    private String route;

    /** 后端服务地址 URI */
    @Schema(description = "服务地址")
    private String serviceUri;

    /** 权限类型（新增必填，目录/菜单/按钮） */
    @Schema(description = "类型")
    @NotNull(message = "类型不能为空")
    private PermissionTypeEnum type;

    /** 排序序号，值越大越靠前 */
    @Schema(description = "排序")
    private Integer sort;

}
