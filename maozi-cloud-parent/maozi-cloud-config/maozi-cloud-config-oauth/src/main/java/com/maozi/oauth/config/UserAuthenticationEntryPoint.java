package com.maozi.oauth.config;

import com.maozi.common.ObjectUtils;
import com.maozi.common.ResultUtils;
import com.maozi.common.WebUtils;
import com.maozi.common.result.error.ErrorResult;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.AuthenticationException;

/**
 * 认证入口点处理器
 * <p>
 * 当未认证用户尝试访问受保护资源时，返回认证错误的统一响应。
 * 优先从异常链中提取 {@link BusinessResultException} 携带的错误信息，
 * 否则返回默认的用户认证错误。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
public class UserAuthenticationEntryPoint implements org.springframework.security.web.AuthenticationEntryPoint {

    /**
     * 处理认证异常，返回认证错误响应
     *
     * @param request HTTP 请求
     * @param response HTTP 响应
     * @param authException 认证异常
     */
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) {

        // 尝试从异常链第二层提取内省器包装的 BusinessResultException，否则回退默认认证错误
        Throwable causeException = authException.getCause();
        ErrorResult<?> errorResult;
        Throwable cause = ObjectUtils.isNotNull(causeException) ? causeException.getCause() : null;
        if (cause instanceof BusinessResultException businessResultException) {

            errorResult = businessResultException.getErrorResult().autoIdentifyHttpCode();
            if (errorResult.isSystemError()) {
                log.error("用户认证授权内部服务错误", businessResultException);
            }

        } else {
            errorResult = ResultUtils.error(SystemErrorCode.USER_AUTH_ERROR)
                    .autoIdentifyHttpCode(SystemErrorCode.USER_AUTH_ERROR_DEFAULT_CODE);
        }

        WebUtils.writeResponseBody(response, errorResult);

    }

}
