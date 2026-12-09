/*
 * Copyright 1999-2018 Alibaba Group Holding Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.csp.sentinel.dashboard.auth;

import org.apache.commons.lang.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.util.AntPathMatcher;

import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 登录认证 Servlet 过滤器默认实现。
 * 首页（{@code /}）、登录登出（{@code /auth/login}、{@code /auth/logout}）、机器注册
 * （{@code /registry/machine}）、版本查询（{@code /version}）及静态资源等免认证 URL 与后缀
 * 均可在 {@code application.properties} 中配置放行。
 *
 * @author cdfive
 * @date 2026/11/22
 * @since 1.6.0
 */
public class DefaultLoginAuthenticationFilter implements LoginAuthenticationFilter {

    /** 用于匹配 Servlet 路径与排除 URL 模式的 Ant 风格路径匹配器。 */
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    /** URL 后缀的点号前缀，配置值中无需再带点号。 */
    private static final String URL_SUFFIX_DOT = ".";

    /** 无需认证的 URL 模式列表，如 /auth/login、/registry/machine。 */
    @Value("#{'${auth.filter.exclude-urls}'.split(',')}")
    private List<String> authFilterExcludeUrls;

    /** 无需认证的 URL 后缀列表，如 htm、html、js。 */
    @Value("#{'${auth.filter.exclude-url-suffixes}'.split(',')}")
    private List<String> authFilterExcludeUrlSuffixes;

    /** 补全点号后的无需认证 URL 后缀列表，由 {@link #init} 预处理得到。 */
    private List<String> normalizedAuthFilterExcludeUrlSuffixes;

    /** 用于校验登录请求的认证服务。 */
    private final AuthService<HttpServletRequest> authService;

    /**
     * 使用指定的认证服务构建过滤器。
     *
     * @param authService 用于校验登录请求的认证服务
     */
    public DefaultLoginAuthenticationFilter(AuthService<HttpServletRequest> authService) {
        this.authService = authService;
    }

    /**
     * 初始化过滤器，预处理免认证 URL 后缀（过滤空白项并补全前导点号），
     * 避免在每次请求过滤时重复拼接。
     *
     * @param filterConfig 过滤器配置
     * @throws ServletException 初始化失败时抛出
     */
    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
        normalizedAuthFilterExcludeUrlSuffixes = authFilterExcludeUrlSuffixes.stream()
                .filter(StringUtils::isNotBlank)
                .map(suffix -> suffix.startsWith(URL_SUFFIX_DOT) ? suffix : URL_SUFFIX_DOT + suffix)
                .collect(Collectors.toList());
    }

    /**
     * 匹配排除 URL 模式或后缀的请求直接放行；其余请求经 {@link AuthService} 认证，
     * 认证失败时响应 401 状态码。
     *
     * @param request  当前请求
     * @param response 当前响应
     * @param chain    过滤器链
     * @throws IOException      IO 异常
     * @throws ServletException Servlet 异常
     */
    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) request;

        String servletPath = httpRequest.getServletPath();

        // 命中无需认证的 URL 模式时直接放行
        boolean authFilterExcludeMatch = authFilterExcludeUrls.stream()
                .anyMatch(authFilterExcludeUrl -> PATH_MATCHER.match(authFilterExcludeUrl, servletPath));
        if (authFilterExcludeMatch) {
            chain.doFilter(request, response);
            return;
        }

        // 命中无需认证的 URL 后缀时直接放行（后缀已在 init 中补全点号）
        for (String authFilterExcludeUrlSuffix : normalizedAuthFilterExcludeUrlSuffixes) {
            if (servletPath.endsWith(authFilterExcludeUrlSuffix)) {
                chain.doFilter(request, response);
                return;
            }
        }

        AuthService.AuthUser authUser = authService.getAuthUser(httpRequest);

        HttpServletResponse httpResponse = (HttpServletResponse) response;
        if (authUser == null) {
            // 认证失败，响应 401 状态码
            httpResponse.setStatus(HttpStatus.UNAUTHORIZED.value());
        } else {
            chain.doFilter(request, response);
        }
    }

    /** {@inheritDoc} 空实现：无需释放资源。 */
    @Override
    public void destroy() {
        // 过滤器无额外持有资源，销毁时无需执行释放逻辑
    }
}
