package com.maozi.config;

import com.maozi.common.ObjectUtils;
import com.maozi.common.context.CurrentUserInfoContext;
import jakarta.annotation.Nonnull;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import java.util.Enumeration;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 用户信息请求头清除过滤器
 * <p>
 * {@code X-CurrentUserInfo}（{@link CurrentUserInfoContext#KEY}）仅用于服务间透传用户身份。
 * 本过滤器先于 Spring Security 过滤链执行，清除上游写入的 {@link CurrentUserInfoContext#CONTEXT}
 * 并移除外部请求中的该请求头，防止外部伪造身份，确保用户身份仅来源于令牌内省结果。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
@Order(StripUserInfoHeaderFilter.STRIP_USER_INFO_FILTER_ORDER)
public class StripUserInfoHeaderFilter extends OncePerRequestFilter {

    /** 过滤器执行顺序：早于 Spring Security 过滤链，确保在认证前清除不可信用户信息请求头 */
    static final int STRIP_USER_INFO_FILTER_ORDER = SecurityProperties.DEFAULT_FILTER_ORDER - 1;

    /**
     * 清除当前线程上下文中的不可信用户信息，并移除请求中的 {@code X-CurrentUserInfo} 头后继续执行过滤链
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

        // 清除上游 ApplicationContextFilter 从外部请求头写入的用户上下文
        CurrentUserInfoContext.CONTEXT.remove();

        filterChain.doFilter(new UserInfoHeaderStrippedRequestWrapper(request), response);
    }

    /**
     * 移除 {@code X-CurrentUserInfo} 请求头的包装器
     * <p>
     * HTTP 请求头大小写不敏感，因此重写 {@code getHeader}、{@code getHeaders}、
     * {@code getHeaderNames} 时均使用 {@code equalsIgnoreCase} 过滤目标头。
     * </p>
     *
     * @author maozi
     * @date 2026/11/08
     */
    private static class UserInfoHeaderStrippedRequestWrapper extends HttpServletRequestWrapper {

        /** 需要移除的请求头名称 */
        private static final String HEADER_TO_STRIP = CurrentUserInfoContext.KEY;

        /** 请求头名称集合初始容量（HTTP 请求头通常为 10~20 个） */
        private static final int HEADER_NAMES_INITIAL_CAPACITY = 32;

        /**
         * 基于原始请求构造包装器
         *
         * @param request 原始请求
         */
        UserInfoHeaderStrippedRequestWrapper(HttpServletRequest request) {
            super(request);
        }

        /**
         * 获取指定名称的请求头值
         *
         * @param name 请求头名称
         * @return 目标头返回 null，其余返回原始请求的头值
         */
        @Override
        public String getHeader(String name) {
            if (HEADER_TO_STRIP.equalsIgnoreCase(name)) {
                return null;
            }
            return super.getHeader(name);
        }

        /**
         * 获取指定名称的请求头值枚举
         *
         * @param name 请求头名称
         * @return 目标头返回空枚举，其余返回原始请求的头值枚举
         */
        @Override
        public Enumeration<String> getHeaders(String name) {
            if (HEADER_TO_STRIP.equalsIgnoreCase(name)) {
                return Collections.emptyEnumeration();
            }
            return super.getHeaders(name);
        }

        /**
         * 获取剔除目标头后的请求头名称枚举
         *
         * @return 不包含目标头的请求头名称枚举
         */
        @Override
        public Enumeration<String> getHeaderNames() {
            // 容器不允许访问请求头时 getHeaderNames 返回 null，直接返回空枚举避免多余集合分配
            Enumeration<String> original = super.getHeaderNames();
            if (ObjectUtils.isNull(original)) {
                return Collections.emptyEnumeration();
            }

            Set<String> names = new LinkedHashSet<>(HEADER_NAMES_INITIAL_CAPACITY);
            while (original.hasMoreElements()) {
                String name = original.nextElement();
                if (!HEADER_TO_STRIP.equalsIgnoreCase(name)) {
                    names.add(name);
                }
            }
            return Collections.enumeration(names);
        }

    }

}
