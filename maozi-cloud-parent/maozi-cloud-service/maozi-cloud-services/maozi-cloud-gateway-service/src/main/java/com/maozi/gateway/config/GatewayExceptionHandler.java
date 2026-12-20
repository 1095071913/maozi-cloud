package com.maozi.gateway.config;

import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.maozi.common.LogUtils;
import com.maozi.common.ResultUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.context.TraceIdContext;
import com.maozi.common.enums.LogCommonTypeEnum;
import com.maozi.common.result.error.ErrorResult;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.gateway.util.WebUtils;
import jakarta.annotation.Nonnull;
import lombok.Setter;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.boot.web.reactive.error.ErrorWebExceptionHandler;
import org.springframework.cloud.gateway.support.NotFoundException;
import org.springframework.http.MediaType;
import org.springframework.http.codec.HttpMessageReader;
import org.springframework.http.codec.HttpMessageWriter;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.util.Assert;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.server.RequestPredicates;
import org.springframework.web.reactive.function.server.RouterFunctions;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import org.springframework.web.reactive.result.view.ViewResolver;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import reactor.netty.channel.AbortedException;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 网关全局异常处理器
 * <p>
 * 统一处理网关层异常并记录错误日志：透传客户端断连（{@link AbortedException}）；
 * 业务异常（{@link BusinessResultException}）沿用其自身错误结果；
 * 服务未找到（{@link NotFoundException}）、Sentinel 限流（{@link BlockException}）
 * 及其他异常转为标准 JSON 错误响应。实例由 {@link GatewayExceptionConfig} 装配管理。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
public class GatewayExceptionHandler implements ErrorWebExceptionHandler {

    /** 错误日志 Map 的初始容量 */
    private static final int LOG_MAP_INITIAL_CAPACITY = 8;

    /** HTTP 消息读取器列表，用于解析请求体 */
    private List<HttpMessageReader<?>> messageReaders = Collections.emptyList();

    /** HTTP 消息写入器列表，用于序列化响应体 */
    private List<HttpMessageWriter<?>> messageWriters = Collections.emptyList();

    /** 视图解析器列表，用于视图渲染（由 Lombok Setter 暴露设置方法） */
    @Setter
    private List<ViewResolver> viewResolvers = Collections.emptyList();

    /**
     * 设置 HTTP 消息读取器。
     *
     * @param messageReaders 消息读取器列表
     */
    public void setMessageReaders(List<HttpMessageReader<?>> messageReaders) {
        Assert.notNull(messageReaders, "'messageReaders' must not be null");
        this.messageReaders = messageReaders;
    }

    /**
     * 设置 HTTP 消息写入器。
     *
     * @param messageWriters 消息写入器列表
     */
    public void setMessageWriters(List<HttpMessageWriter<?>> messageWriters) {
        Assert.notNull(messageWriters, "'messageWriters' must not be null");
        this.messageWriters = messageWriters;
    }

    /**
     * 将异常处理结果渲染为 JSON 格式的 ServerResponse
     *
     * @param result 异常处理结果
     * @return 包含错误信息的 ServerResponse
     */
    protected Mono<ServerResponse> renderErrorResponse(ErrorResult<?> result) {
        return ServerResponse.status(result.getHttpCode()).contentType(MediaType.APPLICATION_JSON)
                .body(BodyInserters.fromValue(result));
    }

    /**
     * 将 ServerResponse 写入到 ServerWebExchange 中
     *
     * @param exchange 服务端 Web 交换上下文
     * @param response 要写入的服务端响应
     * @return 写入完成的 Void Mono
     */
    private Mono<? extends Void> write(ServerWebExchange exchange, ServerResponse response) {
        exchange.getResponse().getHeaders().setContentType(response.headers().getContentType());
        return response.writeTo(exchange, new ResponseContext());
    }

    /**
     * 为 ServerResponse 提供消息写入器与视图解析器的上下文实现
     *
     * @author maozi
     * @date 2026/11/08
     */
    private class ResponseContext implements ServerResponse.Context {

