package com.maozi.stream.config;

import com.maozi.common.EnvironmentUtils;
import com.maozi.common.LogUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.context.AbstractRequestContextHolder;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.context.SqlLogContext;
import com.maozi.common.context.TestFlowContext;
import com.maozi.common.context.VersionContext;
import com.maozi.common.enums.EnvironmentTypeEnum;
import com.maozi.common.enums.LogCommonTypeEnum;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageHeaders;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Stream 消息入口日志切面
 * <p>
 * 拦截 Spring Cloud Stream 消费者方法，在消息处理前后记录日志信息，
 * 包括消息 ID、Topic、处理函数名、消息参数和 SQL 日志。
 * 从消息头中恢复版本号、测试流量标记与当前登录用户信息到链路上下文。
 * 异常时以 error 级别记录异常信息与堆栈。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Aspect
@Component
@Order(StreamEntranceLogAop.ASPECT_ORDER)
public class StreamEntranceLogAop {

    /** 切面执行顺序：排在最高优先级之后第 1 位，与其余入口日志切面保持一致 */
    static final int ASPECT_ORDER = Ordered.HIGHEST_PRECEDENCE + 1;

    /** 入口日志 Map 的初始容量 */
    private static final int LOG_MAP_INITIAL_CAPACITY = 16;

    /** 日志中 Topic 的标签 */
    private static final String LOG_TAG_TOPIC = "Topic";

    /** 日志中消息 ID 的标签 */
    private static final String LOG_TAG_MESSAGE_ID = "MessageId";

    /** RocketMQ Topic 的消息头键名 */
    private static final String HEADER_ROCKET_MQ_TOPIC = "ROCKET_MQ_TOPIC";

    /** RocketMQ 消息 ID 的消息头键名 */
    private static final String HEADER_ROCKET_MQ_MESSAGE_ID = "ROCKET_MQ_MESSAGE_ID";

    /** Stream 消费者方法切点表达式 */
    private static final String POINT = "execution(java.util.function.Consumer com.maozi.*.*.stream..*(..))";

    /**
     * 环绕通知，包装消息消费者并记录处理日志
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return 包装后的消息消费者
     * @throws IllegalStateException 目标方法返回值不是 {@link Consumer} 类型时抛出
     * @throws Throwable             切面或业务异常
     */
    @SuppressWarnings("unchecked")
    @Around(POINT)
    public Consumer<Message<Object>> doAround(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        // 执行目标方法取得原始消费者，校验类型后返回包装了日志逻辑的新消费者
        Object proceeded = proceedingJoinPoint.proceed();
        if (!(proceeded instanceof Consumer<?> consumer)) {
            throw new IllegalStateException("Stream 消费者切面期望返回 Consumer 类型，实际为: "
                    + (proceeded == null ? "null" : proceeded.getClass().getName()));
        }
        Consumer<Object> resultData = (Consumer<Object>) consumer;

        return message -> consumeWithLog(message, resultData, proceedingJoinPoint);

    }

