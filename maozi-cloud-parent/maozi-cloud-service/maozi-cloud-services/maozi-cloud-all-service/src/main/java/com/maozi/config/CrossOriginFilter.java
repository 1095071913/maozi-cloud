package com.maozi.config;

import com.maozi.common.ObjectUtils;
import com.maozi.common.constant.SymbolConstants;
import jakarta.annotation.Nonnull;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 跨域请求处理过滤器
 * <p>
 * 聚合服务直接接收浏览器请求，本过滤器先于 Spring Security 过滤链执行以提供与网关
 * （{@code GatewayCrossConfig}）一致的 CORS 能力：OPTIONS 预检请求补齐跨域头后直接返回 200
 * 以避免被鉴权拒绝；允许携带凭证时回显请求 {@code Origin}（不可使用 {@code *}）。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
@Order(CrossOriginFilter.CORS_FILTER_ORDER)
public class CrossOriginFilter extends OncePerRequestFilter {

    /** 过滤器执行顺序：早于路径裁剪及 Spring Security 过滤链，确保预检请求先于鉴权返回 */
    static final int CORS_FILTER_ORDER = SecurityProperties.DEFAULT_FILTER_ORDER - 2;

    /** CORS 预检请求缓存时间（秒） */
    private static final String MAX_AGE = "3600";

    /** Access-Control-Allow-Credentials 响应头取值：允许携带凭证 */
    private static final String ALLOW_CREDENTIALS_VALUE = "true";

    /**
     * 为跨域请求补充 CORS 响应头（非跨域请求直接放行，OPTIONS 预检请求补齐预检头后直接返回 200）
     *
     * @param request     原始 HTTP 请求
     * @param response    HTTP 响应
     * @param filterChain 过滤器链
     * @throws ServletException Servlet 异常
     * @throws IOException      IO 异常
     */
    @Override
    protected void doFilterInternal(@Nonnull HttpServletRequest request, @Nonnull HttpServletResponse response,
            @Nonnull FilterChain filterChain) throws ServletException, IOException {

        // 非跨域请求直接放行
        if (!CorsUtils.isCorsRequest(request)) {
            filterChain.doFilter(request, response);
            return;
        }

        // 回显 Origin 并设置通用跨域响应头（允许携带凭证时不可使用 *）
        String origin = request.getHeader(HttpHeaders.ORIGIN);
        if (ObjectUtils.isNotNull(origin)) {
            response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, origin);
        }
        response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, ALLOW_CREDENTIALS_VALUE);
        response.setHeader(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, SymbolConstants.ASTERISK);

        // 预检请求补齐预检专用响应头后直接返回 200，避免被认证过滤链拒绝
        if (CorsUtils.isPreFlightRequest(request)) {
            String allowHeaders = request.getHeader(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS);
            if (ObjectUtils.isNotNull(allowHeaders)) {
                response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS, allowHeaders);
            }
            String allowMethods = request.getHeader(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD);
            if (ObjectUtils.isNotNull(allowMethods)) {
                response.setHeader(HttpHeaders.ACCESS_CONTROL_ALLOW_METHODS, allowMethods);
            }
            response.setHeader(HttpHeaders.ACCESS_CONTROL_MAX_AGE, MAX_AGE);

            response.setStatus(HttpServletResponse.SC_OK);
            return;
        }

        filterChain.doFilter(request, response);
    }

}
