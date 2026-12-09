package com.maozi.snailjob.job.config;

import com.aizuda.snailjob.model.dto.ExecuteResult;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * SnailJob 任务方法调用切面
 * <p>
 * 拦截方法级 {@code @JobExecutor} 注解任务：声明返回 {@code ExecuteResult} 或 {@code Object} 时原样返回，
 * 其余返回类型（含 void）统一包装为 {@code ExecuteResult.success}；异常原样上抛交由框架按失败处理。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SnailJobInvokeAop {

    /** JobExecutor 注解切点表达式 */
    private static final String POINT = "@annotation(com.aizuda.snailjob.client.job.core.annotation.JobExecutor)";

    /**
     * 环绕通知，按方法声明的返回类型包装任务执行结果
     * <p>
     * 声明返回 {@code ExecuteResult} 或 {@code Object} 时原样返回方法结果，
     * 其余返回类型（含 void）包装为 {@code ExecuteResult.success}。
     * </p>
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return 方法原结果或包装后的 {@code ExecuteResult}
     * @throws Throwable 目标方法抛出的异常原样上抛
     */
    @Around(POINT)
    public Object around(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        MethodSignature signature = (MethodSignature) proceedingJoinPoint.getSignature();

        Object result = proceedingJoinPoint.proceed();

        // 方法声明的返回类型可承载 ExecuteResult 时原样返回，其余（含 void）统一包装为成功结果
        return signature.getMethod().getReturnType().isAssignableFrom(ExecuteResult.class)
                ? result
                : ExecuteResult.success(result);

    }

}
