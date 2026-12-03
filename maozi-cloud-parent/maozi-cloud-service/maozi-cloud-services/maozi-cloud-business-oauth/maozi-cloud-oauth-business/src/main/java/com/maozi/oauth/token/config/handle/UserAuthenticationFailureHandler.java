package com.maozi.oauth.token.config.handle;

import com.maozi.common.ObjectUtil;
import com.maozi.common.ResultUtil;
import com.maozi.common.WebUtil;
import com.maozi.common.result.error.ErrorResult;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.AuthenticationException;

/**
 * 用户认证失败处理器
 * <p>
 * 当用户认证失败时（如用户名或密码错误），
 * 返回用户认证错误（USER_AUTH_ERROR）的统一错误响应。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
public class UserAuthenticationFailureHandler implements
        org.springframework.security.web.authentication.AuthenticationFailureHandler {

    /**
     * 处理用户认证失败
     * <p>
     * 用户认证失败后，向响应中写入用户认证错误的统一错误信息。
     * </p>
     *
     * @param request   HTTP请求对象
     * @param response  HTTP响应对象
     * @param authException 认证异常信息
     */
    @Override
    public void onAuthenticationFailure(HttpServletRequest request,
            HttpServletResponse response, AuthenticationException authException) {

        // 获取认证异常的直接原因
        // （Spring Security会将自定义异常包装在AuthenticationException中）
        Throwable causeException = authException.getCause();

        // 从异常链第二层提取 BusinessResultException，否则回退为默认认证错误码
        Throwable cause = ObjectUtil.isNotNull(causeException) ? causeException.getCause() : null;

        ErrorResult<?> errorResult;
        if (ObjectUtil.isNotNull(cause) && cause instanceof BusinessResultException businessResultException) {

            errorResult = businessResultException.getErrorResult().autoIdentifyHttpCode();
            if (errorResult.isSystemError()) {
                log.error("用户认证授权内部服务错误", businessResultException);
            }

        } else {
            errorResult = ResultUtil.error(SystemErrorCode.USER_AUTH_ERROR)
                    .autoIdentifyHttpCode(SystemErrorCode.USER_AUTH_ERROR_DEFAULT_CODE);
        }

        // 将错误结果写入HTTP响应体
        WebUtil.writeResponseBody(response, errorResult);

    }

}
