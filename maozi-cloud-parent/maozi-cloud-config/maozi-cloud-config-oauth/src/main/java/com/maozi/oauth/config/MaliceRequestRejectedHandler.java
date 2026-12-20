package com.maozi.oauth.config;

import com.maozi.common.ResultUtils;
import com.maozi.common.WebUtils;
import com.maozi.common.result.error.code.ErrorCode;
import com.maozi.common.result.error.code.SystemErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.stereotype.Component;

/**
 * 请求拒绝处理器
 * <p>
 * 当 Spring Security 防火墙检测到恶意或不符合规范的请求时，
 * 返回恶意请求的统一错误响应。使用 {@link SystemErrorCode#MALICE_REQUEST_ERROR} 作为错误码。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class MaliceRequestRejectedHandler implements org.springframework.security.web.firewall.RequestRejectedHandler {

    /**
     * 处理被拒绝的请求，返回恶意请求错误响应
     *
     * @param request HTTP 请求
     * @param response HTTP 响应
     * @param ex 请求拒绝异常
     */
    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, RequestRejectedException ex) {
        ErrorCode errorCode = SystemErrorCode.MALICE_REQUEST_ERROR;
        // 写入恶意请求统一错误响应，并按错误码设置 HTTP 状态码
        WebUtils.writeResponseBody(response, ResultUtils.error(errorCode).autoIdentifyHttpCode(errorCode.getCode()));
    }

}
