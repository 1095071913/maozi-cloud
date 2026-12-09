package com.maozi.system.user.param;

import com.maozi.base.enums.StatusEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 用户保存/更新参数
 * <p>
 * 新增时校验必填字段；更新时忽略账号与客户端 ID，支持部分字段动态更新并同步维护角色绑定关系。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserSaveUpdateParam implements Serializable {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 用户登录账号（新增必填，更新时忽略） */
    @NotEmpty(message = "账号不能为空")
    @Schema(description = "账号")
    private String username;

    /** 用户姓名（新增必填） */
    @NotEmpty(message = "名称不能为空")
    @Schema(description = "名称")
    private String name;

    /** 用户登录密码（新增必填，更新为空时不修改） */
    @NotBlank(message = "密码不能为空")
    @Schema(description = "密码")
    @ToString.Exclude
    private String password;

    /** 所属客户端 ID（新增必填，更新时忽略） */
    @NotNull(message = "客户端不能为空")
    @Schema(description = "客户端")
    private Long clientId;

    /** 用户头像图标（新增必填） */
    @NotEmpty(message = "图标不能为空")
    @Schema(description = "图标")
    private String icon;

    /** 用户状态（新增必填，启用/禁用） */
    @NotNull(message = "状态不能为空")
    @Schema(description = "状态")
    private StatusEnum status;

    /** 需要绑定的角色 ID 列表 */
    @Schema(description = "绑定角色列表")
    private List<Long> bindRoleIds;

    /** 需要解绑的角色 ID 列表 */
    @Schema(description = "解绑角色列表")
    private List<Long> unbindRoleIds;

}
