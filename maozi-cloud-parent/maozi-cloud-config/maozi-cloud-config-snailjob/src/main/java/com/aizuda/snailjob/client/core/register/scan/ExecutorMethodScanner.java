package com.aizuda.snailjob.client.core.register.scan;

import com.aizuda.snailjob.client.core.IdempotentIdGenerate;
import com.aizuda.snailjob.client.core.RetryCondition;
import com.aizuda.snailjob.client.core.Scanner;
import com.aizuda.snailjob.client.core.annotation.ExecutorMethodRegister;
import com.aizuda.snailjob.client.core.callback.complete.RetryCompleteCallback;
import com.aizuda.snailjob.client.core.retryer.RetryType;
import com.aizuda.snailjob.client.core.retryer.RetryerInfo;
import com.aizuda.snailjob.client.core.strategy.ExecutorMethod;
import com.aizuda.snailjob.common.log.SnailJobLog;
import com.maozi.common.CollectionUtil;
import com.maozi.snailjob.retry.annotation.RetryTask;
import com.maozi.snailjob.retry.executor.RetryExecutorTask;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.BeansException;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationContextAware;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 重试执行器扫描器
 * <p>
 * 启动时扫描 Spring 容器中带 {@code @ExecutorMethodRegister} 注解的 Bean，
 * 解析其执行器信息并注册为 SnailJob 重试执行器。
 * 在原生框架逻辑基础上扩展：当扫描到自定义统一重试处理器
 * {@code RetryExecutorTask} 时，会进一步扫描容器中所有带 {@code @RetryTask}
 * 注解的方法，为每个方法克隆一份绑定该统一处理器的注册信息，
 * 实现业务方法零配置接入远程重试。
 * </p>
 *
 * @author : opensnail
 * @date : 2023-05-10 11:10
 */
@Component
public class ExecutorMethodScanner implements Scanner, ApplicationContextAware {

    /** 重试执行器结果列表默认初始容量 */
    private static final int DEFAULT_RETRYER_CAPACITY = 16;

    /** 统一重试执行器的执行方法名 */
    private static final String EXECUTOR_METHOD_NAME = "doExecute";

    /** 统一处理器克隆注册信息时的本地重试次数 */
    private static final int UNIFIED_HANDLER_LOCAL_RETRY_TIMES = 1;

    /** 统一处理器克隆注册信息时的本地重试间隔 */
    private static final int UNIFIED_HANDLER_LOCAL_RETRY_INTERVAL = 1;

    /** Spring 应用上下文，用于扫描时获取容器中的 Bean */
    private ApplicationContext applicationContext;

    /**
     * 扫描容器中的重试执行器并构建注册信息
     * <p>
     * 遍历容器中所有 Bean，解析带 {@code @ExecutorMethodRegister} 注解的执行器：
     * 若为自定义统一重试处理器 {@code RetryExecutorTask}，则再遍历所有 Bean 的方法，
     * 为每个带 {@code @RetryTask} 注解的方法克隆一份注册信息并绑定统一处理器；
     * 其余执行器按原生框架逻辑直接注册。
     * </p>
     *
     * @return 重试执行器注册信息列表
     */
    @Override
    public List<RetryerInfo> doScan() {
        List<RetryerInfo> retryerInfoList = CollectionUtil.newArrayList(DEFAULT_RETRYER_CAPACITY);
        String[] beanDefinitionNames = applicationContext.getBeanNamesForType(Object.class, false, true);

        // 缓存统一重试处理器类名，避免在遍历全部 Spring Bean 时重复获取
        String retryExecutorTaskClassName = RetryExecutorTask.class.getName();

        for (String beanDefinitionName : beanDefinitionNames) {
            Object bean = applicationContext.getBean(beanDefinitionName);
            ExecutorMethodRegister annotation = AnnotationUtils.findAnnotation(
                    AopUtils.getTargetClass(bean), ExecutorMethodRegister.class);
            if (Objects.isNull(annotation)) {
                continue;
            }

            RetryerInfo retryerInfo = resolvingRetryable(annotation, bean);
            if (Objects.isNull(retryerInfo)) {
                continue;
            }

            // 扫描到自定义统一重试处理器时，为所有 @RetryTask 方法绑定该处理器
            if (retryExecutorTaskClassName.equals(retryerInfo.getExecutorClassName())) {
                scanRetryTaskMethods(beanDefinitionNames, retryerInfo, retryerInfoList);
            } else {
                retryerInfoList.add(retryerInfo);
            }
        }

        return retryerInfoList;
    }

    /**
     * 扫描容器中全部 Bean 上标注了 {@link RetryTask} 的方法并克隆注册信息
     *
     * @param beanDefinitionNames 容器内全部 Bean 名称数组
     * @param templateRetryerInfo 统一重试处理器模板信息
     * @param retryerInfoList 收集注册信息的目标列表
     */
    private void scanRetryTaskMethods(String[] beanDefinitionNames, RetryerInfo templateRetryerInfo,
            List<RetryerInfo> retryerInfoList) {
        for (String retryBeanDefinitionName : beanDefinitionNames) {
            Object beanObj = applicationContext.getBean(retryBeanDefinitionName);
            // 统一通过 AopUtils.getTargetClass 解析目标原始类，同时兼容 CGLIB 与 JDK 动态代理
            Class<?> clazz = AopUtils.getTargetClass(beanObj);

            for (Method method : clazz.getDeclaredMethods()) {
                RetryTask retryTask = AnnotationUtils.findAnnotation(method, RetryTask.class);
                if (Objects.nonNull(retryTask)) {
                    retryerInfoList.add(copyRetryerInfo(retryTask, templateRetryerInfo));
                }
            }
        }
    }

