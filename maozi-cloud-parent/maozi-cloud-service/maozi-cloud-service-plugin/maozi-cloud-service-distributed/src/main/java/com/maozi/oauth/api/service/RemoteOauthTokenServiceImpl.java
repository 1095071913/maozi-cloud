package com.maozi.oauth.api.service;

import com.maozi.common.ObjectUtil;
import com.maozi.oauth.token.api.OauthTokenService;
import com.maozi.oauth.token.api.rest.RestOauthTokenService;
import com.maozi.oauth.token.api.rpc.RpcOauthTokenService;
import com.maozi.oauth.token.constant.Oauth2TokenUserClaimConstants;
import com.maozi.service.api.annotation.RemoteResource;
import com.maozi.service.config.RemoteOauthTokenServiceConfiguration;
import jakarta.annotation.Resource;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.OAuth2TokenIntrospectionClaimNames;

import java.time.Instant;
import java.util.Map;

/**
 * 资源服务器进程中的令牌内省服务实现
 * <p>
 * 根据配置模式远程调用授权服务器完成令牌内省：模式为空或 rpc 时走 Dubbo RPC
 * {@link RpcOauthTokenService}，其余走 REST（Feign）{@link RestOauthTokenService}，
 * 供 {@code OpaqueTokenIntrospector} 使用；由 {@link RemoteOauthTokenServiceConfiguration}
 * 在无本地 {@link OauthTokenService} 实现时注册。
 * </p>
 *
 * @author maozi
 * @date 2026/6/26 08:12
 */
public class RemoteOauthTokenServiceImpl implements OauthTokenService {

    /** 内省调用模式：RPC（Dubbo） */
    private static final String MODE_RPC = "rpc";

    /** 资源名称：令牌内省结果，用于异常提示信息 */
    private static final String RESOURCE_NAME_INTROSPECT = "令牌内省结果";

    /** 内省调用模式：rpc 走 Dubbo，其余走 REST；未配置时视为 rpc */
    @Value("${spring.security.oauth2.resourceserver.opaquetoken.mode:}")
    private String mode;

    /** Dubbo 远程令牌服务引用 */
    @RemoteResource
    private RpcOauthTokenService rpcOauthTokenService;

    /** REST 远程令牌服务引用（Feign） */
    @Resource
    private RestOauthTokenService restOauthTokenService;

    /**
     * 远程内省令牌
     * <p>
     * 模式为空或 {@code rpc} 时走 Dubbo RPC，否则走 REST（Feign）调用；
     * 内省失败（结果为错误）时直接抛出业务异常。
     * </p>
     *
     * @param token 访问令牌
     * @return 令牌内省声明信息
     */
    @Override
    public Map<String, Object> introspect(String token) {

        if (StringUtils.isNotEmpty(mode) && !MODE_RPC.equalsIgnoreCase(mode)) {

            // REST 返回的时间与用户 ID 为字符串，还原为内省器所需的 Instant/Long 类型；
            // 远程调用结果必须非空，为空直接抛出异常，避免后续取值抛 NPE
            Map<String, Object> introspectResultData = restOauthTokenService.introspectResult(token)
                    .getResultNotNullDataThrowError(RESOURCE_NAME_INTROSPECT);

            Object iatObj = introspectResultData.get(OAuth2TokenIntrospectionClaimNames.IAT);
            if (ObjectUtil.isNotNull(iatObj)) {
                introspectResultData.put(OAuth2TokenIntrospectionClaimNames.IAT, Instant.parse(iatObj.toString()));
            }

            Object expObj = introspectResultData.get(OAuth2TokenIntrospectionClaimNames.EXP);
            if (ObjectUtil.isNotNull(expObj)) {
                introspectResultData.put(OAuth2TokenIntrospectionClaimNames.EXP, Instant.parse(expObj.toString()));
            }

            Object nbfObj = introspectResultData.get(OAuth2TokenIntrospectionClaimNames.NBF);
            if (ObjectUtil.isNotNull(nbfObj)) {
                introspectResultData.put(OAuth2TokenIntrospectionClaimNames.NBF, Instant.parse(nbfObj.toString()));
            }

            Object userIdObj = introspectResultData.get(Oauth2TokenUserClaimConstants.USER_ID);
            if (ObjectUtil.isNotNull(userIdObj)) {
                introspectResultData.put(Oauth2TokenUserClaimConstants.USER_ID, Long.parseLong(userIdObj.toString()));
            }

            return introspectResultData;

        } else {
            return rpcOauthTokenService.introspectResult(token)
                    .getResultNotNullDataThrowError(RESOURCE_NAME_INTROSPECT);
        }

    }

}
