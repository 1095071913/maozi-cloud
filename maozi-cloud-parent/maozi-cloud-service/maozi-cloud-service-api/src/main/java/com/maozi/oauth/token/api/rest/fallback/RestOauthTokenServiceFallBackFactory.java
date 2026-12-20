package com.maozi.oauth.token.api.rest.fallback;

import com.maozi.common.JacksonUtils;
import com.maozi.common.ResultUtils;
import com.maozi.common.result.error.ErrorResult;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.oauth.token.api.rest.RestOauthTokenService;
import org.springframework.cloud.openfeign.FallbackFactory;
import org.springframework.stereotype.Component;

import java.util.Objects;

/**
 * OAuth 令牌服务降级工厂
 * <p>
 * OAuth 服务不可用时配合 Feign 兼容入口返回降级错误响应；主链路已切换至 {@link com.maozi.oauth.token.api.rpc.RpcOauthTokenService}。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class RestOauthTokenServiceFallBackFactory implements FallbackFactory<RestOauthTokenService> {

    /**
     * 创建降级实例
     *
     * @param e 异常信息
     * @return 降级的 OAuth 令牌服务实例
     */
    @Override
    @SuppressWarnings({"rawtypes", "unchecked"})
    public RestOauthTokenService create(Throwable e) {

        // 尝试将异常消息按服务端返回的 ErrorResult JSON 解析
        // 解析结果为空且原异常为业务异常时，回退使用业务异常携带的结果
        ErrorResult result = JacksonUtils.jsonToObject(e.getLocalizedMessage(), ErrorResult.class);
        if (Objects.isNull(result) && e instanceof BusinessResultException businessResultException) {
            result = businessResultException.getErrorResult();
        }

        // 仍无法取得错误结果（如连接超时等非业务异常）时返回统一系统错误
        if (Objects.isNull(result)) {
            result = ResultUtils.error(SystemErrorCode.SYSTEM_ERROR);
        }

        // Lambda 引用需为最终变量，降级时直接返回解析出的错误结果
        final ErrorResult finalResult = result;
        return token -> finalResult;
    }

}
