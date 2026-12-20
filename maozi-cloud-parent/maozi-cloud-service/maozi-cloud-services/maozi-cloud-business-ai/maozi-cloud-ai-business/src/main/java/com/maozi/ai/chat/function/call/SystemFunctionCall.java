package com.maozi.ai.chat.function.call;

import com.maozi.common.ObjectUtils;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.dto.CurrentUserInfoDTO;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.service.api.annotation.RemoteResource;
import com.maozi.system.user.api.rpc.RpcUserService;
import com.maozi.system.user.result.AiGetUserInfoResult;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.stereotype.Component;

/**
 * 系统用户信息 AI 工具调用
 * <p>
 * 供 AI 对话通过 Spring AI 工具调用（Function Call）方式查询
 * 当前登录用户的用户、客户端、权限等信息。
 * </p>
 *
 * @author maozi
 * @date 2026/11/14
 */
@Component
public class SystemFunctionCall {

    /** 系统用户 RPC 服务，用于查询用户相关信息 */
    @RemoteResource
    private RpcUserService rpcUserService;

    /**
     * 查询当前登录用户的用户、客户端、权限等信息
     *
     * @return 返回当前用户的用户 ID、所属客户端、用户名称以及权限列表等信息
     * @throws BusinessResultException 链路上下文中不存在登录用户时抛出
     */
    @Tool(description = "查询用户、客户端、权限等信息")
    public AbstractBaseResult<AiGetUserInfoResult> getUserInfo() {

        Long userId = CurrentUserInfoContext.CONTEXT.get(CurrentUserInfoDTO::getUserId);

        // 未登录（上下文中无用户信息）时禁止查询，避免以 null 用户 ID 发起 RPC
        ObjectUtils.isNullThrowError(userId, SystemErrorCode.PERMISSION_ERROR);

        return rpcUserService.aiGetUserInfoResult(userId);

    }

}
