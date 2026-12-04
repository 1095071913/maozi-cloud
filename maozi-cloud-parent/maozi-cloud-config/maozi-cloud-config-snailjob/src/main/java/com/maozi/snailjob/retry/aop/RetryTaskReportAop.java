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
import org.springframework.stereotype.Component;

import java.beans.Introspector;
import java.lang.reflect.Method;
import java.util.Objects;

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

    /** 秒转毫秒换算因子 */
    private static final long SECONDS_TO_MILLIS = 1000L;

    /**
     * 环绕通知，处理 {@code @RetryTask} 方法失败后的本地重试与远程上报
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return 正常执行无需重试或重试流量直接放行时返回方法原结果，
     * 本地重试成功时返回重试结果，其余情况返回 {@code null}
     * @throws Throwable 方法执行异常在本地重试与上报处理后原样上抛
     */
    @Around(POINT)
    public Object around(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        // 获取目标方法及其上的 @RetryTask 注解配置
        MethodSignature signature = (MethodSignature) proceedingJoinPoint.getSignature();

        // 目标 Bean 为 JDK 动态代理时签名方法为接口方法，注解标注在实现类方法上；
        // 换算到目标类的实际方法后再读取注解（目标对象为空时无法换算，直接使用签名方法）
        Method method = signature.getMethod();
        Object target = proceedingJoinPoint.getTarget();
        if (ObjectUtil.isNotNull(target)) {
            method = AopUtils.getMostSpecificMethod(method, target.getClass());
        }
        RetryTask retryTask = method.getAnnotation(RetryTask.class);

        // 方法执行异常（延迟到本地重试与上报处理后上抛）；
        // 是否为重试执行器发起的重试流量
        Throwable ex = null;
        boolean retryTraffic = Boolean.TRUE.equals(RetryContextHolder.getRetry());

        try {

            // 执行目标方法
            Object result = proceedingJoinPoint.proceed();

            // 若为重试流量则直接返回数据，交给重试执行器处理
            if (retryTraffic) {
                return result;
            }

            // 结果集校验无需重试时直接返回结果，仍需重试时落入下方重试与上报流程
            if (retryCondition(retryTask, result)) {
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
                    retryAndReport(proceedingJoinPoint, signature, method, retryTask);
            if (retryOutcome.success()) {
                return retryOutcome.result();
            }
        }

        if (Objects.nonNull(ex)) {
            throw ex;
        }

        return null;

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
     * @param signature 方法签名
     * @param method 目标方法
     * @param retryTask RetryTask 注解
     * @return 本地重试结果（本地重试未启用或重试失败时为失败结果）
     */
    private LocalRetryResult retryAndReport(ProceedingJoinPoint proceedingJoinPoint, MethodSignature signature,
            Method method, RetryTask retryTask) {

        RetryType retryStrategy = retryTask.retryStrategy();

        LocalRetryResult localRetryResult = new LocalRetryResult(false, null);

        // 本地重试
        if (retryStrategy == RetryType.ONLY_LOCAL
                || retryStrategy == RetryType.LOCAL_REMOTE) {

            localRetryResult = localRetry(retryTask.localTimes(), retryTask.localInterval(),
                    proceedingJoinPoint, retryTask);
            if (localRetryResult.success()) {
                return localRetryResult;
            }

        }

        // 本地重试未启用或失败后，将方法信息封装为重试任务上报 SnailJob 服务端
        if (retryStrategy == RetryType.ONLY_REMOTE
                || retryStrategy == RetryType.LOCAL_REMOTE) {
            reportRetryTask(retryTask.scene(),
                    buildRetryTaskParam(proceedingJoinPoint, signature, method, retryTask));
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
     * @param signature 方法签名
     * @param method 目标方法
     * @param retryTask RetryTask 注解
     * @return 重试任务参数
     */
    private RetryTaskParam buildRetryTaskParam(ProceedingJoinPoint proceedingJoinPoint, MethodSignature signature,
            Method method, RetryTask retryTask) {

        RetryTaskParam retryTaskParam = new RetryTaskParam();
        retryTaskParam.setBeanName(getBeanName(proceedingJoinPoint.getTarget()));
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
     * 通过重试结果判断器校验方法执行结果是否无需重试
     * <p>
     * 未配置结果判断器（NoRetry）时直接视为无需重试，不再调用判断器 Bean。
     * </p>
     *
     * @param retryTask RetryTask 注解
     * @param result 方法执行结果集
     * @return true 表示无需重试，false 表示结果集仍需重试
     */
    private boolean retryCondition(RetryTask retryTask, Object result) {
        Class<? extends RetryCondition> retryCondition = retryTask.retryIfResult();
        return RetryCondition.NoRetry.class.isAssignableFrom(retryCondition)
                || !SpringUtil.getBean(retryCondition).shouldRetry(result);
    }

    /**
     * 获取代理目标类对应的 Spring Bean 名称
     * <p>
     * 取目标类简单名并将首字母小写作为 Bean 名称（常规类名下与 Spring 默认命名一致），
     * 供重试执行器按名称获取 Bean 动态调用。
     * </p>
     *
     * @param bean 代理目标对象
     * @return Spring Bean 名称
     */
    private String getBeanName(Object bean) {
        // 使用与 Spring 默认 Bean 命名一致的解首字母大写规则，避免前两位均为大写的类名被错误转小写
        return Introspector.decapitalize(bean.getClass().getSimpleName());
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
        } catch (Throwable reportException) {
            // 上报失败只记录日志：避免上报异常覆盖方法本身抛出的业务异常，由调用方按原始异常处理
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
     * @param retryTask RetryTask 注解
     * @return 本地重试结果
     */
    private LocalRetryResult localRetry(int localTimes, int localInterval, ProceedingJoinPoint proceedingJoinPoint,
            RetryTask retryTask) {

        // 缓存当前线程引用，避免在本地重试循环内重复调用 Thread.currentThread()
        Thread currentThread = Thread.currentThread();

        // 按注解约定的次数执行本地重试（localTimes 小于等于 0 时不执行本地重试）
        for (int currentLocalTimes = 0; currentLocalTimes < localTimes; currentLocalTimes++) {

            // 线程已被中断时不再继续本地重试，直接判定本地重试失败
            if (currentThread.isInterrupted()) {
                break;
            }

            // 执行单次重试，执行异常或结果校验不通过时继续下一轮
            LocalRetryResult retryResult = doSingleRetry(localInterval, proceedingJoinPoint, retryTask);
            if (retryResult.success()) {
                return retryResult;
            }

        }

        return new LocalRetryResult(false, null);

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
     * @param retryTask RetryTask 注解
     * @return 本次重试结果
     */
    private LocalRetryResult doSingleRetry(int localInterval, ProceedingJoinPoint proceedingJoinPoint,
            RetryTask retryTask) {

        try {

            // 等待重试间隔，避免立即重试得到相同结果
            if (localInterval > 0) {
                Thread.sleep(localInterval * SECONDS_TO_MILLIS);
            }

            Object result = proceedingJoinPoint.proceed();
            if (retryCondition(retryTask, result)) {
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

        return new LocalRetryResult(false, null);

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
