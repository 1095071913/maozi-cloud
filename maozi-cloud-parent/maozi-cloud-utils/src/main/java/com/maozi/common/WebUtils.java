package com.maozi.common;

import cn.hutool.extra.servlet.JakartaServletUtil;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.util.Objects;

/**
 * Web 工具类
 * <p>
 * 提供 HTTP 请求/响应的常用操作方法，包括获取当前请求和响应对象、
 * 向响应中写入 JSON 数据、获取客户端真实 IP 地址等功能。
 * 主要用于在非 Controller 层（如 Service、Utils 等）中访问 Web 上下文信息。
 * </p>
 *
 * @author maozi
 * @date 2026/4/24 14:11
 */
@Slf4j
public final class WebUtils {

    /** 本地 IP 地址 */
    public static final String LOCAL_IP = "127.0.0.1";

    /** 本地回环 IP 地址（IPv6） */
    public static final String LOCAL_LOOPBACK_IP = "0:0:0:0:0:0:0:1";

    /** 代理头中无法识别客户端 IP 时的占位值 */
    public static final String UNKNOWN = "unknown";

    /** 私有构造器，防止工具类被实例化 */
    private WebUtils() {}

    /**
     * 判断当前线程是否处于 HTTP 请求上下文
     *
     * @return 在 Web 请求线程中返回 true，否则返回 false
     */
    public static boolean isHttpRequest() {
        return ObjectUtils.isNotNull(getRequest());
    }

    /**
     * 判断当前线程是否不在 HTTP 请求上下文
     *
     * @return 不在 Web 请求线程中返回 true，否则返回 false
     */
    public static boolean notHttpRequest() {
        return !isHttpRequest();
    }

    /**
     * 获取当前 HTTP 请求对象
     *
     * @return 当前 HttpServletRequest，不在 Web 请求上下文中时返回 null
     */
    public static HttpServletRequest getRequest() {
        ServletRequestAttributes servletRequestAttributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (Objects.isNull(servletRequestAttributes)) {
            return null;
        }
        return servletRequestAttributes.getRequest();
    }

    /**
     * 获取当前 HTTP 响应对象
     *
     * @return 当前 HttpServletResponse，不在 Web 请求上下文中时返回 null
     */
    public static HttpServletResponse getResponse() {
        ServletRequestAttributes servletRequestAttributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (Objects.isNull(servletRequestAttributes)) {
            return null;
        }
        return servletRequestAttributes.getResponse();
    }

    /**
     * 将数据序列化为 JSON 写入响应输出流（Content-Type 为 application/json）
     * <p>
     * 响应对象或数据为空时不做任何操作；写出异常时仅记录 error 日志，不向外抛出。
     * </p>
     *
     * @param response HTTP 响应对象
     * @param data 要写入的数据对象
     */
    public static void writeResponseBody(HttpServletResponse response, Object data) {

        if (Objects.isNull(response) || Objects.isNull(data)) {
            return;
        }

        response.setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);

        try {
            JacksonUtils.getObjectMapper().writeValue(response.getOutputStream(), data);
        } catch (IOException e) {
            log.error("write response body json error, data: {}", data, e);
        }

    }

    /**
     * 获取当前请求的客户端真实 IP 地址
     *
     * @return 客户端 IP 地址
     * @throws NullPointerException 不在 Web 请求上下文中调用时抛出
     */
    public static String getRequestHost() {
        String requestHost = JakartaServletUtil.getClientIP(Objects.requireNonNull(getRequest()));
        return LOCAL_LOOPBACK_IP.equals(requestHost) ? LOCAL_IP : requestHost;
    }

    /**
     * 获取指定请求的客户端真实 IP 地址
     *
     * @param request HTTP 请求对象
     * @return 客户端 IP 地址
     */
    public static String getRequestHost(HttpServletRequest request) {
        String requestHost = JakartaServletUtil.getClientIP(request);
        return LOCAL_LOOPBACK_IP.equals(requestHost) ? LOCAL_IP : requestHost;
    }

}
