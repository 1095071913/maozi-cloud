package com.maozi.system.user.api.rpc;

import com.maozi.common.result.AbstractBaseResult;
import com.maozi.system.user.result.AiGetUserInfoResult;
import com.maozi.system.user.result.OauthUserInfoResult;

/**
 * 用户服务 RPC 接口
 * <p>
 * 供其他微服务内部调用，包括 OAuth 认证用户信息查询与 AI 工具用户信息查询。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface RpcUserService {

    /**
     * 根据用户名获取 OAuth 认证所需的用户信息
     * <p>
     * 仅查询启用状态用户，供授权服务器进行密码模式认证与权限填充；用户名为空、用户不存在或已禁用时抛出业务异常。
     * </p>
     *
     * @param username 用户名
     * @return OAuth 认证用户信息（含用户 ID、加密密码、权限标识列表）
     */
    AbstractBaseResult<OauthUserInfoResult> getOauthUserInfoByUsernameResult(String username);

    /**
     * 根据用户 ID 获取 AI 工具所需的用户信息
     * <p>
     * 用户不存在时抛出业务异常。
     * </p>
     *
     * @param userId 用户 ID
     * @return AI 工具用户信息（含用户 ID、所属客户端、名称与权限标识列表）
     */
    AbstractBaseResult<AiGetUserInfoResult> aiGetUserInfoResult(Long userId);

}
