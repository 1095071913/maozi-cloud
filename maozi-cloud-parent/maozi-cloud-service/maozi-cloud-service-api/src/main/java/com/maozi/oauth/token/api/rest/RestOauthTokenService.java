package com.maozi.oauth.token.api.rest;

import com.maozi.common.constant.ApplicationNameConstants;
import com.maozi.common.constant.RemoteConstants;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.oauth.token.api.rest.fallback.RestOauthTokenServiceFallBackFactory;
import com.maozi.service.annotation.http.Get;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PathVariable;

import java.util.Map;

/**
 * OAuth 令牌 REST 服务接口
 * <p>
 * Feign 兼容入口，用于远程内省访问令牌；主链路已切换至 {@link com.maozi.oauth.token.api.rpc.RpcOauthTokenService}。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Tag(name = "【三方】授权令牌")
@FeignClient(value = ApplicationNameConstants.MAOZI_CLOUD_OAUTH_SERVICE,
        fallbackFactory = RestOauthTokenServiceFallBackFactory.class)
public interface RestOauthTokenService {

    /** REST 接口基础路径 */
    String PATH = RemoteConstants.REMOTE_PREFIX_PATH + "/oauth/token";

    /**
     * 内省令牌
     *
     * @param token 待内省的令牌字符串
     * @return 令牌内省结果，包含 active、sub、authorities 等字段，令牌无效时 active 为 false
     */
    @Get(value = PATH + "/{token}/introspect", description = "内省令牌")
    AbstractBaseResult<Map<String, Object>> introspectResult(@PathVariable("token") String token);

}
