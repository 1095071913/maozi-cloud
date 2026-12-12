package com.maozi.oauth.config;

import com.maozi.service.annotation.permission.RequiresPermission;
import org.aopalliance.intercept.MethodInvocation;
import org.springframework.aop.support.StaticMethodMatcherPointcut;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.authorization.method.AuthorizationInterceptorsOrder;
import org.springframework.security.authorization.method.AuthorizationManagerBeforeMethodInterceptor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;

import java.lang.reflect.Method;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 接口权限注解拦截配置
 * <p>
 * 为 {@link RequiresPermission} 注解注册方法级安全拦截器，语义与
 * {@code @PreAuthorize("hasAuthority('...')")} 一致：用户拥有注解中任意一个
 * 权限标识即放行，否则拒绝访问。与 {@code @EnableMethodSecurity} 启用的
 * 原生注解拦截器并存，各自负责各自的注解。
 * </p>
 *
 * @author maozi
 * @date 2026/12/13
 */
@Configuration
public class RequiresPermissionConfig {

    /**
     * 注册 {@link RequiresPermission} 注解的方法安全拦截器
     * <p>
     * 切点匹配声明了该注解的方法（含接口方法），校验逻辑见
     * {@link RequiresPermissionAuthorizationManager}。
     * </p>
     *
     * @return 方法安全拦截器
     */
    @Bean
    public AuthorizationManagerBeforeMethodInterceptor requiresPermissionInterceptor() {

        StaticMethodMatcherPointcut pointcut = new StaticMethodMatcherPointcut() {

            @Override
            public boolean matches(Method method, Class<?> targetClass) {
                return AnnotationUtils.findAnnotation(method, RequiresPermission.class) != null;
            }

        };

        AuthorizationManagerBeforeMethodInterceptor interceptor =
                new AuthorizationManagerBeforeMethodInterceptor(pointcut, new RequiresPermissionAuthorizationManager());

        // 显式固定为原生 @PreAuthorize 拦截器的顺序（200），保证依赖"先于鉴权拦截器执行"的
        // 切面（如 AI 工具调用安全切面，顺序 199）无须感知本拦截器的存在
        interceptor.setOrder(AuthorizationInterceptorsOrder.PRE_AUTHORIZE.getOrder());

        return interceptor;

    }

    /**
     * {@link RequiresPermission} 注解的鉴权管理器
     * <p>
     * 比对当前认证信息的权限列表与注解声明的权限标识，任意一个命中即授权。
     * 方法未声明注解时返回 {@code null} 表示跳过，交由其他鉴权机制处理。
     * </p>
     */
    private static final class RequiresPermissionAuthorizationManager implements AuthorizationManager<MethodInvocation> {

        @Override
        public AuthorizationDecision check(Supplier<Authentication> authentication, MethodInvocation methodInvocation) {

            RequiresPermission requiresPermission = AnnotationUtils.findAnnotation(methodInvocation.getMethod(), RequiresPermission.class);
            if (requiresPermission == null) {
                return null;
            }

            Set<String> requiredPermissions = Set.of(requiresPermission.value());
            Authentication auth = authentication.get();
            boolean granted = auth != null && auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .anyMatch(requiredPermissions::contains);

            return new AuthorizationDecision(granted);

        }

    }

}
