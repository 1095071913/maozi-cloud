package com.maozi.oauth.token.config;

import cn.hutool.extra.spring.SpringUtil;
import com.maozi.oauth.token.config.authorization.password.PasswordAuthenticationConverter;
import com.maozi.oauth.token.config.authorization.password.PasswordAuthenticationProvider;
import com.maozi.oauth.token.config.authorization.refresh.RefreshTokenAuthenticationProvider;
import com.maozi.oauth.token.config.filter.Oauth2RequestLogFilter;
import com.maozi.oauth.token.config.handle.ClientAuthenticationEntryPoint;
import com.maozi.oauth.token.config.handle.ClientAuthenticationFailureHandler;
import com.maozi.oauth.token.config.handle.TokenRevocationSuccessHandler;
import com.maozi.oauth.token.config.handle.UserAuthenticationFailureHandler;
import com.maozi.oauth.token.config.handle.UserAuthenticationSuccessHandler;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.authentication.OAuth2RefreshTokenAuthenticationProvider;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configurers.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenGenerator;
import org.springframework.security.oauth2.server.authorization.web.authentication.DelegatingAuthenticationConverter;
import org.springframework.security.oauth2.server.authorization.web.authentication.OAuth2AuthorizationCodeAuthenticationConverter;
import org.springframework.security.oauth2.server.authorization.web.authentication.OAuth2AuthorizationCodeRequestAuthenticationConverter;
import org.springframework.security.oauth2.server.authorization.web.authentication.OAuth2ClientCredentialsAuthenticationConverter;
import org.springframework.security.oauth2.server.authorization.web.authentication.OAuth2RefreshTokenAuthenticationConverter;
import org.springframework.security.web.DefaultSecurityFilterChain;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AuthenticationConverter;

import java.util.List;

