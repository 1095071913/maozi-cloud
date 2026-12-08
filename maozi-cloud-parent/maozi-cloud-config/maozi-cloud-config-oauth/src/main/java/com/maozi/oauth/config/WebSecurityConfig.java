package com.maozi.oauth.config;

import jakarta.annotation.Resource;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Spring MVC 拦截器注册配置
 * <p>
 * 向 Spring MVC 注册 {@link ApplicationUserContextFilter}，
 * 用于在请求进入时将当前用户信息写入 {@code CurrentUserInfoContext}
 * （版本号、traceId 由 config-web 模块的 ApplicationContextFilter 负责），
 * 拦截所有路径并将优先级设为最高（{@link Ordered#HIGHEST_PRECEDENCE}）。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/6/16
 */
@Configuration
public class WebSecurityConfig implements WebMvcConfigurer {

    /** 拦截器生效的全部路径模式 */
    private static final String ALL_PATH_PATTERN = "/**";

    /** 应用用户上下文拦截器 */
    @Resource
    private ApplicationUserContextFilter applicationUserContextFilter;

    /**
     * 注册拦截器
     * <p>
     * 添加应用用户上下文拦截器，拦截所有路径，优先级设为最高。
     * </p>
     *
     * @param registry 拦截器注册表
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(applicationUserContextFilter).addPathPatterns(ALL_PATH_PATTERN)
                .order(Ordered.HIGHEST_PRECEDENCE);
    }

}