        /**
         * 返回外部类的 HTTP 消息写入器列表
         *
         * @return HTTP 消息写入器列表
         */
        @Override
        public List<HttpMessageWriter<?>> messageWriters() {
            return GatewayExceptionHandler.this.messageWriters;
        }

        /**
         * 返回外部类的视图解析器列表
         *
         * @return 视图解析器列表
         */
        @Override
        public List<ViewResolver> viewResolvers() {
            return GatewayExceptionHandler.this.viewResolvers;
        }
    }

    /**
     * 处理网关异常的核心方法
     * <p>
     * 按异常类型构建对应的错误响应（分类详见类注释），同时在 OpenTelemetry
     * 未生成有效 traceId 时向 MDC 写入 traceId，并记录完整的请求信息与错误详情。
     * </p>
     *
     * @param exchange 服务端 Web 交换上下文
     * @param e        捕获到的异常
     * @return 写入错误响应后完成的空 Mono；
     *         客户端断连或响应已提交时返回包含原异常的 Mono.error
     */
    @Override
    public Mono<Void> handle(ServerWebExchange exchange, @Nonnull Throwable e) {

        ServerHttpRequest request = exchange.getRequest();

        // 客户端中途断连时连接已关闭，不记录错误日志直接透传（由 Reactor 钩子静默处理）
        if (e instanceof AbortedException) {
            return Mono.error(e);
        }

        // OpenTelemetry 未生成有效 traceId 时写入自定义 traceId 到 MDC，避免覆盖 OTel 托管值
        String traceId = WebUtils.resolveTraceId(request);
        if (Objects.nonNull(traceId)) {
            MDC.put(TraceIdContext.MDC_TRACE_ID_KEY, traceId);
        }

        ErrorResult<?> result;

        try {

            // 收集请求基本信息并按异常类型构建错误响应
            Map<String, String> logs = new LinkedHashMap<>(LOG_MAP_INITIAL_CAPACITY);
            logs.put(LogTagConstants.TYPE, LogCommonTypeEnum.GATEWAY.getDesc());
            logs.put(LogTagConstants.IP, WebUtils.getRequestHost(request));
            logs.put(LogTagConstants.URL, request.getURI().toString());
            logs.put(LogTagConstants.METHOD, Objects.requireNonNull(request.getMethod()).toString());

            if (e instanceof NotFoundException) {
                result = ResultUtils.error(SystemErrorCode.SERVICE_NOT_EXIST_ERROR)
                        .setHttpCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE);
                
            } else if (e instanceof BusinessResultException businessResultException) {

                result = businessResultException.getErrorResult();

            } else if (BlockException.isBlockException(e)) {
                result = ResultUtils.error(SystemErrorCode.CURRENT_LIMITING_ERROR)
                    .setHttpCode(SystemErrorCode.CURRENT_LIMITING_ERROR_DEFAULT_CODE);
                
            } else {
                result = ResultUtils.error(SystemErrorCode.SYSTEM_ERROR)
                        .setHttpCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE);
            }

            LogUtils.error(log, logs, e);

        } finally {
            // 仅清理本方法写入的自定义 traceId，避免误清 OTel 托管的 MDC
            if (Objects.nonNull(traceId)) {
                MDC.remove(TraceIdContext.MDC_TRACE_ID_KEY);
            }
        }

        // 响应已提交时无法写入错误响应，直接透传异常
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(e);
        }

        // 渲染并写入 JSON 错误响应
        ServerRequest newRequest = ServerRequest.create(exchange, this.messageReaders);
        return RouterFunctions.route(RequestPredicates.all(), req -> renderErrorResponse(result))
                .route(newRequest)
                .switchIfEmpty(Mono.error(e)).flatMap(handler -> handler.handle(newRequest))
                .flatMap(response -> write(exchange, response));
    }

}
