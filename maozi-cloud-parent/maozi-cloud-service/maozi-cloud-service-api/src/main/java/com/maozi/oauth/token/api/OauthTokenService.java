package com.maozi.oauth.token.api;

import java.util.Map;

/**
 * OAuth 令牌服务接口
 * <p>
 * 定义访问令牌内省能力，授权服务器使用本地实现，资源服务器经 Dubbo RPC（默认）或 Feign 远程调用。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/6/24
 */
public interface OauthTokenService {

    /**
     * 内省访问令牌，校验有效性并返回声明信息
     *
     * @param token 待内省的令牌字符串
     * @return 令牌内省结果（含 active、sub、authorities 等，无效时 active 为 false）
     */
    Map<String, Object> introspect(String token);

}
