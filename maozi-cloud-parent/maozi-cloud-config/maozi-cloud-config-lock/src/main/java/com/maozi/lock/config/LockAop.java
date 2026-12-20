package com.maozi.lock.config;

import cn.hutool.core.collection.CollUtil;
import com.maozi.common.CollectionUtils;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.lock.annotation.Lock;
import com.maozi.lock.annotation.LockKey;
import com.maozi.lock.error.strategy.impl.UnlockTimeoutStrategyEnum;
import com.maozi.lock.lock.LockTypeEnum;
import com.maozi.lock.properties.LockRedissonProperties;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.Ordered;
import org.springframework.core.ParameterNameDiscoverer;
import org.springframework.core.annotation.Order;
import org.springframework.expression.EvaluationContext;
import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;

import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * 分布式锁切面处理器
 * <p>
 * 拦截带有 {@link Lock} 注解的方法，按注解配置自动加锁与释放锁，
 * 支持 SpEL / {@link LockKey} 解析业务键、多种锁类型及超时策略。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Aspect
@Component
@Order(LockAop.ASPECT_ORDER)
public class LockAop {

    /** 切面执行顺序：排在请求入口日志切面（HIGHEST_PRECEDENCE + 1）之后，保证锁异常可被入口日志捕获 */
    static final int ASPECT_ORDER = Ordered.HIGHEST_PRECEDENCE + 2;

    /** SpEL 表达式解析器 */
    private final ExpressionParser parser = new SpelExpressionParser();

    /** 参数名发现器 */
    private final ParameterNameDiscoverer nameDiscoverer = new DefaultParameterNameDiscoverer();

    /** 锁配置属性 */
    @Resource
    private LockRedissonProperties lockRedissonProperties;

    /**
     * 环绕通知，执行加锁、业务逻辑和释放锁
     *
     * @param joinPoint AOP 连接点
     * @param annotation 锁注解实例
     * @return 业务方法执行结果
     * @throws Throwable 业务方法或锁操作抛出的异常
     */
    @Around("@annotation(annotation)")
    public Object around(ProceedingJoinPoint joinPoint, Lock annotation) throws Throwable {

        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        LockTypeEnum type = annotation.type();

        // 解析业务键（来自 SpEL 表达式与 @LockKey 参数）
        String businessKeyName = getKeyName(joinPoint, signature, annotation);

        // 注解未指定锁名称时，默认使用 "类全限定名.方法名"
        String annotationName = annotation.name();
        String lockName = StringUtils.isNotEmpty(annotationName) ? annotationName
                : signature.getDeclaringTypeName() + SymbolConstants.DOT + signature.getName();

        // 拼接业务键（无业务键时为空串；全局前缀与 lock 前缀由 LockTypeEnum 统一追加）
        lockName = lockName + businessKeyName;

        // 解析等待时间与持有时间：注解未指定时回退到全局配置
        long waitTime = resolveDuration(annotation.waitTime(), lockRedissonProperties.getWaitTime());
        long leaseTime = resolveDuration(annotation.leaseTime(), lockRedissonProperties.getLeaseTime());

        // 加锁，失败时按超时策略处理
        type.lock(lockName, waitTime, leaseTime, annotation.lockTimeoutStrategy());

        Object result;

        // 记录业务方法抛出的原始异常，非空时避免解锁异常将其覆盖
        Throwable businessException = null;
        try {
            result = joinPoint.proceed();
        } catch (Throwable e) {
            businessException = e;
            throw e;
        } finally {
            // 业务正常返回时按策略处理解锁失败；已抛异常时将解锁异常作为 suppressed 附加
            if (Objects.isNull(businessException)) {
                type.unlock(lockName, annotation.releaseTimeoutStrategy());
            } else {
                unlockOnBusinessFailure(type, lockName, annotation.releaseTimeoutStrategy(), businessException);
            }
        }

        return result;

    }

    /**
     * 业务方法已抛出异常时的解锁处理
     * <p>
     * 解锁失败只记录日志并作为 suppressed 异常附加到业务异常上，避免在异常传播路径上再抛出异常而覆盖原始异常。
     * </p>
     *
     * @param type 锁类型
     * @param lockName 锁键名
     * @param strategy 解锁超时策略
     * @param businessException 业务方法抛出的原始异常
     */
    private void unlockOnBusinessFailure(LockTypeEnum type, String lockName,
            UnlockTimeoutStrategyEnum strategy, Throwable businessException) {
        try {
            type.unlock(lockName, strategy);
        } catch (RuntimeException unlockException) {
            log.warn("Unlock failed after business exception, lock: {}", lockName, unlockException);
            businessException.addSuppressed(unlockException);
        }
    }

