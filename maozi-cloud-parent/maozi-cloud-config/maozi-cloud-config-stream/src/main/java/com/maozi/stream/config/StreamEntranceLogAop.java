/*
 * Copyright 2012-2018 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package com.maozi.stream.config;

import com.maozi.common.EnvironmentUtil;
import com.maozi.common.LogUtil;
import com.maozi.common.ObjectUtil;
import com.maozi.common.constant.LogTag;
import com.maozi.common.constant.SymbolConstant;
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
@Order(value = Ordered.HIGHEST_PRECEDENCE + 1)
public class StreamEntranceLogAop {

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
     * @throws Throwable 切面或业务异常
     */
    @Around(POINT)
    public Consumer<Message<Object>> doAround(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        // 执行目标方法取得原始消费者，随后返回包装了日志逻辑的新消费者
        Consumer<Object> resultData = (Consumer<Object>) proceedingJoinPoint.proceed();

        return (message) -> consumeWithLog(message, resultData, proceedingJoinPoint);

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

            // 从消息头中恢复版本号、测试流量标记与当前登录用户信息到链路上下文；
            // 放在 try 内：恢复过程中任一步失败，已在 try 之前写入的上下文也能在 finally 中被清理
            restoreContextFromHeaders(headers);

            // 执行消息消费逻辑
            resultData.accept(message);

            // 非生产环境直接记录消息参数；生产环境为避免参数外泄，仅在异常时补充记录
            if (EnvironmentUtil.notEnvironment(EnvironmentTypeEnum.PROD)) {
                logs.put(LogTag.PARAM, message.getPayload().toString());
            }

        } catch (Throwable e) {

            ex = e;

            // 生产环境异常时补充记录消息参数
            logs.put(LogTag.PARAM, message.getPayload().toString());

            // 异常原样上抛，交由消息容器按消费失败处理（含 Error，避免被误记为消费成功）
            throw e;

        } finally {

            try {

                // 记录消息处理过程中的 SQL 日志
                StringBuilder sqlLog = SqlLogContext.CONTEXT.get();
                if (ObjectUtil.isNotNull(sqlLog)) {
                    logs.put(LogTag.SQL, sqlLog.toString());
                }

                // 按处理结果以 info/error 级别输出日志
                LogUtil.log(log, ObjectUtil.isNotNull(ex), logs, ex);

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

        logs.put(LogTag.TYPE, LogCommonTypeEnum.MQ.getDesc());

        // 非 RocketMQ 绑定器传输时消息头不存在，判空后按需记录，避免消费前置逻辑 NPE
        Object messageId = headers.get(HEADER_ROCKET_MQ_MESSAGE_ID);
        if (messageId != null) {
            logs.put(LOG_TAG_MESSAGE_ID, messageId.toString());
        }

        Object topic = headers.get(HEADER_ROCKET_MQ_TOPIC);
        if (topic != null) {
            logs.put(LOG_TAG_TOPIC, topic.toString());
        }

        logs.put(LogTag.FUNCTION, signature.getDeclaringTypeName()
                + SymbolConstant.COLON + signature.getName());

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
        if (ObjectUtil.isNotNull(versionObj)) {
            VersionContext.CONTEXT.set(versionObj.toString());
        }

        // 从消息头中提取测试流量标记设置到链路上下文
        Object testFlowObj = headers.get(TestFlowContext.KEY);
        if (ObjectUtil.isNotNull(testFlowObj)) {
            TestFlowContext.CONTEXT.set(testFlowObj.toString());
        }

        // 从消息头中提取当前登录用户信息设置到链路上下文
        Object currentUserInfoObj = headers.get(CurrentUserInfoContext.KEY);
        if (ObjectUtil.isNotNull(currentUserInfoObj)) {
            CurrentUserInfoContext.CONTEXT.set(currentUserInfoObj.toString());
        }

    }

}
