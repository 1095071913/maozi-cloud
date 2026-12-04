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
 * 用户角色关系实体类
 * <p>对应数据库表 system_user_role，存储用户与角色的多对多关联关系，
 * 一个用户可以拥有多个角色，一个角色也可以分配给多个用户。</p>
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
@TableName("system_user_role")
public class UserRoleDO extends AbstractBaseDomain {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 角色ID，关联 system_role 表 */
    private Long roleId;

    /** 用户ID，关联用户表 */
    private Long userId;

}
