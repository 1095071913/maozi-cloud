package com.maozi.snailjob.retry.aop;

import cn.hutool.extra.spring.SpringUtil;
import com.aizuda.snailjob.client.core.RetryCondition;
import com.aizuda.snailjob.client.core.retryer.RetryTaskTemplateBuilder;
import com.aizuda.snailjob.client.core.retryer.RetryType;
import com.aizuda.snailjob.client.core.retryer.SnailJobTemplate;
import com.maozi.common.ObjectUtil;
import com.maozi.common.context.TestFlowContext;
import com.maozi.common.context.TraceIdContext;
import com.maozi.common.context.VersionContext;
import com.maozi.snailjob.retry.annotation.RetryTask;
import com.maozi.snailjob.retry.context.RetryContextHolder;
import com.maozi.snailjob.retry.executor.RetryExecutorTask;
import com.maozi.snailjob.retry.param.RetryTaskParam;
import io.opentelemetry.api.trace.Span;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;

import java.beans.Introspector;
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 自定义重试上报切面
 * <p>
 * 拦截标注了 {@code @RetryTask} 注解的方法，处理方法执行失败
 * （抛出异常或结果集判定需要重试）后的重试逻辑。
 * 非重试流量下按注解上报策略处理：{@link RetryType#ONLY_LOCAL} 与 {@link RetryType#LOCAL_REMOTE}
 * 策略先在本地按次数与间隔同步重试；{@link RetryType#ONLY_REMOTE} 策略（以及
 * {@link RetryType#LOCAL_REMOTE} 本地重试失败后）将方法信息封装为 {@link RetryTaskParam}
 * 上报 SnailJob 服务端，由统一重试处理器 {@link RetryExecutorTask} 在服务端调度时远程回调
 * 执行。
 * </p>
 * <p>
 * 重试流量（{@code RetryContextHolder} 已标记）下方法执行结果或异常直接放行，
 * 交由重试执行器根据执行情况判定本轮重试是否成功，避免重复本地重试与上报。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Aspect
@Component
public class RetryTaskReportAop {

    /** RetryTask 注解切点表达式 */
    private static final String POINT = "@annotation(com.maozi.snailjob.retry.annotation.RetryTask)";

    /** 本地重试失败的不可变占位结果，避免重试流程中反复创建等价实例 */
    private static final LocalRetryResult FAILURE = new LocalRetryResult(false, null);

    /**
     * 环绕通知，处理 {@code @RetryTask} 方法失败后的本地重试与远程上报
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return 正常执行无需重试或重试流量直接放行时返回方法原结果，
     * 本地重试成功时返回重试结果，未抛异常且重试耗尽时返回最近一次结果（避免基本类型返回值拆箱 NPE）
     * @throws Throwable 方法执行异常在本地重试与上报处理后原样上抛
     */
    @Around(POINT)
    public Object around(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        // 获取目标方法及其上的 @RetryTask 注解配置
        MethodSignature signature = (MethodSignature) proceedingJoinPoint.getSignature();

        // 目标 Bean 为 JDK 动态代理时签名方法为接口方法，注解可能标注在接口、父类或实现类上；
        // 先换算到最具体方法，再通过 AnnotationUtils.findAnnotation 兼容继承与接口标注
        Method method = signature.getMethod();
        Object target = proceedingJoinPoint.getTarget();
        if (ObjectUtil.isNotNull(target)) {
            method = AopUtils.getMostSpecificMethod(method, target.getClass());
        }
        RetryTask retryTask = AnnotationUtils.findAnnotation(method, RetryTask.class);
        if (Objects.isNull(retryTask)) {
            return proceedingJoinPoint.proceed();
        }

        // 提前解析结果判断器 Bean，首次校验与本地重试循环共用，避免循环内重复调用 SpringUtil.getBean
        RetryCondition retryCondition = resolveRetryCondition(retryTask);

        // 记录最近一次正常返回值与执行异常；是否为重试执行器发起的重试流量
        Object lastResult = null;
        Throwable ex = null;
        boolean retryTraffic = Boolean.TRUE.equals(RetryContextHolder.getRetry());

        try {

            // 执行目标方法
            Object result = proceedingJoinPoint.proceed();

            // 若为重试流量则直接返回数据，交给重试执行器处理
            if (retryTraffic) {
                return result;
            }

            lastResult = result;

            // 结果集校验无需重试时直接返回结果，仍需重试时落入下方重试与上报流程
            if (isResultSatisfied(retryCondition, result)) {
                return result;
            }

        } catch (Error e) {
            // OutOfMemoryError、StackOverflowError 等严重故障不应进入本地休眠重试与远程上报，原样上抛
            throw e;
        } catch (Throwable e) {
            // proceed() 属动态代理调用，按规约以 Throwable 拦截，异常延迟到本地重试与上报处理后上抛
            ex = e;
        }

        // 走到这里说明：方法抛出了异常，或非重试流量下结果集校验判定仍需重试

        // 若为非重试流量则执行本地重试与远程上报，本地重试成功时直接返回重试结果
        if (!retryTraffic) {
            LocalRetryResult retryOutcome =
                    retryAndReport(proceedingJoinPoint, target, signature, method, retryTask, retryCondition);
            if (retryOutcome.success()) {
                return retryOutcome.result();
            }
        }

        if (Objects.nonNull(ex)) {
            throw ex;
        }

        return lastResult;

    }

    /**
     * 按注解上报策略执行本地重试与远程上报
     * <p>
     * {@link RetryType#ONLY_LOCAL} 与 {@link RetryType#LOCAL_REMOTE} 策略先在本地
     * 按次数与间隔同步重试；{@link RetryType#ONLY_REMOTE} 策略（以及
     * {@link RetryType#LOCAL_REMOTE} 本地重试失败后）将方法信息封装为
     * {@link RetryTaskParam} 上报 SnailJob 服务端
     * </p>
     *
     * @param proceedingJoinPoint AOP 连接点
     * @param target 代理目标对象
     * @param signature 方法签名
     * @param method 目标方法
     * @param retryTask RetryTask 注解
     * @param retryCondition 已解析的结果判断器（NoRetry 时为 null）
     * @return 本地重试结果（本地重试未启用或重试失败时为失败结果）
     */
    private LocalRetryResult retryAndReport(ProceedingJoinPoint proceedingJoinPoint, Object target,
            MethodSignature signature, Method method, RetryTask retryTask, RetryCondition retryCondition) {

        RetryType retryStrategy = retryTask.retryStrategy();

        LocalRetryResult localRetryResult = FAILURE;

        // 本地重试
        if (retryStrategy == RetryType.ONLY_LOCAL
                || retryStrategy == RetryType.LOCAL_REMOTE) {

            localRetryResult = localRetry(retryTask.localTimes(), retryTask.localInterval(),
                    proceedingJoinPoint, retryCondition);
            if (localRetryResult.success()) {
                return localRetryResult;
            }

        }

        // 本地重试未启用或失败后，将方法信息封装为重试任务上报 SnailJob 服务端
        if (retryStrategy == RetryType.ONLY_REMOTE
                || retryStrategy == RetryType.LOCAL_REMOTE) {
            reportRetryTask(retryTask.scene(),
                    buildRetryTaskParam(proceedingJoinPoint, target, signature, method, retryTask));
        }

        return localRetryResult;

    }

    /**
     * 封装重试任务参数
     * <p>
     * 携带目标 Bean、方法与入参信息，以及版本、测试流量与链路上下文，
     * 供统一重试处理器在服务端调度时远程回调执行
     * </p>
     *
     * @param proceedingJoinPoint AOP 连接点
     * @param target 代理目标对象
     * @param signature 方法签名
     * @param method 目标方法
     * @param retryTask RetryTask 注解
     * @return 重试任务参数
     */
    private RetryTaskParam buildRetryTaskParam(ProceedingJoinPoint proceedingJoinPoint, Object target,
            MethodSignature signature, Method method, RetryTask retryTask) {

        RetryTaskParam retryTaskParam = new RetryTaskParam();
        retryTaskParam.setBeanName(getBeanName(target, signature));
        retryTaskParam.setMethodName(method.getName());
        retryTaskParam.setParamTypes(signature.getParameterTypes());
        retryTaskParam.setData(proceedingJoinPoint.getArgs());
        retryTaskParam.setVersion(VersionContext.CONTEXT.get());
        retryTaskParam.setTestFlow(TestFlowContext.CONTEXT.get());
        retryTaskParam.setRetryIfResultClassName(retryTask.retryIfResult().getName());

        // OpenTelemetry 无有效追踪上下文时 traceId 为全 0 占位值，
        // 此时回退链路上下文中的 traceId
        String traceId = Span.current().getSpanContext().getTraceId();
        retryTaskParam.setTraceId(TraceIdContext.TRACE_ID_VALUE.equals(traceId)
                ? TraceIdContext.CONTEXT.get()
                : traceId);

        return retryTaskParam;

    }

    /**
     * 解析注解配置的重试结果判断器 Bean
     *
     * @param retryTask RetryTask 注解
     * @return 结果判断器 Bean；未配置（NoRetry）时返回 null
     */
    private RetryCondition resolveRetryCondition(RetryTask retryTask) {
        Class<? extends RetryCondition> retryConditionClass = retryTask.retryIfResult();
        if (RetryCondition.NoRetry.class.isAssignableFrom(retryConditionClass)) {
            return null;
        }
        return SpringUtil.getBean(retryConditionClass);
    }

    /**
     * 通过已解析的重试结果判断器校验方法执行结果是否无需重试
     *
     * @param retryCondition 结果判断器 Bean（为 null 表示未配置判断器）
     * @param result 方法执行结果集
     * @return true 表示无需重试，false 表示结果集仍需重试
     */
    private boolean isResultSatisfied(RetryCondition retryCondition, Object result) {
        return Objects.isNull(retryCondition) || !retryCondition.shouldRetry(result);
    }

    /**
     * 获取代理目标类对应的 Spring Bean 名称
     * <p>
     * 取目标类简单名并将首字母小写作为 Bean 名称（常规类名下与 Spring 默认命名一致），
     * 供重试执行器按名称获取 Bean 动态调用。
     * </p>
     *
     * @param bean 代理目标对象，可能为 null
     * @param signature 方法签名（目标对象为空时用于回退取声明类名）
     * @return Spring Bean 名称
     */
    private String getBeanName(Object bean, MethodSignature signature) {
        Class<?> targetClass = Objects.nonNull(bean) ? bean.getClass() : signature.getDeclaringType();
        // 使用与 Spring 默认 Bean 命名一致的解首字母大写规则，避免前两位均为大写的类名被错误转小写
        return Introspector.decapitalize(targetClass.getSimpleName());
    }

    /**
     * 重试任务上报
     * <p>
     * 以带版本号前缀的业务场景值（{@code RetryExecutorTask.buildScene}）
     * 与统一重试处理器构建上报模板，将方法信息上报 SnailJob 服务端，
     * 由服务端按重试配置调度 {@code RetryExecutorTask} 远程回调执行。
     * </p>
     *
     * @param scene 业务场景值
     * @param retryTaskParam 重试任务参数
     */
    private void reportRetryTask(String scene, RetryTaskParam retryTaskParam) {

        SnailJobTemplate snailJobTemplate = RetryTaskTemplateBuilder.newBuilder()
                .withScene(RetryExecutorTask.buildScene(scene))
                .withExecutorMethod(RetryExecutorTask.class)
                .withParam(retryTaskParam)
                .build();

        try {
            snailJobTemplate.executeRetry();
        } catch (Exception reportException) {
            // 上报失败只记录日志：避免上报异常覆盖方法本身抛出的业务异常，由调用方按原始异常处理（不拦截 Error）
            log.error("Report retry task failed, scene={}", scene, reportException);
        }

    }

    /**
     * 本地重试
     * <p>
     * 按重试次数与间隔时间（秒）循环重新执行目标方法：
     * 执行成功且结果集校验无需重试即视为重试成功结束；
     * 期间抛出的异常忽略后继续下一轮重试，直至次数耗尽返回失败结果。
     * </p>
     *
     * @param localTimes 本地重试次数
     * @param localInterval 本地重试间隔时间（秒）
     * @param proceedingJoinPoint AOP 连接点
     * @param retryCondition 已解析的结果判断器（NoRetry 时为 null）
     * @return 本地重试结果
     */
    private LocalRetryResult localRetry(int localTimes, int localInterval, ProceedingJoinPoint proceedingJoinPoint,
            RetryCondition retryCondition) {

        // 缓存当前线程引用，避免在本地重试循环内重复调用 Thread.currentThread()
        Thread currentThread = Thread.currentThread();

        // 按注解约定的次数执行本地重试（localTimes 小于等于 0 时不执行本地重试）
        for (int currentLocalTimes = 0; currentLocalTimes < localTimes; currentLocalTimes++) {

            // 线程已被中断时不再继续本地重试，直接判定本地重试失败
            if (currentThread.isInterrupted()) {
                break;
            }

            // 执行单次重试，执行异常或结果校验不通过时继续下一轮
            LocalRetryResult retryResult = doSingleRetry(localInterval, proceedingJoinPoint, retryCondition);
            if (retryResult.success()) {
                return retryResult;
            }

        }

        return FAILURE;

    }

    /**
     * 执行单次本地重试
     * <p>
     * 等待重试间隔后重新执行目标方法：
     * 执行成功且结果集校验无需重试即视为本次重试成功；
     * 期间抛出的异常忽略并视为本次失败，交由调用方继续下一轮。
     * </p>
     *
     * @param localInterval 本地重试间隔时间（秒）
     * @param proceedingJoinPoint AOP 连接点
     * @param retryCondition 已解析的结果判断器（NoRetry 时为 null）
     * @return 本次重试结果
     */
    private LocalRetryResult doSingleRetry(int localInterval, ProceedingJoinPoint proceedingJoinPoint,
            RetryCondition retryCondition) {

        try {

            // 等待重试间隔，避免立即重试得到相同结果
            if (localInterval > 0) {
                TimeUnit.SECONDS.sleep(localInterval);
            }

            Object result = proceedingJoinPoint.proceed();
            if (isResultSatisfied(retryCondition, result)) {
                return new LocalRetryResult(true, result);
            }

        } catch (InterruptedException e) {

            // 恢复线程中断标记，避免吞掉中断信号导致后续 sleep 无法及时退出
            Thread.currentThread().interrupt();
            log.warn("local retry interrupted", e);

        } catch (Error e) {
            // Error 类严重故障不吞掉，原样抛出
            throw e;
        } catch (Throwable e) {
            // proceed() 属动态代理调用，按规约以 Throwable 拦截，
            // 记录后由本地重试结果承载失败
            log.warn("local retry invoke error", e);
        }

        return FAILURE;

    }

    /**
     * 本地重试结果
     * <p>
     * {@code RetryTaskReportAop} 内部使用的本地重试结果承载对象，
     * 仅用于切面内传递重试成功状态与成功时的结果集，不参与网络传输。
     * </p>
     *
     * @param success 是否重试成功
     * @param result 重试成功的结果集
     * @author maozi
     * @date 2026/11/08
     */
    private record LocalRetryResult(boolean success, Object result) {}

}
