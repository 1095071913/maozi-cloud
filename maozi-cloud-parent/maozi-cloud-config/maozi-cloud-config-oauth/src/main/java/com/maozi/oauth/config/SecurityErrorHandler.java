package com.maozi.oauth.config;

import com.maozi.common.context.PassThroughExceptionContainer;
import jakarta.annotation.PostConstruct;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Spring Security 权限不足异常处理器
 * <p>
 * 启动时向 {@link PassThroughExceptionContainer} 注册 {@link AccessDeniedException}，
 * 并以最高优先级拦截后原样上抛，避免被全局异常处理器 {@code RestErrorHandler} 吞并为系统错误，
 * 最终交由 {@link PermissionDeniedHandler} 统一响应。
 * </p>
 *
 * @author maozi
 * @date 2026/11/22
 */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class SecurityErrorHandler {

    /**
     * 启动阶段将 {@link AccessDeniedException} 注册为透传异常
     */
    @PostConstruct
    private void registerPassThroughException() {
        PassThroughExceptionContainer.add(AccessDeniedException.class);
    }

    /**
     * 拦截权限不足异常并原样上抛，交由 {@link PermissionDeniedHandler} 统一响应
     *
     * @param e 权限不足异常
     * @return 不会返回，直接抛出异常
     * @throws AccessDeniedException 原样上抛，交由 Spring Security 异常处理机制统一处理
     */
    @ExceptionHandler(AccessDeniedException.class)
    public Object handleAccessDeniedException(AccessDeniedException e) {
        throw e;
    }

}
