package com.maozi.ai.chat.api;

import com.maozi.common.result.error.exception.BusinessResultException;

/**
 * AI交互会话业务接口
 * <p>
 * 定义AI交互会话领域对内暴露的业务方法契约，
 * 供本模块内部其他业务（如AI对话流程）调用。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface ChatConversationService {

    /**
     * 校验会话是否存在且归属于当前登录用户
     * <p>
     * 会话属于用户个人数据，所有按会话 ID 操作的入口都需先经本方法校验归属，
     * 防止越权访问他人会话。
     * </p>
     *
     * @param conversationId 会话 ID
     * @throws BusinessResultException 会话不存在或不属于当前登录用户时抛出
     */
    void checkExist(Long conversationId);

}
