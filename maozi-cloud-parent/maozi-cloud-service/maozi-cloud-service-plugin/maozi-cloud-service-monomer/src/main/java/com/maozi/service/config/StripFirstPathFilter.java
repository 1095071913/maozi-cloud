package com.maozi.service.config;

import com.maozi.common.constant.SymbolConstants;
import jakarta.annotation.Nonnull;
import jakarta.annotation.PostConstruct;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 请求首段路径裁剪过滤器
 * <p>
 * 用于单体聚合服务将网关路由前缀（如 {@code /oauth/user/info}）裁剪为 {@code /user/info}
 * 以匹配子模块控制器。执行顺序早于 Spring Security 过滤链，支持通过
 * {@code application.path-strip.enabled} 和 {@code excluded-prefixes} 控制开关与排除前缀。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
@Order(StripFirstPathFilter.STRIP_PATH_FILTER_ORDER)
public class StripFirstPathFilter extends OncePerRequestFilter {

    /** 过滤器执行顺序：早于 Spring Security 过滤链，确保路径裁剪在鉴权前完成 */
    static final int STRIP_PATH_FILTER_ORDER = SecurityProperties.DEFAULT_FILTER_ORDER - 1;

    /** 默认不裁剪的路径前缀（框架端点），可通过配置覆盖 */
    private static final String DEFAULT_EXCLUDED_PREFIXES =
            "/actuator,/webjars,/v3,/application,/error,/favicon.ico,/oauth2,/.well-known";

    /** 是否启用路径裁剪，默认开启 */
    @Value("${application.path-strip.enabled:true}")
    private boolean enabled;

    /** 自定义排除的前缀列表，逗号分隔 */
    @Value("${application.path-strip.excluded-prefixes:" + DEFAULT_EXCLUDED_PREFIXES + "}")
    private List<String> excludedPrefixes;

    /** 规范化后的不可变排除前缀列表（均以斜杠开头且已去空白），避免每次请求重复拼接字符串 */
    private List<String> normalizedExcludedPrefixes = Collections.emptyList();

    /**
     * 启动时一次性规范化排除前缀列表，过滤空项并补齐前导斜杠
     */
    @PostConstruct
    private void initExcludedPrefixes() {
        if (excludedPrefixes == null || excludedPrefixes.isEmpty()) {
            normalizedExcludedPrefixes = Collections.emptyList();
            return;
        }
        List<String> normalized = new ArrayList<>(excludedPrefixes.size());
        for (String prefix : excludedPrefixes) {
            if (StringUtils.isBlank(prefix)) {
                continue;
            }
            String trimmed = prefix.trim();
            normalized.add(trimmed.startsWith(SymbolConstants.SLASH) ? trimmed : SymbolConstants.SLASH + trimmed);
        }
        normalizedExcludedPrefixes = List.copyOf(normalized);
    }

    /**
     * 包装请求并继续过滤器链
     * <p>
     * 计算应用内相对路径（去掉 contextPath），若命中排除列表则原样放行，
     * 否则用 {@link StrippedRequestWrapper} 包装请求，让后续 Spring MVC 解析到裁剪后的路径。
     * </p>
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

        // 未启用裁剪功能，直接放行
        if (!enabled) {
            filterChain.doFilter(request, response);
            return;
        }

        // 计算 contextPath 之后的相对路径，作为裁剪判断与计算的基础
        String contextPath = request.getContextPath();
        String requestUri = request.getRequestURI();
        String pathWithinApp = requestUri.startsWith(contextPath)
                ? requestUri.substring(contextPath.length())
                : requestUri;

        // 命中排除列表（框架端点等）则保持原路径
        if (!shouldStrip(pathWithinApp)) {
            filterChain.doFilter(request, response);
            return;
        }

        // 用包装器替换请求，使后续 DispatcherServlet 解析到裁剪后的路径
        filterChain.doFilter(new StrippedRequestWrapper(request, contextPath, requestUri, pathWithinApp), response);

    }

    /**
     * 判断应用内相对路径是否需要裁剪第一段
     * <p>
     * 路径为空或仅 {@code /} 时不裁剪；
     * 命中任一排除前缀（精确匹配或前缀 + "/"）也不裁剪。
     * </p>
     *
     * @param pathWithinApp 应用内相对路径
     * @return true 表示需要裁剪第一段；false 表示保持原样
     */
    private boolean shouldStrip(String pathWithinApp) {

        // 路径为空或仅 "/"，无法裁剪
        if (pathWithinApp == null || pathWithinApp.length() <= 1) {
            return false;
        }

        // 遍历已规范化的排除前缀，命中 /prefix 本身或 /prefix/... 子路径则不裁剪
        for (String normalized : normalizedExcludedPrefixes) {
            if (isExcludedPrefix(pathWithinApp, normalized)) {
                return false;
            }
        }

        return true;

    }

