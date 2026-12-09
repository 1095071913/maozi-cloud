package com.maozi.system.permission.result;

import com.maozi.base.result.DropDownResult;
import com.maozi.system.permission.enums.PermissionTypeEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.io.Serial;

/**
 * 权限下拉选择结果
 * <p>
 * 继承 {@link DropDownResult}（含 ID 与名称），扩展上级 ID、层级深度、类型与排序字段以支持权限树选择。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class PermissionDropDownResult extends DropDownResult {

    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 上级权限 ID，用于构建权限树形结构 */
    @Schema(description = "上级ID")
    private Long parentId;

    /** 权限在树形结构中的层级深度 */
    @Schema(description = "深度")
    private Integer level;

    /** 权限类型（目录/菜单/按钮） */
    @Schema(description = "类型")
    private PermissionTypeEnum type;

    /** 排序序号，值越大越靠前 */
    @Schema(description = "排序")
    private Integer sort;

}
