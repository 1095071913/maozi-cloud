package com.maozi.gateway.utils;

import com.maozi.common.constant.SymbolConstant;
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
public final class WebUtil {

    /** 私有构造器，防止工具类被实例化 */
    private WebUtil() {}

    /** 获取客户端真实 IP 的代理请求头，按优先级从高到低排列 */
    private static final List<String> CLIENT_IP_HEADERS = List.of(
            "x-forwarded-for", "Proxy-Client-IP", "WL-Proxy-Client-IP",
            "HTTP_CLIENT_IP", "HTTP_X_FORWARDED_FOR", "X-Real-IP");

    /** 逗号分隔切分模式（多 IP 场景取首段，预编译） */
    private static final Pattern COMMA_SPLIT_PATTERN = Pattern.compile(SymbolConstant.COMMA);

    /** 多 IP 场景下客户端真实 IP 所在的下标（首个分段） */
    private static final int CLIENT_IP_INDEX = 0;

    /** 合法链路追踪 ID 的格式：8~64 位字母、数字与连字符（UUID 为 36 位，OpenTelemetry 为 32 位十六进制），预编译 */
    private static final Pattern TRACE_ID_PATTERN = Pattern.compile("^[0-9a-zA-Z-]{8,64}$");

    /**
     * 获取客户端真实 IP 地址
     * <p>
     * 按优先级依次从 X-Forwarded-For、Proxy-Client-IP、WL-Proxy-Client-IP、
     * HTTP_CLIENT_IP、HTTP_X_FORWARDED_FOR、X-Real-IP 请求头中获取，
     * 均无效时取请求远程地址兜底（远程地址无法解析出 IP 时返回 unknown）；
     * X-Forwarded-For 含多个 IP（客户端IP, 代理1, 代理2...）时取第一个，
     * IPv6 本地回环地址（0:0:0:0:0:0:0:1）转换为 IPv4 的 127.0.0.1。
     * </p>
     *
     * @param request 服务端 HTTP 请求对象
     * @return 客户端真实 IP 地址
     */
    public static String getRequestHost(ServerHttpRequest request) {

        HttpHeaders headers = request.getHeaders();

        // 按优先级依次从反向代理 header 中获取
        String requestHost = null;

        // 缓存判空结果，避免同一方法内重复调用（循环终止与兜底判断共用）
        boolean requestHostBlankOrUnknown = true;
        for (String header : CLIENT_IP_HEADERS) {
            requestHost = headers.getFirst(header);
            requestHostBlankOrUnknown = isBlankOrUnknown(requestHost);
            if (!requestHostBlankOrUnknown) {
                break;
            }
        }

        // 兜底：直接获取远程地址
        if (requestHostBlankOrUnknown) {
            requestHost = getRemoteHostAddress(request.getRemoteAddress());
        }

        // 处理多 IP 情况（x-forwarded-for 会返回 客户端IP,代理1,代理2...）
        if (requestHost != null && requestHost.contains(SymbolConstant.COMMA)) {
            // 固定取第一段并去除首尾空白（x-forwarded-for 首位即客户端真实 IP）
            String[] hosts = COMMA_SPLIT_PATTERN.split(requestHost);

            // 按 split 结果做索引访问前先校验长度：请求头仅由逗号组成时切分结果为空数组
            requestHost = hosts.length > CLIENT_IP_INDEX
                    ? hosts[CLIENT_IP_INDEX].trim() : com.maozi.common.WebUtil.UNKNOWN;
        }

        // 处理 IPv6 本地回环地址，转换为 IPv4 格式
        if (com.maozi.common.WebUtil.LOCAL_LOOPBACK_IP.equals(requestHost)) {
            requestHost = com.maozi.common.WebUtil.LOCAL_IP;
        }

        return requestHost;

    }

    /**
     * 解析用于网关日志的链路追踪 ID
     * <p>
     * OpenTelemetry 已生成有效 traceId 时返回 {@code null}（由其 MDC 集成接管，不覆盖）；
     * 否则优先复用请求头中携带的 traceId（格式非法时视为缺失，防止外部请求头污染日志与 MDC），
     * 缺失时生成随机 UUID。
     * 网关内各处需要向 MDC 写入 traceId 时统一调用本方法，避免重复实现判断逻辑。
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

        // 请求头来自外部请求，属不可信入参：优先复用格式合法的 traceId，缺失或非法时生成 UUID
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

        // 远程地址为空时无法获取 IP，返回 unknown
        if (Objects.isNull(remoteAddress)) {
            return com.maozi.common.WebUtil.UNKNOWN;
        }

        // 缓存解析出的 IP 地址，避免判空与获取主机地址字符串时重复调用 getAddress()
        InetAddress address = remoteAddress.getAddress();
        if (Objects.isNull(address)) {
            return com.maozi.common.WebUtil.UNKNOWN;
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
        return Objects.isNull(ip) || ip.isBlank() || com.maozi.common.WebUtil.UNKNOWN.equalsIgnoreCase(ip);
    }

}
