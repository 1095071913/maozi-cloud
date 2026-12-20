package com.maozi.oauth.token.config.authorization.base;

import com.baomidou.mybatisplus.core.toolkit.ReflectionKit;
import com.maozi.common.CollectionUtils;
import com.maozi.oauth.token.config.domain.SecurityUserDetails;
import com.maozi.oauth.token.constant.Oauth2TokenUserClaimConstants;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClaimAccessor;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2RefreshToken;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2AccessTokenAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2ClientAuthenticationToken;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.context.AuthorizationServerContextHolder;
import org.springframework.security.oauth2.server.authorization.token.DefaultOAuth2TokenContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.util.Assert;

import java.security.Principal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 自定义授权模式认证提供者基类
 * <p>
 * 抽象基类，为各种自定义授权模式（如密码模式、短信验证码模式等）提供
 * 统一的认证处理流程，包括客户端认证验证、scope验证、用户认证、
 * AccessToken/RefreshToken/IDToken的生成以及授权信息的保存。
 * 子类只需实现subAuthenticate方法提供具体的用户认证逻辑即可。
 * </p>
 *
 * @param <T> 自定义授权令牌类型，必须继承自BaseGrantAuthenticationToken
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
public abstract class BaseGrantAuthenticationProvider<T extends BaseGrantAuthenticationToken>
        implements AuthenticationProvider {

    /** OAuth2错误参考文档URI */
    private static final String ERROR_URI = "https://datatracker.ietf.org/doc/html/rfc6749#section-5.2";

    /** ID Token的令牌类型标识 */
    private static final OAuth2TokenType ID_TOKEN_TOKEN_TYPE = new OAuth2TokenType(OidcParameterNames.ID_TOKEN);

    /** 令牌 claims 的初始容量（授权类型、签发/过期时间、主体等基础声明数） */
    private static final int CLAIMS_INIT_CAPACITY = 8;

    /** OAuth2令牌生成器，用于生成各类令牌 */
    private OAuth2TokenGenerator<?> tokenGenerator;

    /** OAuth2授权信息服务，用于管理授权记录的存储、查找和删除 */
    @Resource
    private OAuth2AuthorizationService authorizationService;

    /** 基础DAO认证提供者，用于执行基于数据库的用户名密码认证 */
    @Resource
    private BaseDaoAuthenticationProvider daoAuthenticationProvider;

    /** 当前泛型对应的Token令牌Class对象，用于判断支持的认证类型（构造时解析一次，final 保证安全发布） */
    private final Class<T> tokenClass = currentTokenClass();

    /**
     * 通过反射获取当前子类的泛型Token类型
     *
     * @return 泛型Token的Class对象
     */
    @SuppressWarnings("unchecked")
    private Class<T> currentTokenClass() {
        // 泛型实参类型即子类声明的 Token 类型，强转安全
        return (Class<T>) ReflectionKit.getSuperClassGenericType(this.getClass(),
                BaseGrantAuthenticationProvider.class, 0);
    }

    /**
     * 判断是否支持该认证类型
     *
     * @param authentication 认证类型的Class对象
     * @return 如果是当前泛型Token类型则返回true
     */
    @Override
    public boolean supports(Class<?> authentication) {
        return tokenClass.isAssignableFrom(authentication);
    }

    /**
     * 子类认证方法，由子类实现具体的用户认证逻辑
     *
     * @param authentication 自定义授权令牌
     * @return 包含用户名和密码的用户名密码认证令牌
     */
    public abstract UsernamePasswordAuthenticationToken subAuthenticate(T authentication);

    /**
     * 执行认证流程：校验客户端、授权模式与scope后，委托子类完成用户认证，
     * 再生成AccessToken（claims中写入用户权限与用户附加属性）、可选的RefreshToken与IDToken
     * （scope含openid时），
     * 最后保存授权信息并返回
     *
     * @param authentication 认证请求对象
     * @return 认证结果（OAuth2AccessTokenAuthenticationToken）
     * @throws AuthenticationException 认证过程中出现的异常
     */
    @Override
    public Authentication authenticate(Authentication authentication) throws AuthenticationException {

        // supports 已校验类型匹配，此处强转安全
        T authenticationToken = (T) authentication;

        // 确保客户端已通过认证
        OAuth2ClientAuthenticationToken clientPrincipal =
                getAuthenticatedClientElseThrowInvalidClient(authenticationToken);
        RegisteredClient registeredClient = clientPrincipal.getRegisteredClient();
        // 确保客户端已配置该授权模式
        validateGrantType(registeredClient, authenticationToken);

        // 验证scope
        Set<String> authorizedScopes = getAuthorizedScopes(registeredClient, authenticationToken.getScopes());

        // 调用子类认证逻辑构造用户名密码令牌，再由DAO认证提供者完成密码校验
        Authentication userAuthenticationToken = authenticateUser(authenticationToken);

        // 以下令牌生成流程参考OAuth2AuthorizationCodeAuthenticationProvider实现
        DefaultOAuth2TokenContext.Builder tokenContextBuilder =
                buildTokenContextBuilder(registeredClient, userAuthenticationToken, authorizedScopes,
                        authenticationToken);

        // 初始化OAuth2Authorization构建器
        OAuth2Authorization.Builder authorizationBuilder =
                buildAuthorizationBuilder(registeredClient, userAuthenticationToken, authorizedScopes,
                        authenticationToken.getAuthorizationGrantType());

        // ----- Access token -----
        OAuth2AccessToken accessToken =
                generateAccessToken(tokenContextBuilder, authorizationBuilder, userAuthenticationToken);

        // ----- Refresh token -----
        OAuth2RefreshToken refreshToken =
                generateRefreshToken(tokenContextBuilder, authorizationBuilder, registeredClient, clientPrincipal);

        // ----- ID token -----
        OidcIdToken idToken = generateIdToken(tokenContextBuilder, authorizationBuilder, authorizedScopes);

        OAuth2Authorization authorization = authorizationBuilder.build();

        // 保存授权信息
        this.authorizationService.save(authorization);

        Map<String, Object> additionalParameters = CollectionUtils.newHashMap(1);
        if (idToken != null) {
            // 放入idToken
            additionalParameters.put(OidcParameterNames.ID_TOKEN, idToken.getTokenValue());
        }

        return new OAuth2AccessTokenAuthenticationToken(registeredClient, clientPrincipal,
                accessToken, refreshToken, additionalParameters);
    }

    /**
     * 校验客户端已配置当前授权模式
     *
     * @param registeredClient 已注册客户端
     * @param authenticationToken 自定义授权令牌
     * @throws OAuth2AuthenticationException 客户端为空或未配置该授权模式时抛出UNAUTHORIZED_CLIENT
     */
    private void validateGrantType(RegisteredClient registeredClient, T authenticationToken) {
        if (registeredClient == null
                || !registeredClient.getAuthorizationGrantTypes()
                        .contains(authenticationToken.getAuthorizationGrantType())) {
            throw new OAuth2AuthenticationException(OAuth2ErrorCodes.UNAUTHORIZED_CLIENT);
        }
    }

    /**
     * 调用子类认证逻辑构造用户名密码令牌，再由DAO认证提供者完成密码校验
     *
     * @param authenticationToken 自定义授权令牌
     * @return 完成校验的用户认证令牌
     * @throws OAuth2AuthenticationException 子类认证或密码校验失败时包装为INVALID_REQUEST抛出
     */
    private Authentication authenticateUser(T authenticationToken) {
        try {
            UsernamePasswordAuthenticationToken usernamePasswordAuthenticationToken =
                    subAuthenticate(authenticationToken);
            Authentication userAuthentication =
                    daoAuthenticationProvider.authenticate(usernamePasswordAuthenticationToken);

            /* 密码校验已完成，清除令牌中的明文凭证：
             * 该令牌会作为 Principal 属性随授权记录序列化落盘，不清除会导致明文密码被持久化 */
            if (userAuthentication instanceof CredentialsContainer credentialsContainer) {
                credentialsContainer.eraseCredentials();
            }

            return userAuthentication;
        } catch (AuthenticationException e) {
            throw new OAuth2AuthenticationException(new OAuth2Error(OAuth2ErrorCodes.INVALID_REQUEST,
                    e.getMessage(), ERROR_URI), e);
        }
    }

    /**
     * 构建令牌生成上下文构建器
     *
     * @param registeredClient 已注册客户端
     * @param userAuthenticationToken 用户认证令牌
     * @param authorizedScopes 授权scope集合
     * @param authenticationToken 自定义授权令牌
     * @return 令牌生成上下文构建器
     */
    private DefaultOAuth2TokenContext.Builder buildTokenContextBuilder(RegisteredClient registeredClient,
            Authentication userAuthenticationToken, Set<String> authorizedScopes, T authenticationToken) {
        return DefaultOAuth2TokenContext.builder()
                .registeredClient(registeredClient)
                .principal(userAuthenticationToken)
                .authorizationServerContext(AuthorizationServerContextHolder.getContext())
                .authorizedScopes(authorizedScopes)
                .authorizationGrantType(authenticationToken.getAuthorizationGrantType())
                .authorizationGrant(authenticationToken);
    }

    /**
     * 初始化OAuth2Authorization构建器
     *
     * @param registeredClient 已注册客户端
     * @param userAuthenticationToken 用户认证令牌
     * @param authorizedScopes 授权scope集合
     * @param authorizationGrantType 授权模式
     * @return OAuth2Authorization构建器
     */
    private OAuth2Authorization.Builder buildAuthorizationBuilder(RegisteredClient registeredClient,
            Authentication userAuthenticationToken, Set<String> authorizedScopes,
            AuthorizationGrantType authorizationGrantType) {
        return OAuth2Authorization.withRegisteredClient(registeredClient)
                // 存入授权scope
                .authorizedScopes(authorizedScopes)
                // 当前授权用户名称
                .principalName(userAuthenticationToken.getName())
                // 设置当前用户认证信息，防止刷新token时因获取不到认证信息而抛出空指针异常
                .attribute(Principal.class.getName(), userAuthenticationToken)
                .authorizationGrantType(authorizationGrantType);
    }

    /**
     * 生成访问令牌并写入授权构建器
     * <p>
     * JWT类型令牌在生成器产出的claims基础上补充用户权限与用户附加属性；
     * 不透明令牌直接将用户权限与用户附加属性构建为claims metadata
     * </p>
     *
     * @param tokenContextBuilder 令牌生成上下文构建器
     * @param authorizationBuilder 授权构建器，生成的令牌写入其中
     * @param userAuthenticationToken 用户认证令牌
     * @return 访问令牌
     * @throws OAuth2AuthenticationException 令牌生成器未产出访问令牌时抛出SERVER_ERROR
     */
    private OAuth2AccessToken generateAccessToken(DefaultOAuth2TokenContext.Builder tokenContextBuilder,
            OAuth2Authorization.Builder authorizationBuilder, Authentication userAuthenticationToken) {
        OAuth2TokenContext tokenContext = tokenContextBuilder.tokenType(OAuth2TokenType.ACCESS_TOKEN).build();
        OAuth2Token generatedAccessToken = this.tokenGenerator.generate(tokenContext);
        if (generatedAccessToken == null) {
            OAuth2Error error = new OAuth2Error(OAuth2ErrorCodes.SERVER_ERROR,
                    "The token generator failed to generate the access token.", ERROR_URI);
            throw new OAuth2AuthenticationException(error);
        }

        if (log.isTraceEnabled()) {
            log.trace("Generated access token");
        }
        OAuth2AccessToken accessToken = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER,
                generatedAccessToken.getTokenValue(), generatedAccessToken.getIssuedAt(),
                generatedAccessToken.getExpiresAt(), tokenContext.getAuthorizedScopes());
        /* JWT 类型令牌在生成器产出的 claims 基础上补充用户权限与附加属性（后者优先）；
         * 不透明令牌直接以用户权限与附加属性构建 claims */
        Map<String, Object> claims = generatedAccessToken instanceof ClaimAccessor claimAccessor
                ? CollectionUtils.newHashMap(claimAccessor.getClaims())
                : CollectionUtils.newHashMap(CLAIMS_INIT_CAPACITY);
        claims.put(Oauth2TokenUserClaimConstants.AUTHORITIES, getAuthorities(userAuthenticationToken));
        if (userAuthenticationToken.getPrincipal() instanceof SecurityUserDetails securityUserDetails) {
            // 用户附加属性可能未设置，判空防止 putAll(null) 抛出空指针
            Map<String, Object> userAttributes = securityUserDetails.getAttributes();
            if (CollectionUtils.isNotEmpty(userAttributes)) {
                claims.putAll(userAttributes);
            }
        }

        authorizationBuilder.token(accessToken, metadata ->
                metadata.put(OAuth2Authorization.Token.CLAIMS_METADATA_NAME, claims));
        return accessToken;
    }

    /**
     * 提取用户认证令牌携带的权限标识列表
     *
     * @param userAuthenticationToken 用户认证令牌
     * @return 权限标识列表
     */
    private static List<String> getAuthorities(Authentication userAuthenticationToken) {
        return userAuthenticationToken.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toList());
    }

    /**
     * 生成刷新令牌并写入授权构建器
     * <p>
     * 客户端未配置REFRESH_TOKEN授权模式或为公共客户端时不颁发，返回null
     * </p>
     *
     * @param tokenContextBuilder 令牌生成上下文构建器
     * @param authorizationBuilder 授权构建器，生成的令牌写入其中
     * @param registeredClient 已注册客户端（调用方已校验非空，透传复用避免重复获取）
     * @param clientPrincipal 客户端认证令牌
     * @return 刷新令牌，不颁发时返回null
     * @throws OAuth2AuthenticationException 令牌生成器未产出刷新令牌时抛出SERVER_ERROR
     */
    private OAuth2RefreshToken generateRefreshToken(DefaultOAuth2TokenContext.Builder tokenContextBuilder,
            OAuth2Authorization.Builder authorizationBuilder, RegisteredClient registeredClient,
            OAuth2ClientAuthenticationToken clientPrincipal) {
        // 仅对支持 REFRESH_TOKEN 且非公共客户端颁发刷新令牌
        if (!(registeredClient.getAuthorizationGrantTypes()
                .contains(AuthorizationGrantType.REFRESH_TOKEN)
                && !ClientAuthenticationMethod.NONE.equals(clientPrincipal.getClientAuthenticationMethod()))) {
            return null;
        }

        OAuth2TokenContext tokenContext = tokenContextBuilder.tokenType(OAuth2TokenType.REFRESH_TOKEN).build();
        OAuth2Token generatedRefreshToken = this.tokenGenerator.generate(tokenContext);
        if (!(generatedRefreshToken instanceof OAuth2RefreshToken refreshToken)) {
            OAuth2Error error = new OAuth2Error(OAuth2ErrorCodes.SERVER_ERROR,
                    "The token generator failed to generate the refresh token.", ERROR_URI);
            throw new OAuth2AuthenticationException(error);
        }

        if (log.isTraceEnabled()) {
            log.trace("Generated refresh token");
        }
        authorizationBuilder.refreshToken(refreshToken);
        return refreshToken;
    }

    /**
     * 生成ID令牌并写入授权构建器
     * <p>
     * 仅当授权scope包含openid时生成
     * </p>
     *
     * @param tokenContextBuilder 令牌生成上下文构建器
     * @param authorizationBuilder 授权构建器，生成的令牌写入其中
     * @param authorizedScopes 授权scope集合
     * @return ID令牌，scope不含openid时返回null
     * @throws OAuth2AuthenticationException 令牌生成器未产出ID令牌时抛出SERVER_ERROR
     */
    private OidcIdToken generateIdToken(DefaultOAuth2TokenContext.Builder tokenContextBuilder,
            OAuth2Authorization.Builder authorizationBuilder, Set<String> authorizedScopes) {
        if (!authorizedScopes.contains(OidcScopes.OPENID)) {
            return null;
        }

        OAuth2TokenContext tokenContext = tokenContextBuilder
                .tokenType(ID_TOKEN_TOKEN_TYPE)
                // ID token定制器可能需要访问access token或refresh token
                .authorization(authorizationBuilder.build())
                .build();
        OAuth2Token generatedIdToken = this.tokenGenerator.generate(tokenContext);
        if (!(generatedIdToken instanceof Jwt jwt)) {
            OAuth2Error error = new OAuth2Error(OAuth2ErrorCodes.SERVER_ERROR,
                    "The token generator failed to generate the ID token.", ERROR_URI);
            throw new OAuth2AuthenticationException(error);
        }

        if (log.isTraceEnabled()) {
            log.trace("Generated id token");
        }

        OidcIdToken idToken = new OidcIdToken(jwt.getTokenValue(), jwt.getIssuedAt(),
                jwt.getExpiresAt(), jwt.getClaims());
        authorizationBuilder.token(idToken, metadata ->
                metadata.put(OAuth2Authorization.Token.CLAIMS_METADATA_NAME, idToken.getClaims()));
        return idToken;
    }

    /**
     * 校验请求的scope并确定最终授权的scope
     * <p>
     * 请求scope为空时默认使用客户端配置的scope，否则逐一校验请求scope
     * 是否在客户端配置范围内，超出范围则抛出INVALID_REQUEST异常
     * </p>
     *
     * @param registeredClient 已注册客户端，提供允许的scope范围
     * @param requestedScopes  请求中的scope，可为null或空
     * @return 校验通过的最终授权scope集合
     * @throws OAuth2AuthenticationException 请求的 scope 超出客户端允许范围时抛出
     */
    private Set<String> getAuthorizedScopes(RegisteredClient registeredClient, Set<String> requestedScopes) {
        Set<String> clientScopes = registeredClient.getScopes();

        // 默认使用客户端配置的scope
        Set<String> authorizedScopes = clientScopes;
        if (!CollectionUtils.isEmpty(requestedScopes)) {
            Set<String> unauthorizedScopes = requestedScopes.stream()
                    .filter(requestedScope -> !clientScopes.contains(requestedScope))
                    .collect(Collectors.toSet());
            if (!CollectionUtils.isEmpty(unauthorizedScopes)) {
                throw new OAuth2AuthenticationException(new OAuth2Error(OAuth2ErrorCodes.INVALID_REQUEST,
                        "OAuth 2.0 Parameter: " + OAuth2ParameterNames.SCOPE, ERROR_URI));
            }

            authorizedScopes = new LinkedHashSet<>(requestedScopes);
        }

        if (log.isTraceEnabled()) {
            log.trace("Validated token request parameters");
        }
        return authorizedScopes;
    }

    /**
     * 设置OAuth2令牌生成器
     *
     * @param tokenGenerator 令牌生成器实例，不能为空
     */
    public void setTokenGenerator(OAuth2TokenGenerator<?> tokenGenerator) {
        Assert.notNull(tokenGenerator, "tokenGenerator cannot be null");
        this.tokenGenerator = tokenGenerator;
    }

    /**
     * 获取已认证的客户端信息，如果客户端未认证则抛出无效客户端异常
     *
     * @param authentication 认证对象
     * @return 已认证的客户端认证令牌
     * @throws OAuth2AuthenticationException 当客户端未认证时抛出INVALID_CLIENT错误
     */
    public static OAuth2ClientAuthenticationToken getAuthenticatedClientElseThrowInvalidClient(
            Authentication authentication) {
        OAuth2ClientAuthenticationToken clientPrincipal = null;
        Object principal = authentication.getPrincipal();

        // 主体可能为 null 或不是客户端认证令牌（如仅携带用户凭证的认证对象），使用类型匹配判断，避免直接取 class 抛 NPE
        if (principal instanceof OAuth2ClientAuthenticationToken authenticationToken) {
            clientPrincipal = authenticationToken;
        }

        if (clientPrincipal != null && clientPrincipal.isAuthenticated()) {
            return clientPrincipal;
        }
        throw new OAuth2AuthenticationException(OAuth2ErrorCodes.INVALID_CLIENT);
    }

}
