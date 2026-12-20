package com.maozi.ai.chat.api.impl.rest;

import com.maozi.ai.chat.api.impl.ChatServiceImpl;
import com.maozi.ai.chat.api.rest.RestChatMessageService;
import com.maozi.ai.chat.param.ChatGenerateImageParam;
import com.maozi.ai.chat.param.ChatParam;
import com.maozi.ai.chat.result.ChatGenerateImageResult;
import com.maozi.ai.chat.result.ChatItemResult;
import com.maozi.ai.chat.result.ChatListResult;
import com.maozi.ai.chat.result.ChatResult;
import com.maozi.common.ResultUtils;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.api.annotation.RestService;
import com.maozi.service.api.impl.rest.BaseServiceResultImpl;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * AI对话服务 REST 实现
 * <p>
 * 基于 Spring AI 与阿里云 DashScope 实现流式对话与文生图，
 * 对话进行中状态通过 Redis 标记维护，以支持停止对话与页面状态展示。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@RestService
public class RestChatMessageServiceImpl extends BaseServiceResultImpl<ChatServiceImpl>
        implements RestChatMessageService {

    /**
     * AI文生图
     *
     * @param param 文生图请求参数
     * @return 提示消息与生成图片地址列表的统一响应结果
     */
    @Override
    public AbstractBaseResult<ChatGenerateImageResult> generateImageResult(ChatGenerateImageParam param) {
        return ResultUtils.success(service.adminGenerateImage(param));
    }

    /**
     * AI流式对话（SSE 分片流，末尾追加 FINISH 完成消息）
     *
     * @param conversationId 会话 ID
     * @param param 对话请求参数
     * @return AI 回复的 SSE 分片流
     */
    @Override
    public Flux<AbstractBaseResult<ChatResult>> chatResult(Long conversationId, ChatParam param) {
        return service.chatResult(conversationId, param);
    }

    /**
     * 查询会话的对话消息列表
     *
     * @param conversationId 会话 ID
     * @return 会话进行中状态与对话消息列表的统一响应结果
     */
    @Override
    public AbstractBaseResult<ChatListResult> listResult(Long conversationId) {
        return ResultUtils.success(service.adminList(conversationId));
    }

    /**
     * 停止会话进行中的对话或文生图
     *
     * @param conversationId 会话 ID
     * @return 无数据的统一响应结果
     */
    @Override
    public AbstractBaseResult<Void> stopResult(Long conversationId) {
        service.adminStop(conversationId);
        return ResultUtils.success();
    }

    /**
     * 查询会话中指定时间之后的增量消息列表
     *
     * @param conversationId 会话 ID
     * @param createTime 写入时刻毫秒时间戳（不含等于）
     * @return 增量消息列表的统一响应结果
     */
    @Override
    public AbstractBaseResult<List<ChatItemResult>> getAfterMessagesResult(Long conversationId, Long createTime) {
        return ResultUtils.success(service.adminGetAfterMessages(conversationId, createTime));
    }

    /**
     * 删除会话中的指定消息
     *
     * @param conversationId 会话 ID
     * @param messageId 消息 ID
     * @return 无数据的统一响应结果
     */
    @Override
    public AbstractBaseResult<Void> removeMessageResult(Long conversationId, Long messageId) {
        service.adminRemoveMessage(conversationId, messageId);
        return ResultUtils.success();
    }

}
