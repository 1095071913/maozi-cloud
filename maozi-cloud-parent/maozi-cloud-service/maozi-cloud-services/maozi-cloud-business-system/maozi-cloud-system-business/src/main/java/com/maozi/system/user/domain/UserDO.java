package com.maozi.system.user.domain;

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
 * 用户实体类
 * <p>
 * 对应数据库表 system_user，继承 AbstractBaseNameDomain 获得名称、状态等基础字段，
 * 存储用户账号、密码、头像及所属客户端等信息。
 * </p>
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
@TableName("system_user")
public class UserDO extends AbstractBaseNameDomain {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 用户账号（登录名），同一客户端下唯一 */
    private String username;

    /** 用户密码，加密存储 */
    @ToString.Exclude
    private String password;

    /** 用户头像图标地址 */
    private String icon;

    /** 所属客户端ID，关联客户端表 */
    private Long clientId;

}