    /**
     * 执行消息消费并记录处理日志
     * <p>
     * 记录消息头信息、恢复链路上下文后执行消费逻辑，
     * 按处理结果以对应级别输出日志，并清理线程上下文防止数据泄漏
     * </p>
     *
     * @param message 消息对象
     * @param resultData 目标消费者
     * @param proceedingJoinPoint AOP 连接点
     */
    private void consumeWithLog(Message<Object> message, Consumer<Object> resultData,
            ProceedingJoinPoint proceedingJoinPoint) {

        // 消息头
        MessageHeaders headers = message.getHeaders();

        // 日志信息集合
        Map<String, String> logs = new LinkedHashMap<>(LOG_MAP_INITIAL_CAPACITY);

        // 记录消息类型、消息 ID、Topic 与消费方法
        fillMessageLogs(headers, logs, proceedingJoinPoint.getSignature());

        Throwable ex = null;
        try {

            // 从消息头恢复链路上下文（置于 try 内，确保任一步失败时已写入的部分上下文也能在 finally 中清理）
            restoreContextFromHeaders(headers);

            // 执行消息消费逻辑
            resultData.accept(message);

            // 非生产环境直接记录消息参数；生产环境为避免参数外泄，仅在异常时补充记录
            if (EnvironmentUtils.notEnvironment(EnvironmentTypeEnum.PROD)) {
                logs.put(LogTagConstants.PARAM, Objects.toString(message.getPayload(), null));
            }

        } catch (Throwable e) {

            ex = e;

            // 生产环境异常时补充记录消息参数
            logs.put(LogTagConstants.PARAM, Objects.toString(message.getPayload(), null));

            // 异常原样上抛，交由消息容器按消费失败处理（含 Error，避免被误记为消费成功）
            throw e;

        } finally {

            try {

                // 记录消息处理过程中的 SQL 日志
                StringBuilder sqlLog = SqlLogContext.CONTEXT.get();
                if (ObjectUtils.isNotNull(sqlLog)) {
                    logs.put(LogTagConstants.SQL, sqlLog.toString());
                }

                // 按处理结果以 info/error 级别输出日志
                LogUtils.log(log, ObjectUtils.isNotNull(ex), logs, ex);

            } catch (Exception logEx) {
                // 日志输出异常不得覆盖原始消费异常，仅降级记录
                log.warn("Output stream entrance log failed", logEx);
            } finally {
                // 无论日志输出是否异常都清理线程上下文，防止线程池复用导致数据泄漏
                AbstractRequestContextHolder.clearContext();
            }

        }

    }

    /**
     * 填充消息链路日志
     * <p>
     * 记录消息类型、消息 ID、Topic 与消费方法到日志集合。
     * </p>
     *
     * @param headers 消息头
     * @param logs 日志信息集合
     * @param signature 消费方法签名
     */
    private void fillMessageLogs(MessageHeaders headers, Map<String, String> logs, Signature signature) {

        logs.put(LogTagConstants.TYPE, LogCommonTypeEnum.MQ.getDesc());

        // 非 RocketMQ 绑定器传输时消息头不存在，判空后按需记录，避免消费前置逻辑 NPE
        Object messageId = headers.get(HEADER_ROCKET_MQ_MESSAGE_ID);
        if (messageId != null) {
            logs.put(LOG_TAG_MESSAGE_ID, messageId.toString());
        }

        Object topic = headers.get(HEADER_ROCKET_MQ_TOPIC);
        if (topic != null) {
            logs.put(LOG_TAG_TOPIC, topic.toString());
        }

        logs.put(LogTagConstants.FUNCTION, signature.getDeclaringTypeName()
                + SymbolConstants.COLON + signature.getName());

    }

    /**
     * 从消息头恢复链路上下文
     * <p>
     * 将消息头中的版本号、测试流量标记与当前登录用户信息
     * 设置到对应链路上下文，供消费逻辑与日志读取。
     * </p>
     *
     * @param headers 消息头
     */
    private void restoreContextFromHeaders(MessageHeaders headers) {

        // 从消息头中提取版本号设置到链路上下文
        Object versionObj = headers.get(VersionContext.KEY);
        if (ObjectUtils.isNotNull(versionObj)) {
            VersionContext.CONTEXT.set(versionObj.toString());
        }

        // 从消息头中提取测试流量标记设置到链路上下文
        Object testFlowObj = headers.get(TestFlowContext.KEY);
        if (ObjectUtils.isNotNull(testFlowObj)) {
            TestFlowContext.CONTEXT.set(testFlowObj.toString());
        }

        // 从消息头中提取当前登录用户信息设置到链路上下文
        Object currentUserInfoObj = headers.get(CurrentUserInfoContext.KEY);
        if (ObjectUtils.isNotNull(currentUserInfoObj)) {
            CurrentUserInfoContext.CONTEXT.set(currentUserInfoObj.toString());
        }

    }

}