    /**
     * 解析锁生效时长
     * <p>
     * 注解已指定（非 {@link Long#MIN_VALUE}）时以注解为准，否则回退到全局配置；
     * 全局配置未设置时兜底为 {@link LockTypeEnum#DEFAULT_LOCK_TIME}。
     * </p>
     *
     * @param annotationDuration 注解配置的时长（秒）
     * @param configuredDuration 全局配置的时长（秒），可能为 null
     * @return 生效的时长（秒）
     */
    private long resolveDuration(long annotationDuration, Long configuredDuration) {
        if (annotationDuration != Long.MIN_VALUE) {
            return annotationDuration;
        }
        return configuredDuration == null ? LockTypeEnum.DEFAULT_LOCK_TIME : configuredDuration;
    }

    /**
     * 解析并拼接业务锁键
     *
     * @param joinPoint AOP 连接点
     * @param signature 目标方法签名
     * @param lock 锁注解实例
     * @return 拼接后的业务键字符串（无业务键时返回空串）
     */
    private String getKeyName(JoinPoint joinPoint, MethodSignature signature, Lock lock) {

        Method method = signature.getMethod();

        Object target = joinPoint.getTarget();

        Object[] args = joinPoint.getArgs();

        // 解析目标类上最具体的方法，兼容接口代理、CGLIB 代理及父类继承方法
        if (Objects.nonNull(target)) {
            method = AopUtils.getMostSpecificMethod(method, target.getClass());
        }

        // 合并 SpEL 锁键与 @LockKey 参数锁键
        List<String> spelKeys = getSpelDefinitionKey(target, lock.keys(), method, args);
        List<String> parameterKeys = getParameterKey(method.getParameters(), args);
        List<String> keyList = CollectionUtils.newArrayList(spelKeys.size() + parameterKeys.size());
        keyList.addAll(spelKeys);
        keyList.addAll(parameterKeys);

        // 每个业务键前后各拼接 "_"（键间无额外分隔符），形如 "_key1__key2_"
        return CollUtil.join(keyList, SymbolConstants.EMPTY, SymbolConstants.UNDERLINE, SymbolConstants.UNDERLINE);

    }

    /**
     * 解析 SpEL 表达式定义的锁键
     *
     * @param rootObject SpEL 根对象（目标类实例）
     * @param definitionKeys SpEL 表达式数组
     * @param method 目标方法
     * @param parameterValues 方法参数值
     * @return 解析后的锁键列表
     */
    private List<String> getSpelDefinitionKey(Object rootObject, String[] definitionKeys, Method method,
            Object[] parameterValues) {

        // 未配置 SpEL 表达式时直接返回空列表
        if (definitionKeys.length == 0) {
            return Collections.emptyList();
        }

        List<String> definitionKeyList = CollectionUtils.newArrayList(definitionKeys.length);

        EvaluationContext context = new MethodBasedEvaluationContext(rootObject, method,
                parameterValues, nameDiscoverer);

        for (String definitionKey : definitionKeys) {

            if (StringUtils.isNotEmpty(definitionKey)) {

                // 求值 SpEL 表达式并转为 null-safe 字符串
                Object keyObj = parser.parseExpression(definitionKey).getValue(context);
                definitionKeyList.add(ObjectUtils.nullSafeToString(keyObj));

            }

        }

        return definitionKeyList;

    }

    /**
     * 获取带有 {@link LockKey} 注解的参数值作为锁键
     *
     * @param parameters 方法参数数组
     * @param parameterValues 参数值数组
     * @return 锁键列表
     */
    private List<String> getParameterKey(Parameter[] parameters, Object[] parameterValues) {

        List<String> parameterKeys = CollectionUtils.newArrayList(parameters.length);
        for (int i = 0; i < parameters.length; i++) {

            Parameter parameter = parameters[i];

            LockKey keyAnnotation = parameter.getAnnotation(LockKey.class);

            if (keyAnnotation != null) {

                Object parameterValue = parameterValues[i];

                String spel = keyAnnotation.value();

                if (spel.isEmpty()) {
                    // 未指定 SpEL 表达式时直接使用参数字符串值
                    parameterKeys.add(ObjectUtils.nullSafeToString(parameterValue));

                } else {

                    // 指定 SpEL 表达式时以当前参数为根对象求值
                    StandardEvaluationContext context = new StandardEvaluationContext(parameterValue);
                    Object key = parser.parseExpression(spel).getValue(context);
                    parameterKeys.add(ObjectUtils.nullSafeToString(key));

                }

            }

        }

        return parameterKeys;

    }

}
