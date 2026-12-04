package com.maozi.oauth.config;

import com.maozi.common.ResultUtil;
import com.maozi.common.WebUtil;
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
public class AccessDeniedHandler implements org.springframework.security.web.access.AccessDeniedHandler {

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
        // 获取权限不足的错误码
        ErrorCode errorCode = SystemErrorCode.PERMISSION_ERROR;
        // 构建错误响应并自动根据错误码设置HTTP状态码，写入响应体
        WebUtil.writeResponseBody(response, ResultUtil.error(errorCode)
                .autoIdentifyHttpCode(SystemErrorCode.PERMISSION_ERROR_DEFAULT_CODE));
    }

}
