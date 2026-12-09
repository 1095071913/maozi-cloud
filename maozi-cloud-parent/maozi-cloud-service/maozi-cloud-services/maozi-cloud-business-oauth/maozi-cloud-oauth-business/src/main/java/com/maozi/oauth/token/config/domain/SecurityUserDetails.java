package com.maozi.oauth.token.config.domain;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.io.Serial;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;

/**
 * Spring Security 认证用户详情
 * <p>
 * 继承 {@link User} 并扩展 {@code attributes} 附加属性（如用户 ID）随令牌 claims 下发；
 * {@code @JsonTypeInfo(Id.CLASS)} 仅用于服务端 Redis 存取，外部输入不参与反序列化。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/8/13
 */
@SuppressWarnings("java:S4544")
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@JsonTypeInfo(use = JsonTypeInfo.Id.CLASS, include = JsonTypeInfo.As.PROPERTY, property = "@class")
@JsonIgnoreProperties(ignoreUnknown = true)
public class SecurityUserDetails extends User {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 用户附加属性（如用户ID），颁发令牌时会合并进令牌的claims（空值兜底为空 Map） */
    private Map<String, Object> attributes;

    /**
     * 业务构造函数
     * <p>
     * 使用该构造函数创建的用户默认为启用、未过期、凭证未过期、未锁定状态。
     * </p>
     *
     * @param username    用户名
     * @param password    密码（加密后的密文）
     * @param authorities 权限列表
     * @param attributes  用户附加属性（如用户ID），为 null 时兜底为空 Map
     */
    public SecurityUserDetails(String username, String password,
            Collection<? extends GrantedAuthority> authorities, Map<String, Object> attributes) {
        super(username, password, authorities);
        this.attributes = attributes != null ? attributes : Collections.emptyMap();
    }

    /**
     * Jackson 反序列化构造函数
     * <p>
     * 按JSON属性逐一还原用户状态、权限列表及附加属性，
     * 用于从Redis中反序列化用户信息。
     * </p>
     *
     * @param username              用户名
     * @param password              密码（加密后的密文）
     * @param enabled               是否启用
     * @param accountNonExpired     账号是否未过期
     * @param credentialsNonExpired 凭证是否未过期
     * @param accountNonLocked      账号是否未锁定
     * @param authorities           权限列表
     * @param attributes            用户附加属性（如用户ID），为 null 时兜底为空 Map
     */
    @JsonCreator
    public SecurityUserDetails(@JsonProperty("username") String username, @JsonProperty("password") String password,
            @JsonProperty("enabled") boolean enabled,
            @JsonProperty("accountNonExpired") boolean accountNonExpired,
            @JsonProperty("credentialsNonExpired") boolean credentialsNonExpired,
            @JsonProperty("accountNonLocked") boolean accountNonLocked,
            @JsonProperty("authorities") Collection<SimpleGrantedAuthority> authorities,
            @JsonProperty("attributes") Map<String, Object> attributes) {
        super(username, password, enabled, accountNonExpired, credentialsNonExpired, accountNonLocked, authorities);
        this.attributes = attributes != null ? attributes : Collections.emptyMap();
    }

}
