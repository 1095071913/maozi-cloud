package com.maozi.oauth.token.config.authorization.base;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import org.springframework.lang.Nullable;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.AuthorizationGrantType;

import java.io.Serial;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * 自定义授权模式认证令牌基类
 * <p>
 * 封装密码、短信等自定义授权模式的通用认证信息（授权类型、客户端认证信息、授权范围及附加参数）；
 * 构造时将 {@code scopes} 与 {@code additionalParameters} 转为不可变集合并对 {@code null} 兜底为空集合。
 * </p>
 *
 * @author vains
 * @date 2026/06/19
 */
@Getter
@EqualsAndHashCode(callSuper = true)
public class BaseGrantAuthenticationToken extends AbstractAuthenticationToken {

    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 本次登录申请的scope（授权范围） */
    private final Set<String> scopes;

    /** 客户端认证信息，包含已认证的客户端详情 */
    private final Authentication clientPrincipal;

    /** 当前请求的附加参数（如用户名、密码等） */
    private final Map<String, Object> additionalParameters;

    /** 认证方式（授权类型），如password、sms等 */
    private final AuthorizationGrantType authorizationGrantType;

    /**
     * 构造函数，创建自定义授权认证令牌
     *
     * @param authorizationGrantType 授权类型（如密码模式、短信模式等）
     * @param clientPrincipal        客户端认证信息
     * @param scopes                 请求的授权范围，可为空
     * @param additionalParameters   附加参数（如用户名、密码等），可为空
     */
    public BaseGrantAuthenticationToken(AuthorizationGrantType authorizationGrantType,
            Authentication clientPrincipal, @Nullable Set<String> scopes,
            @Nullable Map<String, Object> additionalParameters) {
        super(Collections.emptyList());
        // null 兜底为空不可变集合，非空集合做不可变拷贝，保证令牌不可变与下游空安全
        this.scopes = scopes != null ? Collections.unmodifiableSet(new HashSet<>(scopes)) : Collections.emptySet();
        this.clientPrincipal = clientPrincipal;
        this.additionalParameters = additionalParameters != null
                ? Collections.unmodifiableMap(new HashMap<>(additionalParameters)) : Collections.emptyMap();
        this.authorizationGrantType = authorizationGrantType;
    }

    /**
     * 获取凭证信息
     * <p>
     * 自定义授权模式中凭证由附加参数承载，此处返回null。
     * </p>
     *
     * @return null
     */
    @Override
    public Object getCredentials() {
        return null;
    }

    /**
     * 获取主体信息
     * <p>
     * 返回客户端认证信息作为主体。
     * </p>
     *
     * @return 客户端认证信息
     */
    @Override
    public Object getPrincipal() {
        return clientPrincipal;
    }

}
