package com.maozi.system.permission.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.maozi.db.domain.AbstractBaseDomain;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 角色权限关系实体类
 * <p>对应数据库表 system_role_permission，存储角色与权限的多对多关联关系，
 * 一个角色可以拥有多个权限，一个权限也可以分配给多个角色。</p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@SuperBuilder(toBuilder = true)
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@TableName("system_role_permission")
public class RolePermissionDO extends AbstractBaseDomain {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 角色ID，关联 system_role 表 */
    private Long roleId;

    /** 权限ID，关联 system_permission 表 */
    private Long permissionId;

}
