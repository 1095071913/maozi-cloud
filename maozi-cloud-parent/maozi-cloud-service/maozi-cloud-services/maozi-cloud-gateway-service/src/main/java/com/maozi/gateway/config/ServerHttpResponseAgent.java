package com.maozi.gateway.config;

import com.maozi.common.CollectionUtils;
import com.maozi.common.JacksonUtils;
import com.maozi.common.LogUtils;
import com.maozi.common.context.TraceIdContext;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.common.result.success.SuccessResult;
import com.maozi.gateway.utils.WebUtils;
import jakarta.annotation.Nonnull;
import lombok.extern.slf4j.Slf4j;
import org.reactivestreams.Publisher;
import org.slf4j.MDC;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferFactory;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 服务端响应代理装饰器
 * <p>
 * 继承 {@link ServerHttpResponseDecorator}，在响应体写入阶段缓存并解析响应体，
 * 结合 HTTP 状态码与业务码（{@code code}）以 INFO/ERROR 级别输出网关请求日志，
 * 并在 OpenTelemetry 未生成有效 traceId 时就地写入、清理 MDC。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
public class ServerHttpResponseAgent extends ServerHttpResponseDecorator {

    /** 响应体中业务状态码的字段名 */
    private static final String RESULT_CODE_KEY = "code";

    /** 日志信息收集 Map，由 RequestLogFilter 传入，记录响应时用于输出网关请求日志 */
    private final Map<String, String> logs;

    /** 服务端请求对象，用于读取链路追踪 ID 请求头 */
    private final ServerHttpRequest request;

    /**
     * 构造响应代理装饰器。
     *
     * @param logs        日志信息收集 Map
     * @param response    原始服务端响应对象
     * @param request     服务端请求对象，用于读取链路追踪 ID 请求头
     */
    public ServerHttpResponseAgent(Map<String, String> logs, ServerHttpResponse response,
            ServerHttpRequest request) {

        super(response);

        this.logs = logs;
        this.request = request;

    }

    /**
     * 拦截响应体写入：响应体为 Flux 时缓冲合并并记录日志，非 Flux 类型直接透传
     *
     * @param body 响应体数据流
     * @return 写入完成的 Void Mono
     */
    @Override
    public Mono<Void> writeWith(@Nonnull Publisher<? extends DataBuffer> body) {

        if (body instanceof Flux<? extends DataBuffer> fluxBody) {

            DataBufferFactory bufferFactory = super.getDelegate().bufferFactory();

            return super.writeWith(fluxBody.buffer()
                    .map(dataBuffers -> aggregateAndLog(dataBuffers, bufferFactory)));

        }

        return super.writeWith(body);

    }

    /**
     * 合并响应体数据块、记录分级响应日志并重新包装为 DataBuffer
     * <p>
     * 合并释放原始 DataBuffer 后按 UTF-8 解析业务码，写入临时 MDC 并输出日志，
     * 最终在 finally 块中关闭流并清理自定义 MDC。
     * </p>
     *
     * @param dataBuffers 响应体数据块列表
     * @param bufferFactory 响应缓冲区工厂
     * @return 合并后的响应数据缓冲区
     * @throws BusinessResultException 重新包装响应字节为 DataBuffer 失败时抛出
     */
    private DataBuffer aggregateAndLog(List<? extends DataBuffer> dataBuffers, DataBufferFactory bufferFactory) {

        // 合并所有数据块字节并释放原始 DataBuffer，防止内存泄漏
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        dataBuffers.forEach(dataBuffer -> {
            byte[] array = new byte[dataBuffer.readableByteCount()];
            dataBuffer.read(array);
            try {
                outputStream.write(array);
            } catch (IOException e) {
                log.warn("write response buffer error", e);
            }
            DataBufferUtils.release(dataBuffer);
        });

        String responseBody = outputStream.toString(StandardCharsets.UTF_8);

        // 尝试按 JSON 解析响应体以提取业务码
        Map<?, ?> result = JacksonUtils.jsonToObject(responseBody, Map.class);

        // OpenTelemetry 未生成有效 traceId 时写入自定义 traceId 到 MDC，避免覆盖 OTel 托管值
        String traceId = WebUtils.resolveTraceId(request);
        if (Objects.nonNull(traceId)) {
            MDC.put(TraceIdContext.MDC_TRACE_ID_KEY, traceId);
        }

        try {

            // 根据 HTTP 状态码与业务码决定日志级别（无响应体或无业务码按业务成功处理）
            HttpStatusCode statusCode = super.getDelegate().getStatusCode();
            boolean httpOk = Objects.nonNull(statusCode) && statusCode.value() == HttpStatus.OK.value();

            Object resultCode = Objects.isNull(result) ? null : result.get(RESULT_CODE_KEY);

            boolean businessSuccess = CollectionUtils.isEmpty(result) || Objects.isNull(resultCode)
                    || String.valueOf(SuccessResult.RESULT_SUCCESS_DEFAULT_CODE).equals(String.valueOf(resultCode));

            if (httpOk && businessSuccess) {
                LogUtils.info(log, logs);
            } else {
                LogUtils.error(log, logs);
            }

            DataBuffer buffer;
            try {
                buffer = bufferFactory.wrap(outputStream.toByteArray());
            } catch (Exception e) {
                // 包装失败时抛出业务异常，避免返回 null 触发 Reactor map NPE 掩盖根因
                log.error("wrap response body error", e);
                throw new BusinessResultException(SystemErrorCode.SYSTEM_ERROR, e);
            }

            return buffer;

        } finally {
            // 关闭流并仅清理本方法写入的自定义 traceId，避免误清 OTel 托管的 MDC
            try {
                outputStream.close();
            } catch (IOException e) {
                log.warn("close response buffer error", e);
            }
            if (Objects.nonNull(traceId)) {
                MDC.remove(TraceIdContext.MDC_TRACE_ID_KEY);
            }
        }

    }

}
