package com.maozi.ai.chat.api.impl.rest;

import com.maozi.ai.chat.api.impl.ChatConversationServiceImpl;
import com.maozi.ai.chat.api.rest.RestChatConversationService;
import com.maozi.ai.chat.param.ChatConversationListParam;
import com.maozi.ai.chat.result.ChatConversationListResult;
import com.maozi.base.param.PageParam;
import com.maozi.base.param.BaseParam;
import com.maozi.base.result.PageResult;
import com.maozi.common.ResultUtils;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.service.api.annotation.RestService;
import com.maozi.service.api.impl.result.BaseDbServiceResultImpl;

/**
 * AI会话管理服务 REST 接口实现类
 * <p>
 * 委托注入的 ChatConversationServiceImpl 完成业务处理。
 * </p>
 *
 * @author maozi
 * @date 2026/11/14
 */
@RestService
public class RestChatConversationImpl extends BaseDbServiceResultImpl<ChatConversationServiceImpl>
        implements RestChatConversationService {

    /**
     * 查询当前用户的会话分页列表
     *
     * @param pageParam 分页查询参数
     * @return 当前用户会话分页列表的统一响应结果
     */
    @Override
    public AbstractBaseResult<PageResult<ChatConversationListResult>> listResult(
            PageParam<ChatConversationListParam> pageParam) {
        return ResultUtils.success(service.adminList(pageParam));
    }

    /**
     * 创建会话，以首条消息作为会话标题
     *
     * @param param 携带首条消息内容的请求参数
     * @return 新建会话 ID 的统一响应结果
     */
    @Override
    public AbstractBaseResult<Long> createResult(BaseParam<String> param) {
        return ResultUtils.success(service.adminSave(param));
    }

    /**
     * 更新会话标题
     *
     * @param conversationId 会话 ID
     * @param param 携带新标题的请求参数
     * @return 无数据的统一响应结果
     */
    @Override
    public AbstractBaseResult<Void> updateTitleResult(Long conversationId, BaseParam<String> param) {
        service.adminUpdateTitle(conversationId, param);
        return ResultUtils.success();
    }

    /**
     * 删除会话，同时清空该会话的对话记忆
     *
     * @param conversationId 会话 ID
     * @return 无数据的统一响应结果
     */
    @Override
    public AbstractBaseResult<Void> removeResult(Long conversationId) {
        service.adminRemove(conversationId);
        return ResultUtils.success();
    }

}
