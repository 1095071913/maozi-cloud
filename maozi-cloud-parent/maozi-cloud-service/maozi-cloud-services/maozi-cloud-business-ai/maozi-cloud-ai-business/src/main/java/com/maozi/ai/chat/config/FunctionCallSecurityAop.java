package com.maozi.ai.chat.config;

import com.maozi.common.CollectionUtils;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.dto.CurrentUserInfoDTO;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.service.annotation.permission.RequiresPermission;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * AI 工具调用权限校验切面
 * <p>
 * SSE 流式对话中 {@link Tool} 工具方法运行在 Reactor 线程，原生 {@code SecurityContext} 无法自动跨线程传递。
 * 本切面先于 {@link RequiresPermission} 鉴权拦截器执行，从链路上下文补齐当前用户认证信息交由内层拦截器鉴权，
 * 并在执行完毕后恢复原有上下文或清空，防止认证信息残留到线程池线程。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/8/30
 */
@Aspect
@Component
@Order(FunctionCallSecurityAop.ORDER_BEFORE_PRE_AUTHORIZE)
public class FunctionCallSecurityAop {

    /**
     * 切面顺序：须先于 {@code @RequiresPermission} 鉴权拦截器
     * （顺序 200，见 maozi-cloud-config-oauth 的 RequiresPermissionConfig）执行
     */
    public static final int ORDER_BEFORE_PRE_AUTHORIZE = 199;

    /**
     * 环绕通知：为标注 {@code @RequiresPermission} 的 AI 工具方法临时补齐当前用户认证上下文后放行
     *
     * @param joinPoint AOP 连接点
     * @return 目标方法执行结果
     * @throws Throwable 未登录、权限校验不通过或目标方法执行异常时抛出
     */
    @Around("@annotation(org.springframework.ai.tool.annotation.Tool)")
    public Object doAround(ProceedingJoinPoint joinPoint) throws Throwable {

        Method method = ((MethodSignature) joinPoint.getSignature()).getMethod();

        // 未标注 @RequiresPermission（含父类、接口及元注解）时无需鉴权，直接放行
        RequiresPermission requiresPermission = AnnotationUtils.findAnnotation(method, RequiresPermission.class);
        if (requiresPermission == null) {
            return joinPoint.proceed();
        }

        // 记录线程原有认证上下文，避免覆盖外层已认证线程的上下文
        SecurityContext previousContext = SecurityContextHolder.getContext();
        boolean hasPreviousAuthentication = Objects.nonNull(previousContext.getAuthentication());

        try {
            // 临时写入基于链路上下文构建的认证信息，供内层 @RequiresPermission 拦截器校验
            SecurityContext securityContext = SecurityContextHolder.createEmptyContext();
            securityContext.setAuthentication(buildAuthentication());
            SecurityContextHolder.setContext(securityContext);
            return joinPoint.proceed();
        } finally {
            if (hasPreviousAuthentication) {
                SecurityContextHolder.setContext(previousContext);
            } else {
                // 清空 SecurityContext，避免认证信息残留到线程池线程
                SecurityContextHolder.clearContext();
            }
        }

    }

    /**
     * 基于链路上下文当前用户构建认证信息
     * <p>
     * 从 {@link CurrentUserInfoContext}（TransmittableThreadLocal）直接读取当前用户及权限标识
     * （不发起 RPC 查询），构建已认证令牌。
     * </p>
     *
     * @return 携带当前用户权限标识的认证信息
     * @throws BusinessResultException 链路上下文中不存在登录用户（未登录）时抛出
     */
    private Authentication buildAuthentication() {

        // 链路上下文中无登录用户时直接拒绝，避免默认放行
        CurrentUserInfoDTO currentUserInfo = CurrentUserInfoContext.CONTEXT.get();
        if (Objects.isNull(currentUserInfo)) {
            throw new BusinessResultException(SystemErrorCode.PERMISSION_ERROR);
        }

        List<String> permissions = currentUserInfo.getPermissions();
        List<GrantedAuthority> authorities = CollectionUtils.isEmpty(permissions)
                ? CollectionUtils.newArrayList()
                : permissions.stream().map(SimpleGrantedAuthority::new).collect(Collectors.toList());

        return new UsernamePasswordAuthenticationToken(currentUserInfo.getUsername(), null, authorities);

    }

}
