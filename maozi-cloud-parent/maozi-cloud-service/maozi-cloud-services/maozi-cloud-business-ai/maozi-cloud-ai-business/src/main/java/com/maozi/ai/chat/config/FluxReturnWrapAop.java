package com.maozi.ai.chat.config;

import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Flux;

/**
 * Flux 返回值包装切面
 * <p>
 * 拦截 {@code api.impl} 包及子包下返回值为 {@link Flux} 的方法，执行顺序高于入口日志切面
 * （{@code AbstractRequestEntranceLogAop}，{@code HIGHEST_PRECEDENCE + 1}）。
 * 内层日志切面捕获异常后会返回非 {@link Flux} 的统一错误结果，本切面在最外层将其包装为
 * {@link Flux}，避免返回类型不匹配导致流式接口响应失败。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/8/17
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class FluxReturnWrapAop {

    /** 切点表达式：拦截 api.impl 包及其子包下返回值类型为 Flux 的方法 */
    private static final String POINT = "execution(public reactor.core.publisher.Flux com.maozi.ai.chat.api.impl..*(..))";

    /**
     * 环绕通知：将非 Flux 返回值包装为 Flux（返回 null 时转为 Flux.empty()）
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return Flux 包装后的方法执行结果
     * @throws Throwable 目标方法执行失败时抛出
     */
    @Around(POINT)
    public Object doAround(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        Object result = proceedingJoinPoint.proceed();

        if (result instanceof Flux<?>) {
            return result;
        }

        // 返回值为 null 时返回空流，避免 Flux.just 抛出空指针异常
        if (result == null) {
            return Flux.empty();
        }

        // 非 Flux 返回值（如内层日志切面兜底的统一错误结果）包装为单元素 Flux
        return Flux.just(result);

    }

}
