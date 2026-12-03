/*
 * Copyright 2012-2018 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package com.maozi.oauth.config;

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
public class AuthenticationEntryPoint implements org.springframework.security.web.AuthenticationEntryPoint {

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

        // 获取认证异常的直接原因
        // （Spring Security会将自定义异常包装在AuthenticationException中）
        Throwable causeException = authException.getCause();

        // 从异常链第二层提取 BusinessResultException，否则回退为默认认证错误码
        ErrorResult<?> errorResult;
        Throwable cause = ObjectUtil.isNotNull(causeException) ? causeException.getCause() : null;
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
