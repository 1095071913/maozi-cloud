package com.maozi.lock.config;

import cn.hutool.core.collection.CollUtil;
import com.maozi.common.CollectionUtil;
import com.maozi.common.constant.SymbolConstant;
import com.maozi.lock.annotation.Lock;
import com.maozi.lock.annotation.LockKey;
import com.maozi.lock.error.strategy.impl.UnLockTimeoutStrategyEnum;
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
 * 拦截带有 {@link com.maozi.lock.annotation.Lock} 注解的方法，
 * 根据注解配置自动获取和释放分布式锁。支持 SpEL 表达式解析锁键、
 * 多种锁类型（可重入锁、公平锁、读写锁）和超时策略。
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

        // 获取方法签名信息，用于后续提取方法名和参数
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();

        // 获取注解中配置的锁类型（可重入锁、公平锁、读锁、写锁）
        LockTypeEnum type = annotation.type();

        // 解析业务键名称（来自 SpEL 表达式或 @LockKey 注解的参数）
        String businessKeyName = getKeyName(joinPoint, signature, annotation);

        // 缓存注解配置的锁名称，避免同一方法内重复调用
        String annotationName = annotation.name();

        // 确定锁名称：如果注解指定了名称则使用指定名称，
        // 否则使用 "类名.方法名" 作为默认锁名称
        String lockName = StringUtils.isNotEmpty(annotationName) ? annotationName
                : signature.getDeclaringTypeName() + SymbolConstant.DOT + signature.getName();

        // 拼接锁键名：锁名称_业务键名
        // （服务名与 lock 前缀由 LockTypeEnum 统一追加，这里不再拼接，避免生成双前缀的锁键）
        lockName = lockName + businessKeyName;

        // 解析等待时间与持有时间：注解未指定时回退到全局配置
        long waitTime = resolveDuration(annotation.waitTime(), lockRedissonProperties.getWaitTime());
        long leaseTime = resolveDuration(annotation.leaseTime(), lockRedissonProperties.getLeaseTime());

        // 执行加锁操作，如果加锁失败则根据配置的策略进行处理
        type.lock(lockName, waitTime, leaseTime, annotation.lockTimeoutStrategy());

        Object result;

        // 业务方法抛出的原始异常，非空时表示解锁异常不能覆盖它
        Throwable businessException = null;
        try {
            result = joinPoint.proceed();
        } catch (Throwable e) {
            businessException = e;
            throw e;
        } finally {
            // 业务方法正常返回时按策略处理解锁失败；已抛出异常时，解锁异常作为 suppressed 附加，不覆盖原始异常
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
            UnLockTimeoutStrategyEnum strategy, Throwable businessException) {
        try {
            type.unlock(lockName, strategy);
        } catch (RuntimeException unlockException) {
            log.warn("Unlock failed after business exception, lock: {}", lockName, unlockException);
            businessException.addSuppressed(unlockException);
        }
    }

    /**
     * 解析生效时长：注解已指定（非 {@link Long#MIN_VALUE}）时以注解为准，
     * 否则回退到全局配置；全局配置也未设置时使用默认锁时长（判空防止自动拆箱 NPE）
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
     * 获取完整的锁键名称
     *
     * @param joinPoint AOP 连接点
     * @param signature 目标方法签名
     * @param lock 锁注解实例
     * @return 拼接后的锁键名称
     */
    private String getKeyName(JoinPoint joinPoint, MethodSignature signature, Lock lock) {

        Method method = signature.getMethod();

        Object target = joinPoint.getTarget();

        Object[] args = joinPoint.getArgs();

        // 解析目标类上最具体的方法（兼容接口代理、CGLIB 代理及父类继承方法，避免 getDeclaredMethod 漏查或抛异常）
        if (Objects.nonNull(target)) {
            method = AopUtils.getMostSpecificMethod(method, target.getClass());
        }

        // 分别收集 SpEL 锁键与 @LockKey 参数锁键，按实际总大小预分配容量避免扩容
        List<String> spelKeys = getSpelDefinitionKey(target, lock.keys(), method, args);
        List<String> parameterKeys = getParameterKey(method.getParameters(), args);
        List<String> keyList = CollectionUtil.newArrayList(spelKeys.size() + parameterKeys.size());
        keyList.addAll(spelKeys);
        keyList.addAll(parameterKeys);

        // 每个业务键前后各拼接 "_"，键之间不加分隔符，形如 "_key1__key2_"
        // （分隔符为空、前缀 "_"、后缀 "_"）
        return CollUtil.join(keyList, SymbolConstant.EMPTY, SymbolConstant.UNDERLINE, SymbolConstant.UNDERLINE);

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

        // 未配置 SpEL 表达式时快速返回，避免无谓创建列表与求值上下文
        if (definitionKeys.length == 0) {
            return Collections.emptyList();
        }

        List<String> definitionKeyList = CollectionUtil.newArrayList(definitionKeys.length);

        // 基于方法的 SpEL 求值上下文只依赖方法与参数，循环内复用，避免每个表达式都重新创建
        EvaluationContext context = new MethodBasedEvaluationContext(rootObject, method,
                parameterValues, nameDiscoverer);

        for (String definitionKey : definitionKeys) {

            if (StringUtils.isNotEmpty(definitionKey)) {

                // 解析 SpEL 表达式并获取实际值，例如 "#orderId" 会被解析为实际的订单 ID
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

        List<String> parameterKeys = CollectionUtil.newArrayList(parameters.length);
        for (int i = 0; i < parameters.length; i++) {

            Parameter parameter = parameters[i];

            // 缓存参数上的 @LockKey 注解，避免同一方法内重复调用
            LockKey keyAnnotation = parameter.getAnnotation(LockKey.class);

            // 检查参数上是否有 @LockKey 注解
            if (keyAnnotation != null) {

                Object parameterValue = parameterValues[i];

                String spel = keyAnnotation.value();

                if (spel.isEmpty()) {
                    // 如果 @LockKey 未指定 SpEL 表达式，直接使用参数的 toString 值作为锁键
                    parameterKeys.add(ObjectUtils.nullSafeToString(parameterValue));

                } else {

                    // 如果 @LockKey 指定了 SpEL 表达式，则以参数对象为根对象解析表达式
                    // 例如参数为 User 对象，表达式为 "id"，则提取 user.getId() 的值
                    StandardEvaluationContext context = new StandardEvaluationContext(parameterValue);
                    Object key = parser.parseExpression(spel).getValue(context);
                    parameterKeys.add(ObjectUtils.nullSafeToString(key));

                }

            }

        }

        return parameterKeys;

    }

}
