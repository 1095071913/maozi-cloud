package com.maozi.system.permission.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.maozi.db.domain.AbstractBaseNameDomain;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 角色实体类
 * <p>对应数据库表 system_role，存储角色的基本信息，
 * 用于实现基于角色的访问控制（RBAC）。</p>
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
@TableName(value = "system_role", autoResultMap = true)
public class RoleDO extends AbstractBaseNameDomain {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 角色描述信息 */
    private String description;

}
