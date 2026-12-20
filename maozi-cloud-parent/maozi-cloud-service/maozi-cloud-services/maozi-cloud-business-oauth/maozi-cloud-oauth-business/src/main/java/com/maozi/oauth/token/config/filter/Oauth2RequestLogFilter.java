package com.maozi.oauth.token.config.filter;

import com.maozi.common.LogUtils;
import com.maozi.common.WebUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.enums.LogCommonTypeEnum;
import jakarta.annotation.Nonnull;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * OAuth2 端点请求日志过滤器
 * <p>
 * 拦截 /oauth2/* 端点请求（token、introspect、revoke、authorize 等），记录请求方法、URL、
 * 客户端 IP、Authorization Basic 头（解析出 clientId 与 clientSecret）以及
 * x-www-form-urlencoded 表单参数（GET 请求时为查询参数），用于认证问题排查。
 * </p>
 * <p>
 * 说明：Spring Authorization Server 的 /oauth2/* 端点由 Security 过滤器链内的端点过滤器
 * 直接处理并写出响应，不会进入 DispatcherServlet，Spring MVC 拦截器（HandlerInterceptor）
 * 对其不生效，故以 Servlet Filter 形式实现拦截。
 * </p>
 * <p>
 * 注意：日志中包含客户端凭证、用户密码等敏感明文信息，仅建议在开发排查环境使用。
 * </p>
 *
 * @author maozi
 * @date 2026/12/18
 */
@Slf4j
public class Oauth2RequestLogFilter extends OncePerRequestFilter {

    /** Authorization 头 Basic 认证方案前缀 */
    private static final String BASIC_PREFIX = "Basic ";

    /** 入口日志 Map 的初始容量 */
    private static final int LOG_MAP_INITIAL_CAPACITY = 8;

    /**
     * 放行请求，执行完成后记录请求信息
     * <p>
     * 通过 getParameterMap() 读取表单参数：容器仅解析一次请求体并缓存结果，
     * 后续 Security 过滤器链中的端点过滤器仍可正常读取，不会消费掉请求体。
     * </p>
     *
     * @param request HTTP 请求对象
     * @param response HTTP 响应对象
     * @param filterChain 过滤器链
     * @throws ServletException Servlet 异常
     * @throws IOException IO 异常
     */
    @Override
    protected void doFilterInternal(@Nonnull HttpServletRequest request, @Nonnull HttpServletResponse response,
            @Nonnull FilterChain filterChain) throws ServletException, IOException {

        // 放行请求，继续执行后续过滤器链
        filterChain.doFilter(request, response);

        // 请求执行完成后记录日志：响应 200 记录 info，其余非 500 状态记录 warn
        logRequest(request, response.getStatus());

    }

    /**
     * 记录 OAuth2 端点请求信息
     * <p>
     * 合并 Authorization Basic 头解析出的客户端凭证与请求参数后统一输出：
     * 响应状态码为 200 时输出 info，非 200 且非 500 时输出 warn，便于快速定位认证失败的请求。
     * 日志记录失败不影响请求的正常处理。
     * </p>
     *
     * @param request HTTP 请求对象
     * @param responseStatus 响应状态码
     */
    private void logRequest(HttpServletRequest request, int responseStatus) {

        // 将请求参数转换为单值 Map
        Map<String, String> urlencodeParam = convertParameters(request.getParameterMap());
        Map<String, String> param = new LinkedHashMap<>(urlencodeParam.size());

        // 合并 Basic 凭证（头存在且解析成功时才写入）
        String[] clientCredentials = resolveBasicCredentials(request.getHeader(HttpHeaders.AUTHORIZATION));
        if (clientCredentials[0] != null) {
            param.put(OAuth2ParameterNames.CLIENT_ID, clientCredentials[0]);
            param.put(OAuth2ParameterNames.CLIENT_SECRET, clientCredentials[1]);
        }
        param.putAll(urlencodeParam);

        // 记录请求的类型、URL、方法、IP、响应状态码及参数
        Map<String, String> logs = new LinkedHashMap<>(LOG_MAP_INITIAL_CAPACITY);
        logs.put(LogTagConstants.TYPE, LogCommonTypeEnum.WEB.getDesc());
        logs.put(LogTagConstants.URL, request.getRequestURL().toString());
        logs.put(LogTagConstants.METHOD, request.getMethod());
        logs.put(LogTagConstants.IP, WebUtils.getRequestHost(request));
        logs.put(LogTagConstants.CODE, String.valueOf(responseStatus));
        logs.put(LogTagConstants.PARAM, param.toString());

        // 响应 200 输出 info，非 200 且非 500 时输出 warn
        if (HttpServletResponse.SC_OK == responseStatus) {
            LogUtils.info(log, logs);
        } else if (responseStatus != HttpServletResponse.SC_INTERNAL_SERVER_ERROR) {
            LogUtils.warn(log, logs);
        }

    }

    /**
     * 解析 Authorization Basic 头中的客户端凭证
     * <p>
     * Basic 格式为 base64(client_id:client_secret)；依据 RFC 6749 第 2.3.1 节，
     * client_id 与 client_secret 先 URL 编码后再拼接编码，故 Base64 解码后
     * 需按首个冒号切分（client_secret 中允许存在冒号）并分别做 URL 解码还原。
     * </p>
     *
     * @param authorization Authorization 请求头
     * @return 长度为 2 的数组 [clientId, clientSecret]；非 Basic 格式或解析失败时两个元素均为 null
     */
    private String[] resolveBasicCredentials(String authorization) {

        if (StringUtils.startsWithIgnoreCase(authorization, BASIC_PREFIX)) {
            try {

                // Base64 解码凭证信息
                String decodedCredentials = new String(
                        Base64.getDecoder().decode(authorization.substring(BASIC_PREFIX.length()).trim()),
                        StandardCharsets.UTF_8);

                // 按首个冒号切分出编码后的 clientId 与 clientSecret
                int separatorIndex = decodedCredentials.indexOf(':');
                String encodedClientId =
                        separatorIndex < 0 ? decodedCredentials : decodedCredentials.substring(0, separatorIndex);
                String encodedClientSecret =
                        separatorIndex < 0 ? null : decodedCredentials.substring(separatorIndex + 1);

                // URL 解码还原真实值（clientSecret 不存在时保持 null）
                return new String[] {URLDecoder.decode(encodedClientId, StandardCharsets.UTF_8),
                        encodedClientSecret == null ? null
                                : URLDecoder.decode(encodedClientSecret, StandardCharsets.UTF_8)};

            } catch (IllegalArgumentException e) {
                log.warn("Authorization Basic 头解析失败: {}", authorization);
            }
        }

        return new String[] {null, null};

    }

    /**
     * 将请求参数转换为单值 Map
     * <p>
     * 同键多值以逗号拼接；POST 表单请求为 x-www-form-urlencoded 请求体参数，GET 请求为查询参数。
     * </p>
     *
     * @param parameterMap 原始请求参数（值为数组）
     * @return 转换后的单值参数 Map
     */
    private Map<String, String> convertParameters(Map<String, String[]> parameterMap) {
        return parameterMap.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, parameter -> String.join(",", parameter.getValue())));
    }

}