    /**
     * 判断路径是否命中排除前缀
     * <p>
     * 命中规则：路径与前缀完全相等（前缀本身），
     * 或路径以前缀开头且前缀后紧跟路径分隔符（前缀的子路径）。
     * </p>
     *
     * @param pathWithinApp 应用内相对路径
     * @param normalized    已规范化的排除前缀
     * @return true 表示命中排除前缀
     */
    private boolean isExcludedPrefix(String pathWithinApp, String normalized) {
        if (pathWithinApp.equals(normalized)) {
            return true;
        }
        return pathWithinApp.startsWith(normalized)
                && pathWithinApp.charAt(normalized.length()) == SymbolConstants.SLASH_CHAR;
    }

    /**
     * 裁剪请求首段路径的请求包装器
     * <p>
     * 重写 URI 相关方法，让 Spring MVC 路径解析机制拿到去掉首段后的新路径。
     * Spring 6 中 {@code DispatcherServlet} 会调用 {@code ServletRequestPathUtils.parseAndCache}
     * 对 {@code getRequestURI()} 进行解析，因此重写该方法即可让控制器匹配使用新路径。
     * </p>
     *
     * @author maozi
     * @date 2026/11/08
     */
    private static final class StrippedRequestWrapper extends HttpServletRequestWrapper {

        /** 原始请求 URI，用于重写 getRequestURL 时定位替换位置 */
        private final String originalRequestUri;

        /** 裁剪后的新请求 URI（含 contextPath） */
        private final String newRequestUri;

        /** 裁剪后的新 servlet 路径（contextPath 之后的部分） */
        private final String newServletPath;

        /** 原始请求 URL，作为重建 getRequestURL 的基础 */
        private final StringBuffer originalRequestUrl;

        /**
         * 构造包装器并预计算裁剪后的请求 URI 与 servlet 路径
         *
         * @param request            原始请求
         * @param contextPath        应用上下文路径
         * @param originalRequestUri 原始请求 URI（外层已获取，避免重复调用）
         * @param pathWithinApp      应用内相对路径（contextPath 之后的部分）
         */
        StrippedRequestWrapper(HttpServletRequest request, String contextPath, String originalRequestUri,
                String pathWithinApp) {
            super(request);
            this.originalRequestUri = originalRequestUri;
            this.originalRequestUrl = request.getRequestURL();
            String stripped = stripFirstSegment(pathWithinApp);
            this.newRequestUri = contextPath + stripped;
            this.newServletPath = stripped;
        }

        /**
         * 裁剪路径首段
         * <p>
         * 例如 {@code /oauth/user/info} → {@code /user/info}；
         * {@code /oauth} → {@code /}；{@code /} → {@code /}。
         * </p>
         *
         * @param path 原始路径
         * @return 裁剪首段后的路径；若仅有一段或为空则返回 {@code /}
         */
        private static String stripFirstSegment(String path) {
            if (path == null || path.length() <= 1) {
                return SymbolConstants.SLASH;
            }
            int secondSlash = path.indexOf(SymbolConstants.SLASH_CHAR, 1);
            return secondSlash < 0 ? SymbolConstants.SLASH : path.substring(secondSlash);
        }

        /**
         * 重写为裁剪后的请求 URI
         *
         * @return 裁剪后的新请求 URI（含 contextPath）
         */
        @Override
        public String getRequestURI() {
            return newRequestUri;
        }

        /**
         * 重写为裁剪后的 servlet 路径
         *
         * @return 裁剪后的新 servlet 路径（contextPath 之后的部分）
         */
        @Override
        public String getServletPath() {
            return newServletPath;
        }

        /**
         * 基于原始 URL 重建裁剪后的完整请求 URL
         *
         * @return 裁剪后的完整请求 URL（scheme、host、port 保持不变；
         * 原始 URI 未命中时返回原始 URL）
         */
        @Override
        public StringBuffer getRequestURL() {
            StringBuffer url = new StringBuffer(originalRequestUrl);
            int idx = url.indexOf(originalRequestUri);
            if (idx >= 0) {
                url.replace(idx, idx + originalRequestUri.length(), newRequestUri);
            }
            return url;
        }

    }

}
