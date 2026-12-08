package com.maozi.opentelemetry.web.config;

import com.google.auto.service.AutoService;
import io.opentelemetry.javaagent.bootstrap.http.HttpServerResponseCustomizer;
import io.opentelemetry.javaagent.bootstrap.http.HttpServerResponseMutator;
import io.opentelemetry.javaagent.shaded.io.opentelemetry.api.trace.Span;
import io.opentelemetry.javaagent.shaded.io.opentelemetry.api.trace.SpanContext;
import io.opentelemetry.javaagent.shaded.io.opentelemetry.context.Context;

import java.util.Objects;
import java.util.Set;

/**
 * HTTP 响应追踪 ID 注入定制器，通过 SPI 自动注册并在网关 Netty 响应中注入 {@code X-TraceId} 响应头
 *
 * @author pengjinlong
 * @date 2026/07/04
 */
@AutoService(HttpServerResponseCustomizer.class)
public class AgentHttpResponseCustomizer implements HttpServerResponseCustomizer {

    /** 追踪 ID 响应头名称 */
    private static final String TRACE_ID_HEADER_KEY = "X-TraceId";

    /** 需要注入追踪 ID 的响应类型集合（网关转发的 Netty 响应；Set 类型保证 O(1) 查找） */
    private static final Set<String> TRACE_ID_RESPONSE_CLASSES = Set.of(
            "io.netty.handler.codec.http.DefaultHttpResponse",
            "io.netty.handler.codec.http.DefaultFullHttpResponse"
    );

    /**
     * 当响应类型为网关 Netty 响应时，从当前上下文提取追踪 ID 并注入 {@code X-TraceId} 响应头
     *
     * @param context 当前上下文
     * @param response 原始响应对象
     * @param responseMutator 响应修改器，用于追加响应头
     * @param <RESPONSE> 响应对象类型
     */
    @Override
    public <RESPONSE> void customize(Context context, RESPONSE response,
            HttpServerResponseMutator<RESPONSE> responseMutator) {

        // 响应为空或非网关 Netty 响应（如服务层的 io.undertow.server.HttpServerExchange）时直接跳过，
        // 避免无谓提取 Span 上下文
        if (Objects.isNull(response) || !TRACE_ID_RESPONSE_CLASSES.contains(response.getClass().getName())) {
            return;
        }

        // 从当前上下文提取 Span 上下文，写入追踪 ID 响应头
        SpanContext spanContext = Span.fromContext(context).getSpanContext();
        responseMutator.appendHeader(response, TRACE_ID_HEADER_KEY, spanContext.getTraceId());

    }

}
