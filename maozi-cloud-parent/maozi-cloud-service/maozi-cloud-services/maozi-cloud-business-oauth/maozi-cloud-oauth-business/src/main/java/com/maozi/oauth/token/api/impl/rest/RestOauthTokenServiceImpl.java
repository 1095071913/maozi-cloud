package com.maozi.oauth.token.api.impl.rest;

import com.maozi.common.ResultUtils;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.oauth.token.api.impl.OauthTokenServiceImpl;
import com.maozi.oauth.token.api.rest.RestOauthTokenService;
import com.maozi.service.api.annotation.RestService;
import com.maozi.service.api.impl.rest.BaseServiceResultImpl;

import java.util.Map;

/**
 * OAuth 令牌服务 REST 实现层
 * <p>
 * 持有 {@link OauthTokenServiceImpl} 并委托其完成内省，
 * 以 REST 接口对外提供令牌内省能力，供资源服务器通过 HTTP 调用。
 * </p>
 *
 * @author maozi
 * @date 2026/7/8 17:15
 */
@RestService
public class RestOauthTokenServiceImpl extends BaseServiceResultImpl<OauthTokenServiceImpl>
        implements RestOauthTokenService {

    /**
     * REST 令牌内省，返回统一结果封装
     *
     * @param token 访问令牌
     * @return 内省声明集合的统一响应结果
     */
    @Override
    public AbstractBaseResult<Map<String, Object>> introspectResult(String token) {
        return ResultUtils.success(service.introspect(token));
    }

}
