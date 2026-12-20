package com.maozi.gateway.utils;

import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.context.TraceIdContext;
import io.opentelemetry.api.trace.Span;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.reactive.ServerHttpRequest;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Web 工具类
 * <p>
 * 提供从 HTTP 请求中获取客户端真实 IP 地址的能力，
 * 兼容 Nginx、Apache、WebLogic 等多种反向代理场景；
 * 并提供网关日志链路追踪 ID 的统一解析逻辑。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public final class WebUtils {

    /** 获取客户端真实 IP 的代理请求头，按优先级从高到低排列 */
    private static final List<String> CLIENT_IP_HEADERS = List.of(
            "x-forwarded-for", "Proxy-Client-IP", "WL-Proxy-Client-IP",
            "HTTP_CLIENT_IP", "HTTP_X_FORWARDED_FOR", "X-Real-IP");

    /** 逗号分隔切分模式（多 IP 场景取首段，预编译） */
    private static final Pattern COMMA_SPLIT_PATTERN = Pattern.compile(SymbolConstants.COMMA);

    /** 多 IP 场景下客户端真实 IP 所在的下标（首个分段） */
    private static final int CLIENT_IP_INDEX = 0;

    /** 合法链路追踪 ID 的格式：8~64 位字母、数字与连字符（UUID 为 36 位，OpenTelemetry 为 32 位十六进制），预编译 */
    private static final Pattern TRACE_ID_PATTERN = Pattern.compile("^[0-9a-zA-Z-]{8,64}$");

    /** 私有构造器，防止工具类被实例化 */
    private WebUtils() {}

    /**
     * 获取客户端真实 IP 地址
     * <p>
     * 按 {@link #CLIENT_IP_HEADERS} 优先级从反向代理请求头提取 IP，均无效时回退至远程地址
     * （仍无法解析时返回 unknown）；多 IP 场景取首段，IPv6 本地回环地址转为 {@code 127.0.0.1}。
     * </p>
     *
     * @param request 服务端 HTTP 请求对象
     * @return 客户端真实 IP 地址
     */
    public static String getRequestHost(ServerHttpRequest request) {

        HttpHeaders headers = request.getHeaders();

        // 按优先级依次从反向代理请求头中提取
        String requestHost = null;
        boolean requestHostBlankOrUnknown = true;
        for (String header : CLIENT_IP_HEADERS) {
            requestHost = headers.getFirst(header);
            requestHostBlankOrUnknown = isBlankOrUnknown(requestHost);
            if (!requestHostBlankOrUnknown) {
                break;
            }
        }

        // 代理头均无效时回退至远程连接地址
        if (requestHostBlankOrUnknown) {
            requestHost = getRemoteHostAddress(request.getRemoteAddress());
        }

        // 多 IP 场景（如 x-forwarded-for）取首段作为客户端真实 IP，全逗号时返回 unknown
        if (requestHost != null && requestHost.contains(SymbolConstants.COMMA)) {
            String[] hosts = COMMA_SPLIT_PATTERN.split(requestHost);
            requestHost = hosts.length > CLIENT_IP_INDEX
                    ? hosts[CLIENT_IP_INDEX].trim() : com.maozi.common.WebUtils.UNKNOWN;
        }

        // 将 IPv6 本地回环地址统一转换为 IPv4 格式
        if (com.maozi.common.WebUtils.LOCAL_LOOPBACK_IP.equals(requestHost)) {
            requestHost = com.maozi.common.WebUtils.LOCAL_IP;
        }

        return requestHost;

    }

    /**
     * 解析用于网关日志的链路追踪 ID
     * <p>
     * OpenTelemetry 已生成有效 traceId 时返回 {@code null}（由其 MDC 集成接管，不覆盖）；
     * 否则优先复用请求头中格式合法的 traceId，缺失或非法时生成随机 UUID（防止外部请求头污染日志）。
     * </p>
     *
     * @param request 服务端 HTTP 请求对象
     * @return 自定义链路追踪 ID；OpenTelemetry 已接管时返回 {@code null}
     */
    public static String resolveTraceId(ServerHttpRequest request) {

        // OpenTelemetry 已生成有效 traceId 时由其 MDC 集成接管
        boolean otelTraceAbsent = TraceIdContext.TRACE_ID_VALUE
                .equals(Span.current().getSpanContext().getTraceId());
        if (!otelTraceAbsent) {
            return null;
        }

        // 请求头属外部不可信入参：优先复用格式合法的 traceId，缺失或非法时生成 UUID
        String traceId = request.getHeaders().getFirst(TraceIdContext.KEY);
        boolean traceIdValid = StringUtils.isNotEmpty(traceId) && TRACE_ID_PATTERN.matcher(traceId).matches();
        return traceIdValid ? traceId : UUID.randomUUID().toString();

    }

    /**
     * 从远程地址中提取主机 IP 字符串
     *
     * @param remoteAddress 请求远程地址，可能为 null 或未解析出 IP
     * @return 主机 IP 字符串，无法获取时返回 unknown
     */
    private static String getRemoteHostAddress(InetSocketAddress remoteAddress) {

        if (Objects.isNull(remoteAddress)) {
            return com.maozi.common.WebUtils.UNKNOWN;
        }

        InetAddress address = remoteAddress.getAddress();
        if (Objects.isNull(address)) {
            return com.maozi.common.WebUtils.UNKNOWN;
        }

        return address.getHostAddress();

    }

    /**
     * 统一判断：IP 是否为 null、空字符串、纯空白字符串或 unknown（忽略大小写）。
     *
     * @param ip 待检查的 IP 字符串
     * @return 如果 IP 为空、空白或 "unknown" 则返回 true
     */
    private static boolean isBlankOrUnknown(String ip) {
        return Objects.isNull(ip) || ip.isBlank() || com.maozi.common.WebUtils.UNKNOWN.equalsIgnoreCase(ip);
    }

}
