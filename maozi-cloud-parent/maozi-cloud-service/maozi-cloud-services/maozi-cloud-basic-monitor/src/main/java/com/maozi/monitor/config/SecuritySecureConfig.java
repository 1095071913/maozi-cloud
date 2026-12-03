package com.maozi.monitor.config;

import com.maozi.common.constant.SymbolConstant;
import de.codecentric.boot.admin.server.config.AdminServerProperties;
import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.StringUtils;

import java.util.UUID;

/**
 * Spring Boot Admin 监控仪表盘安全配置
 * <p>
 * 启用基于表单登录的认证：静态资源、健康检查与登录页匿名可访问，其余请求需认证；
 * 同时提供 HTTP Basic、CSRF 保护（Cookie 存储 + SPA 明文 token 适配）、
 * Remember-Me（有效期 14 天）与内存用户认证。
 * 登录用户名密码来自 {@link SecurityProperties}（spring.security.user.* 配置项）。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class SecuritySecureConfig {

    /** Remember-Me 令牌有效期：14 天（单位：秒） */
    private static final int REMEMBER_ME_TOKEN_VALIDITY_SECONDS = 14 * 24 * 60 * 60;

    /** 登录成功后重定向目标地址的请求参数名 */
    private static final String REDIRECT_TO_PARAMETER = "redirectTo";

    /** 明文密码前缀：Spring Security DelegatingPasswordEncoder 约定，表示不经过加密 */
    private static final String PASSWORD_NOOP_PREFIX = "{noop}";

    /** 监控台默认角色 */
    private static final String ROLE_USER = "USER";

    /** SBA 静态资源路径模式 */
    private static final String ASSETS_PATH_PATTERN = "/assets/**";

    /** SBA 前端运行时配置脚本路径 */
    private static final String SBA_SETTINGS_SCRIPT_PATH = "/sba-settings.js";

    /** SBA 主题变量样式路径 */
    private static final String VARIABLES_STYLE_PATH = "/variables.css";

    /** 探针端点路径模式 */
    private static final String ACTUATOR_PATH_PATTERN = "/actuator/**";

    /** 登录页路径 */
    private static final String LOGIN_PATH = "/login";

    /** 登出路径 */
    private static final String LOGOUT_PATH = "/logout";

    /** 登出成功后的跳转地址 */
    private static final String LOGOUT_SUCCESS_PATH = "/login?logout";

    /** 客户端实例注册路径 */
    private static final String INSTANCES_PATH = "/instances";

    /** 单个客户端实例路径模式 */
    private static final String INSTANCE_PATH_PATTERN = "/instances/*";

    /** Spring Boot Admin 服务端属性 */
    private final AdminServerProperties adminServer;

    /** Spring Security 安全属性（包含默认用户名密码） */
    private final SecurityProperties security;

    /**
     * 构造方法，注入 Admin Server 属性与安全属性配置
     *
     * @param adminServer Spring Boot Admin 服务端属性（提供监控台路径前缀）
     * @param security    Spring Security 安全属性（含监控台登录用户名密码）
     */
    public SecuritySecureConfig(AdminServerProperties adminServer, SecurityProperties security) {
        this.adminServer = adminServer;
        this.security = security;
    }

    /**
     * 安全过滤链：配置认证授权、表单登录、CSRF、Remember-Me 等
     * <p>
     * CSRF 仅豁免无法参与令牌交互的端点（POST /instances 与 DELETE /instances/*
     * 为 SBA 客户端服务间调用、/actuator/** 为程序探针、/logout 为 SBA 前端
     * 登出，豁免后果仅低危的恶意登出），浏览器操作仍受完整 CSRF 保护；
     * XSRF-TOKEN 不设 HttpOnly 系 SPA double-submit 模式所需，泄露不构成会话劫持。
     * </p>
     *
     * @param http HttpSecurity 对象，用于构建监控台的安全过滤器链
     * @return 配置完成的监控台安全过滤器链
     * @throws Exception 配置过程中可能抛出的异常
     */
    @SuppressWarnings({"java:S4502", "java:S3330"})
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        // 登录成功后重定向处理器
        SavedRequestAwareAuthenticationSuccessHandler successHandler =
                new SavedRequestAwareAuthenticationSuccessHandler();
        successHandler.setTargetUrlParameter(REDIRECT_TO_PARAMETER);
        // 首页 UiController 的映射经前缀化后是去尾斜杠的 "/monitor" (Spring 6
        // PathPattern 不再将 "/monitor/" 归一到 "/monitor"), 而 adminServer.path("/")
        // 在配置了 context-path 时返回 "/monitor/" —— 直接作默认落点会 404, 需去掉尾斜杠
        String defaultTargetUrl = this.adminServer.path(SymbolConstant.SLASH);
        if (!SymbolConstant.SLASH.equals(defaultTargetUrl)) {
            defaultTargetUrl = StringUtils.trimTrailingCharacter(defaultTargetUrl, SymbolConstant.SLASH_CHAR);
        }
        successHandler.setDefaultTargetUrl(defaultTargetUrl);

        // 使用明文 CSRF 处理器，适配 SBA 前端从 XSRF-TOKEN cookie 读取明文 token 的模式
        CsrfTokenRequestAttributeHandler csrfRequestHandler = new CsrfTokenRequestAttributeHandler();
        csrfRequestHandler.setCsrfRequestAttributeName(null);

        // 缓存重复使用的路径，避免同一方法内多次调用 adminServer.path()
        String actuatorPath = this.adminServer.path(ACTUATOR_PATH_PATTERN);
        String loginPagePath = this.adminServer.path(LOGIN_PATH);
        String logoutPagePath = this.adminServer.path(LOGOUT_PATH);

        http
                // 仅对初始 REQUEST 启用安全链，跳过 ASYNC/ERROR 分发，避免 SSE 推流及错误分发触发重复认证异常
                .securityMatcher((RequestMatcher) request -> {
                    DispatcherType type = request.getDispatcherType();
                    return type != DispatcherType.ASYNC && type != DispatcherType.ERROR;
                })
                .authorizeHttpRequests((authorize) -> authorize
                        .requestMatchers(this.adminServer.path(ASSETS_PATH_PATTERN)).permitAll()
                        // 放行登录页引用的 SBA 动态运行时资源，避免被记录为 saved request 导致登录后跳转异常
                        .requestMatchers(this.adminServer.path(SBA_SETTINGS_SCRIPT_PATH)).permitAll()
                        .requestMatchers(this.adminServer.path(VARIABLES_STYLE_PATH)).permitAll()
                        .requestMatchers(actuatorPath).permitAll()
                        .requestMatchers(loginPagePath).permitAll()
                        .anyRequest().authenticated())
                .formLogin((formLogin) -> formLogin
                        .loginPage(loginPagePath)
                        .successHandler(successHandler))
                .logout((logout) -> logout
                        .logoutUrl(logoutPagePath)
                        .logoutSuccessUrl(this.adminServer.path(LOGOUT_SUCCESS_PATH)))
                .httpBasic(Customizer.withDefaults())
                // 关闭 X-Frame-Options：管理后台"中间件管理"页以内嵌 iframe 打开监控台，
                // Spring Security 默认下发的 DENY 会导致浏览器拒绝在 frame 中展示
                .headers((headers) -> headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::disable))
                .csrf((csrf) -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(csrfRequestHandler)
                        .ignoringRequestMatchers(
                                new AntPathRequestMatcher(this.adminServer.path(INSTANCES_PATH),
                                        HttpMethod.POST.toString()),
                                new AntPathRequestMatcher(this.adminServer.path(INSTANCE_PATH_PATTERN),
                                        HttpMethod.DELETE.toString()),
                                new AntPathRequestMatcher(actuatorPath),
                                new AntPathRequestMatcher(logoutPagePath)))
                .rememberMe((rememberMe) -> rememberMe
                        .key(UUID.randomUUID().toString())
                        .tokenValiditySeconds(REMEMBER_ME_TOKEN_VALIDITY_SECONDS));

        return http.build();
    }

    /**
     * 内存用户详情服务：为 Remember-Me 及表单登录提供用户认证信息
     * <p>
     * 密码使用 {noop} 前缀，表示明文存储（不经过 PasswordEncoder 加密），
     * 由 Spring Security 的 DelegatingPasswordEncoder 识别。
     * </p>
     *
     * @return 基于配置用户的内存 UserDetailsService
     */
    @Bean
    public UserDetailsService userDetailsService() {
        SecurityProperties.User securityUser = security.getUser();

        UserDetails user = User.builder()
                .username(securityUser.getName())
                .password(PASSWORD_NOOP_PREFIX + securityUser.getPassword())
                .roles(ROLE_USER)
                .build();
        return new InMemoryUserDetailsManager(user);
    }

}
