package com.maozi.oauth.config;

import com.maozi.common.properties.ApiWhitelistProperties;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationManagerResolver;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.oauth2.server.resource.authentication.OpaqueTokenAuthenticationProvider;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;
import org.springframework.security.web.SecurityFilterChain;

import java.util.List;

/**
 * 资源服务器安全配置
 * <p>
 * 配置 OAuth2 资源服务器的安全策略，包括 API 白名单放行、
 * 不透明令牌（Opaque Token）认证、自定义访问拒绝和认证入口处理器。
 * 启用方法级安全注解（JSR-250 和 Secured）支持。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(jsr250Enabled = true, securedEnabled = true)
public class ResourceServerConfig {

    /** API 白名单配置 */
    @Resource
    private ApiWhitelistProperties apiWhitelistProperties;

    /**
     * 创建默认安全过滤器链：白名单路径放行、其余请求需要认证，
     * 启用 OAuth2 不透明令牌认证与自定义异常处理器。
     * <p>
     * 禁用 CSRF 防护：本服务为无状态资源服务器，凭证仅通过 Authorization 请求头
     * 传递 Bearer 令牌，不使用 Cookie 与会话，浏览器不会自动附带凭证，无需防护。
     * </p>
     *
     * @param http HTTP 安全构建器
     * @return 安全过滤器链
     * @throws Exception 安全配置异常
     */
    @SuppressWarnings("java:S4502")
    @Bean
    public SecurityFilterChain defaultSecurityFilterChain(HttpSecurity http) throws Exception {

        http.csrf(AbstractHttpConfigurer::disable);

        // 合并系统默认与项目自定义白名单路径
        List<String> whitelist = apiWhitelistProperties.getAllWhitelist();
        String[] requestMatchers = whitelist.toArray(new String[0]);

        // 白名单路径放行，其余请求均需认证
        http.authorizeHttpRequests(authorize -> authorize
                .requestMatchers(requestMatchers).permitAll()
                .anyRequest().authenticated());

        // 启用 OAuth2 不透明令牌校验，并绑定自定义无权限与未认证处理器
        http.oauth2ResourceServer(resourceServer -> resourceServer
                .opaqueToken(Customizer.withDefaults())
                .accessDeniedHandler(new PermissionDeniedHandler())
                .authenticationEntryPoint(new UserAuthenticationEntryPoint())
        );

        return http.build();

    }

    /**
     * 创建令牌认证管理器解析器
     * <p>
     * 配置不透明令牌认证提供者，所有请求统一使用不透明令牌认证方式。
     * </p>
     *
     * @param opaqueTokenIntrospector 不透明令牌内省器
     * @return 认证管理器解析器
     */
    @Bean
    public AuthenticationManagerResolver<HttpServletRequest> tokenAuthenticationManagerResolver(
            OpaqueTokenIntrospector opaqueTokenIntrospector) {
        // 所有请求统一委托给基于不透明令牌内省器的 ProviderManager
        AuthenticationManager opaqueToken =
                new ProviderManager(new OpaqueTokenAuthenticationProvider(opaqueTokenIntrospector));
        return request -> opaqueToken;
    }

}
