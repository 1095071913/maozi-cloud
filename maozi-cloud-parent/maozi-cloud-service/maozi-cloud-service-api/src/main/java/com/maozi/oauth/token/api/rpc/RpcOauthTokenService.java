package com.maozi.oauth.token.api.rpc;

import com.maozi.common.result.AbstractBaseResult;
import com.maozi.oauth.token.param.ClientUserParam;

import java.util.List;
import java.util.Map;

/**
 * OAuth 令牌 RPC 服务接口
 * <p>
 * 提供令牌内省与授权注销（单个、批量）的 Dubbo RPC 远程调用能力。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public interface RpcOauthTokenService {

    /**
     * 通过 Dubbo RPC 内省访问令牌
     *
     * @param token 待内省的令牌字符串
     * @return 令牌内省结果（含 active、sub、authorities 等，无效时 active 为 false）
     */
    AbstractBaseResult<Map<String, Object>> introspectResult(String token);

    /**
     * 注销指定客户端下单个用户的所有 OAuth2 授权记录
     *
     * @param registeredClientId 已注册客户端 ID
     * @param principalName      用户主体名称（用户名）
     * @return 操作结果
     */
    AbstractBaseResult<Void> destroyByPrincipalResult(Long registeredClientId, String principalName);

    /**
     * 批量注销多个用户在其客户端下的所有 OAuth2 授权记录
     *
     * @param clientUsers 客户端用户参数列表（包含 clientId 和 username）
     * @return 操作结果
     */
    AbstractBaseResult<Void> destroyByPrincipalsResult(List<ClientUserParam> clientUsers);

}