/**
 * OAuth2授权服务器配置类
 * <p>
 * 配置Spring Authorization Server的核心组件，包括安全过滤器链、
 * 各种认证模式（密码模式、刷新令牌模式等）、令牌端点处理器、
 * 密码编码器以及授权确认服务等。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Configuration
public class AuthorizationServerConfiguration {

    /**
     * 配置授权服务器的安全过滤器链
     * <p>
     * 设置OAuth2授权服务器的默认安全配置，包括OIDC端点、客户端认证失败处理、
     * 令牌撤销端点、令牌端点（用户认证成功/失败处理、登录参数转换器、
     * 刷新Token处理器）等。
     * </p>
     *
     * @param http HttpSecurity对象，用于构建安全过滤器链
     * @return SecurityFilterChain 授权服务器的安全过滤器链
     * @throws Exception 配置过程中可能抛出的异常
     */
    @Bean
    public SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http) throws Exception {

        OAuth2AuthorizationServerConfiguration.applyDefaultSecurity(http);

        http.getConfigurer(OAuth2AuthorizationServerConfigurer.class)
                // 开启端点
                .oidc(Customizer.withDefaults())
                // 客户端认证失败
                .clientAuthentication(client -> client
                        .errorResponseHandler(new ClientAuthenticationFailureHandler()))
                .tokenRevocationEndpoint(tokenRevocationEndpoint -> tokenRevocationEndpoint
                        // 销毁令牌成功响应
                        .revocationResponseHandler(new TokenRevocationSuccessHandler())
                        // 自定义撤销处理器：撤销令牌后物理删除对应授权记录
                        .authenticationProvider(SpringUtil.getBean(TokenRevocationAuthenticationProvider.class)))
                .tokenEndpoint(tokenEndpoint -> tokenEndpoint
                        // 用户认证授权成功响应
                        .accessTokenResponseHandler(new UserAuthenticationSuccessHandler())
                        // 注册各种登陆参数转换器
                        .accessTokenRequestConverter(accessTokenRequestConverter())
                        // 用户认证授权失败
                        .errorResponseHandler(new UserAuthenticationFailureHandler())
                        // 替换默认的刷新Token处理器，添加权限信息
                        .authenticationProviders(authenticationProviders -> {
                            authenticationProviders.removeIf(
                                    provider -> provider instanceof OAuth2RefreshTokenAuthenticationProvider);
                            RefreshTokenAuthenticationProvider refreshProvider =
                                    SpringUtil.getBean(RefreshTokenAuthenticationProvider.class);
                            refreshProvider.setTokenGenerator(http.getSharedObject(OAuth2TokenGenerator.class));
                            authenticationProviders.add(refreshProvider);
                        }));

        // 客户端未认证授权
        http.exceptionHandling(ex -> ex.authenticationEntryPoint(new ClientAuthenticationEntryPoint()));

        DefaultSecurityFilterChain securityFilterChain = http.build();

        // 注册各种认证模式
        addCustomOauth2GrantAuthenticationProvider(http);

        return securityFilterChain;

    }

    /**
     * 注册 OAuth2 端点请求日志过滤器
     * <p>
     * Spring Authorization Server 的 /oauth2/* 端点由 Security 过滤器链内的端点过滤器
     * 直接处理并写出响应，不会进入 DispatcherServlet，Spring MVC 拦截器对其不生效，
     * 故以 Servlet Filter 形式拦截并记录请求信息（方法、URL、IP、Basic 凭证、表单参数）。
     * </p>
     *
     * @return FilterRegistrationBean 过滤器注册对象
     */
    @Bean
    public FilterRegistrationBean<Oauth2RequestLogFilter> oauth2RequestLogFilter() {

        FilterRegistrationBean<Oauth2RequestLogFilter> registration =
                new FilterRegistrationBean<>(new Oauth2RequestLogFilter());

        // 仅拦截授权服务器 /oauth2/* 端点
        registration.addUrlPatterns("/oauth2/*");

        // 需在 Spring Security 过滤器链（默认 order 为 -100）之前执行：
        // 令牌端点被端点过滤器直接响应后不再继续过滤器链，靠后注册将无法记录日志
        registration.setOrder(-200);

        return registration;

    }

    /**
     * 注册各种登录参数校验转换器
     *
     * @return DelegatingAuthenticationConverter 委托式认证转换器，聚合密码模式、刷新令牌、
     *         客户端凭证、授权码及授权码请求等转换器
     */
    private AuthenticationConverter accessTokenRequestConverter() {
        return new DelegatingAuthenticationConverter(
                List.of(
                        new PasswordAuthenticationConverter(),
                        new OAuth2RefreshTokenAuthenticationConverter(),
                        new OAuth2ClientCredentialsAuthenticationConverter(),
                        new OAuth2AuthorizationCodeAuthenticationConverter(),
                        new OAuth2AuthorizationCodeRequestAuthenticationConverter()
                )
        );
    }

    /**
     * 注册自定义登录模式的认证处理器（当前仅密码模式）
     *
     * @param http HttpSecurity对象，用于注册认证处理器并获取共享的令牌生成器
     */
    private void addCustomOauth2GrantAuthenticationProvider(HttpSecurity http) {

        OAuth2TokenGenerator<?> tokenGenerator = http.getSharedObject(OAuth2TokenGenerator.class);

        // 密码模式
        PasswordAuthenticationProvider passwordProvider = SpringUtil.getBean(PasswordAuthenticationProvider.class);
        passwordProvider.setTokenGenerator(tokenGenerator);
        http.authenticationProvider(passwordProvider);

    }

    /**
     * 将认证管理器注册到 Spring 容器，供其它需要使用的地方直接注入
     *
     * @param authenticationConfiguration 认证配置
     * @return AuthenticationManager 认证管理器
     * @throws Exception 获取认证管理器失败时抛出
     */
    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration)
            throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    /**
     * 配置基于数据库的授权确认管理服务
     *
     * @param jdbcTemplate               数据库操作对象
     * @param registeredClientRepository 已注册客户端仓库
     * @return 基于数据库的授权确认管理服务
     */
    @Bean
    public OAuth2AuthorizationConsentService authorizationConsentService(JdbcTemplate jdbcTemplate,
            RegisteredClientRepository registeredClientRepository) {
        return new JdbcOAuth2AuthorizationConsentService(jdbcTemplate, registeredClientRepository);
    }

    /**
     * 配置密码编码器
     * <p>
     * 委托式密码编码器（DelegatingPasswordEncoder）兼容多种编码格式，
     * 存储密码未匹配到编码格式时默认按 BCrypt 校验。
     * </p>
     *
     * @return PasswordEncoder 密码编码器实例
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        DelegatingPasswordEncoder passwordEncoder =
                (DelegatingPasswordEncoder) PasswordEncoderFactories.createDelegatingPasswordEncoder();
        passwordEncoder.setDefaultPasswordEncoderForMatches(new BCryptPasswordEncoder());
        return passwordEncoder;
    }

}
