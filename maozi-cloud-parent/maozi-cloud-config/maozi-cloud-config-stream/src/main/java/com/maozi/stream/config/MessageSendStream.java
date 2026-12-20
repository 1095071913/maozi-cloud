package com.maozi.stream.config;

import com.maozi.common.CollectionUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.context.ApplicationEnvironmentContext;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.context.TestFlowContext;
import com.maozi.common.context.VersionContext;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.stream.enums.DelayMessageLevelEnum;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.apache.rocketmq.common.message.MessageConst;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.stream.function.StreamBridge;
import org.springframework.integration.support.MessageBuilder;
import org.springframework.messaging.Message;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 消息发送工具
 * <p>
 * 基于 Spring Cloud Stream 的 {@link StreamBridge} 封装消息发送功能，
 * 支持灰度版本路由、消息标签（Tag）和延迟消息级别。
 * 自动从服务发现中获取灰度版本信息，在消息头中设置灰度标识。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class MessageSendStream {

    /** Gray 灰度版本消息头键（写入用于灰度路由的版本号） */
    private static final String HEADER_GRAY = "Gray";

    /**
     * RocketMQ 延迟级别偏移量：延迟级别从 1 开始计数，
     * 而枚举值从 0 开始，发送时需加该偏移
     */
    private static final int DELAY_LEVEL_OFFSET = 1;

    /** 资源名称：延迟消息级别，用于异常提示信息 */
    private static final String RESOURCE_NAME_DELAY_LEVEL = "延迟消息级别";

    /** Stream 桥接器，用于动态发送消息 */
    @Resource
    private StreamBridge stream;

    /** 服务发现客户端，用于获取灰度版本信息 */
    @Resource
    private DiscoveryClient discoveryClient;

    /**
     * 发送消息（完整参数）
     * <p>
     * 根据当前服务实例的版本信息，在消息头中设置灰度标识。
     * 若当前版本没有对应的服务实例，则回退到默认版本。
     * </p>
     *
     * @param bindingName 绑定名称
     * @param message 消息对象
     * @param <D> 消息数据类型
     * @return 是否发送成功
     */
    public <D> Boolean sendMessage(String bindingName, Message<D> message) {

        // 基于原消息构建 MessageBuilder，用于追加消息头
        MessageBuilder<D> messageBuilder = MessageBuilder.fromMessage(message);

        // 当前请求版本号，链路上下文未设置时取默认版本 main
        String version = VersionContext.CONTEXT.get();

        // 保留原始版本号（version 可能被下方灰度回退逻辑覆盖），供 X-Version 头透传
        String originalVersion = version;

        // 仅非默认版本时才查询注册中心判断该灰度版本是否存在存活实例；
        // 无存活实例时灰度标识回退为默认版本，避免默认版本常态下的无效服务发现与全量分组开销
        if (!VersionContext.APPLICATION_DEFAULT_VERSION.equals(version)
                && !hasAliveInstanceForVersion(version)) {
            version = VersionContext.APPLICATION_DEFAULT_VERSION;
        }

        // Gray 头写入用于灰度路由的版本（可能已回退为默认版本）
        messageBuilder.setHeader(HEADER_GRAY, version);
        // X-Version 头透传原始版本号，供消费端恢复链路上下文
        messageBuilder.setHeader(VersionContext.KEY, originalVersion);
        // 透传测试流量标记，供消费端恢复链路上下文
        messageBuilder.setHeader(TestFlowContext.KEY, TestFlowContext.CONTEXT.get());

        // 透传当前用户信息：消费端按 JSON 反序列化恢复上下文，必须以 JSON 字符串传递（而非对象的 toString）
        String currentUserInfoJson = CurrentUserInfoContext.CONTEXT.getJson();
        if (StringUtils.isNotEmpty(currentUserInfoJson)) {
            messageBuilder.setHeader(CurrentUserInfoContext.KEY, currentUserInfoJson);
        }

        return stream.send(bindingName, messageBuilder.build());

    }

    /**
     * 判断当前服务是否存在与指定灰度版本匹配的存活实例
     *
     * @param targetVersion 目标灰度版本号
     * @return 存在匹配实例返回 true，否则返回 false
     */
    private boolean hasAliveInstanceForVersion(String targetVersion) {
        if (StringUtils.isBlank(targetVersion)) {
            return false;
        }
        List<ServiceInstance> instances = discoveryClient.getInstances(ApplicationEnvironmentContext.serviceName);
        if (CollectionUtils.isEmpty(instances)) {
            return false;
        }
        return instances.stream().anyMatch(instance -> {
            Map<String, String> metadata = instance.getMetadata();
            String instanceVersion = metadata != null ? metadata.get(VersionContext.NACOS_VERSION_KEY) : null;
            return Objects.equals(targetVersion,
                    instanceVersion != null ? instanceVersion : VersionContext.APPLICATION_DEFAULT_VERSION);
        });
    }

    /**
     * 发送消息（仅数据）
     *
     * @param bindingName 绑定名称
     * @param data 消息数据
     * @param <D> 数据类型
     * @return 是否发送成功
     */
    public <D> Boolean sendMessage(String bindingName, D data) {
        return sendMessage(bindingName, MessageBuilder.withPayload(data).build());
    }

    /**
     * 发送消息（带 Tag 标签）
     *
     * @param bindingName 绑定名称
     * @param data 消息数据
     * @param tags RocketMQ 消息标签
     * @param <D> 数据类型
     * @return 是否发送成功
     */
    public <D> Boolean sendMessage(String bindingName, D data, String tags) {

        MessageBuilder<D> messageBuilder = MessageBuilder.withPayload(data);

        // 设置 RocketMQ 消息标签
        messageBuilder.setHeader(MessageConst.PROPERTY_TAGS, tags);

        return sendMessage(bindingName, messageBuilder.build());

    }

    /**
     * 发送延迟消息
     *
     * @param bindingName 绑定名称
     * @param data 消息数据
     * @param level 延迟消息级别，不能为空
     * @param <D> 数据类型
     * @return 是否发送成功
     * @throws BusinessResultException 延迟消息级别为空时抛出
     */
    public <D> Boolean sendMessage(String bindingName, D data, DelayMessageLevelEnum level) {

        // 延迟消息级别必填：为空时直接给出明确的参数异常，避免取值时抛 NPE
        ObjectUtils.isNullThrowError(level, SystemErrorCode.PARAM_ERROR, RESOURCE_NAME_DELAY_LEVEL);

        MessageBuilder<D> messageBuilder = MessageBuilder.withPayload(data);

        // RocketMQ 延迟级别从 1 开始计数，枚举值从 0 开始，发送时需加偏移量转换
        messageBuilder.setHeader(MessageConst.PROPERTY_DELAY_TIME_LEVEL, level.getValue() + DELAY_LEVEL_OFFSET);

        return sendMessage(bindingName, messageBuilder.build());

    }

    /**
     * 发送延迟消息（带 Tag 标签）
     *
     * @param bindingName 绑定名称
     * @param data 消息数据
     * @param tags RocketMQ 消息标签
     * @param level 延迟消息级别，不能为空
     * @param <D> 数据类型
     * @return 是否发送成功
     * @throws BusinessResultException 延迟消息级别为空时抛出
     */
    public <D> Boolean sendMessage(String bindingName, D data, String tags, DelayMessageLevelEnum level) {

        // 延迟消息级别必填：为空时直接给出明确的参数异常，避免取值时抛 NPE
        ObjectUtils.isNullThrowError(level, SystemErrorCode.PARAM_ERROR, RESOURCE_NAME_DELAY_LEVEL);

        MessageBuilder<D> messageBuilder = MessageBuilder.withPayload(data);

        // 设置 RocketMQ 消息标签
        messageBuilder.setHeader(MessageConst.PROPERTY_TAGS, tags);

        // RocketMQ 延迟级别从 1 开始计数，枚举值从 0 开始，发送时需加偏移量转换
        messageBuilder.setHeader(MessageConst.PROPERTY_DELAY_TIME_LEVEL, level.getValue() + DELAY_LEVEL_OFFSET);

        return sendMessage(bindingName, messageBuilder.build());

    }

}