    /**
     * 以自定义统一重试处理器注册信息为模板，
     * 结合 RetryTask 注解属性构建业务场景注册信息
     * <p>
     * 执行器信息保持不变（重试流量统一回调 {@code RetryExecutorTask.doExecute}），
     * 场景值替换为带版本号前缀的注解业务场景值（{@code RetryExecutorTask.buildScene}，
     * 按应用版本隔离重试流量），上报与重试属性改用 {@code RetryTask} 注解配置，
     * 使业务侧通过 {@code RetryTaskTemplateBuilder}
     * 按业务场景值 + 统一处理器上报时可命中对应注册信息。
     * </p>
     *
     * @param retryTask RetryTask 注解
     * @param retryerInfo 自定义统一重试处理器注册信息
     * @return RetryTask 代理方法对应的重试注册信息
     */
    private RetryerInfo copyRetryerInfo(RetryTask retryTask, RetryerInfo retryerInfo) {
        return new RetryerInfo(RetryExecutorTask.buildScene(retryTask.scene()),
                retryerInfo.getExecutorClassName(),
                retryerInfo.getInclude(),
                retryerInfo.getExclude(),
                retryerInfo.getExecutor(),
                retryerInfo.getMethod(),
                retryTask.retryStrategy(),
                retryTask.localTimes(),
                retryTask.localInterval(),
                retryTask.idempotentId(),
                retryTask.bizNo(),
                retryerInfo.getExecutorMethod(),
                retryerInfo.isThrowException(),
                retryTask.retryCompleteCallback(),
                retryTask.async(),
                retryTask.forceReport(),
                retryTask.timeout(),
                retryTask.unit(),
                retryerInfo.getRetryCondition()
        );
    }

    /**
     * 解析执行器 Bean 上的 {@code @ExecutorMethodRegister} 注解，构建重试注册信息
     * <p>
     * 固定采用仅远程重试策略（{@code RetryType.ONLY_REMOTE}）、本地重试 1 次、
     * 间隔 1（本地不重试，重试交由服务端调度），执行方法固定为
     * {@code doExecute(Object)}，执行异常时抛出，结果判断器为 {@code RetryCondition.NoRetry}。
     * </p>
     *
     * @param retryable 执行器上的 @ExecutorMethodRegister 注解
     * @param executor 执行器 Bean 实例
     * @return 重试注册信息；解析异常（如缺少 doExecute 方法）时记录日志并返回 null
     */
    private RetryerInfo resolvingRetryable(ExecutorMethodRegister retryable, Object executor) {

        if (!(executor instanceof ExecutorMethod)) {
            SnailJobLog.LOCAL.error("Bean annotated with @ExecutorMethodRegister does not implement ExecutorMethod: {}",
                    executor.getClass().getName());
            return null;
        }

        // 已校验 executor 实现 ExecutorMethod，安全转换为其子类型 Class
        Class<? extends ExecutorMethod> executorClass = executor.getClass().asSubclass(ExecutorMethod.class);

        try {
            Class<?> executorNotProxy = AopUtils.getTargetClass(executor);
            String executorClassName = executorNotProxy.getName();
            Class<? extends IdempotentIdGenerate> idempotentIdGenerate = retryable.idempotentId();
            Method executorMethod = executorNotProxy.getMethod(EXECUTOR_METHOD_NAME, Object.class);
            Class<? extends RetryCompleteCallback> retryCompleteCallback = retryable.retryCompleteCallback();
            boolean async = retryable.async();
            long timeout = retryable.timeout();
            TimeUnit unit = retryable.unit();
            boolean forceReport = retryable.forceReport();

            return new RetryerInfo(retryable.scene(),
                    executorClassName,
                    new HashSet<>(0),
                    new HashSet<>(0),
                    executor,
                    executorMethod,
                    RetryType.ONLY_REMOTE,
                    UNIFIED_HANDLER_LOCAL_RETRY_TIMES,
                    UNIFIED_HANDLER_LOCAL_RETRY_INTERVAL,
                    idempotentIdGenerate,
                    retryable.bizNo(),
                    executorClass,
                    true,
                    retryCompleteCallback,
                    async,
                    forceReport,
                    timeout,
                    unit,
                    RetryCondition.NoRetry.class
            );
        } catch (Exception e) {
            // 末尾异常对象单独作为堆栈参数，不占占位符
            SnailJobLog.LOCAL.error("Error loading retry information for {}", executorClass.getName(), e);
        }

        return null;
    }

    /**
     * 注入 Spring 应用上下文（容器回调）
     *
     * @param applicationContext Spring 应用上下文
     * @throws BeansException 接口声明异常，本实现不会抛出
     */
    @Override
    public void setApplicationContext(ApplicationContext applicationContext) throws BeansException {
        this.applicationContext = applicationContext;
    }
}
