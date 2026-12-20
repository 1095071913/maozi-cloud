package com.maozi.oauth.config;

import com.maozi.common.ResultUtils;
import com.maozi.common.WebUtils;
import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.access.AccessDeniedException;

/**
 * 访问拒绝处理器
 * <p>
 * 当已认证用户尝试访问其没有权限的资源时，返回权限不足的统一错误响应。
 * 使用 {@link SystemErrorCode#PERMISSION_ERROR} 作为错误码。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class PermissionDeniedHandler implements org.springframework.security.web.access.AccessDeniedHandler {

    /**
     * 处理访问拒绝异常，返回权限错误响应
     *
     * @param request HTTP 请求
     * @param response HTTP 响应
     * @param accessDeniedException 访问拒绝异常
     */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
            AccessDeniedException accessDeniedException) {
        ErrorCode errorCode = SystemErrorCode.PERMISSION_ERROR;
        // 写入权限不足统一错误响应，默认 HTTP 状态码 403
        WebUtils.writeResponseBody(response, ResultUtils.error(errorCode)
                .autoIdentifyHttpCode(SystemErrorCode.PERMISSION_ERROR_DEFAULT_CODE));
    }

}
