package com.maozi.gateway.config;

import com.maozi.common.CollectionUtil;
import com.maozi.common.JacksonUtil;
import com.maozi.common.LogUtil;
import com.maozi.common.context.TraceIdContext;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import com.maozi.common.result.success.SuccessResult;
import com.maozi.gateway.utils.WebUtil;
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
 * 服务端响应代理装饰器。
 * <p>
 * 继承 ServerHttpResponseDecorator，拦截响应体的写入过程，实现以下功能：
 * 1. 读取并缓存响应体内容；
 * 2. 判断响应体是否为自定义格式（包含 code 字段）；
 * 3. 根据响应状态码和业务码以对应级别（ERROR 或 INFO）输出网关请求日志；
 * 4. 在 OpenTelemetry 未生成有效 traceId 时，为上述日志写入链路追踪 ID。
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
     * 拦截响应体写入
     * <p>
     * 响应体为 Flux 时缓冲全部数据块，合并后交由
     * {@link #aggregateAndLog(List, DataBufferFactory)} 记录响应日志并重新包装为
     * DataBuffer 写入下游；非 Flux 类型直接透传。
     * </p>
     *
     * @param body 响应体数据流
     * @return 写入完成的 Void Mono
     */
    @Override
    public Mono<Void> writeWith(@Nonnull Publisher<? extends DataBuffer> body) {

        if (body instanceof Flux<? extends DataBuffer> fluxBody) {

            // 响应缓冲区工厂，用于将合并后的字节重新包装为 DataBuffer
            DataBufferFactory bufferFactory = super.getDelegate().bufferFactory();

            return super.writeWith(fluxBody.buffer()
                    .map(dataBuffers -> aggregateAndLog(dataBuffers, bufferFactory)));

        }

        // 非 Flux 类型直接透传
        return super.writeWith(body);

    }

    /**
     * 合并响应体数据块，记录响应日志并重新包装为 DataBuffer
     * <p>
     * 合并所有 DataBuffer 为字节数组后：解析 JSON 响应体判断是否为自定义格式、
     * 在 OpenTelemetry 未生成有效 traceId 时向 MDC 写入 traceId、
     * 根据响应状态和业务码记录对应级别的日志；
     * 最后包装结果字节返回，并在 finally 中关闭流与清理 MDC
     * </p>
     *
     * @param dataBuffers 响应体数据块列表
     * @param bufferFactory 响应缓冲区工厂
     * @return 合并后的响应数据缓冲区
     */
    private DataBuffer aggregateAndLog(List<? extends DataBuffer> dataBuffers, DataBufferFactory bufferFactory) {

        // 合并所有数据缓冲区的字节数据
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

        dataBuffers.forEach(dataBuffer -> {
            byte[] array = new byte[dataBuffer.readableByteCount()];
            dataBuffer.read(array);
            try {
                outputStream.write(array);
            } catch (IOException e) {
                // 内存字节流写入不会真正发生 IO 异常，防御性捕获并记录
                log.warn("write response buffer error", e);
            }
            // 释放 DataBuffer 资源，防止内存泄漏
            DataBufferUtils.release(dataBuffer);
        });

        // 按响应体实际编码（JSON 统一为 UTF-8）解码，不依赖平台默认字符集
        String responseBody = outputStream.toString(StandardCharsets.UTF_8);

        // 尝试将响应体解析为 Map，判断是否为自定义响应格式
        Map<?, ?> result = JacksonUtil.jsonToObject(responseBody, Map.class);

        // OpenTelemetry 未生成有效 traceId 时，解析自定义 traceId 写入 MDC；OTel 已有则由其 MDC 集成接管
        String traceId = WebUtil.resolveTraceId(request);
        if (Objects.nonNull(traceId)) {
            MDC.put(TraceIdContext.MDC_TRACE_ID_KEY, traceId);
        }

        try {

            // 根据响应状态和业务码决定日志级别
            // 响应状态码为 null 时视为非 200（包装类判空，避免自动拆箱 NPE）
            HttpStatusCode statusCode = super.getDelegate().getStatusCode();
            boolean httpOk = Objects.nonNull(statusCode) && statusCode.value() == HttpStatus.OK.value();

            // 缓存业务码，判空与取值共用，避免同一方法内重复调用
            Object resultCode = Objects.isNull(result) ? null : result.get(RESULT_CODE_KEY);

            // 无响应体或无业务码时视为业务成功；业务码为包装类型，统一转为字符串比较避免 NPE
            boolean businessSuccess = CollectionUtil.isEmpty(result) || Objects.isNull(resultCode)
                    || String.valueOf(SuccessResult.RESULT_SUCCESS_DEFAULT_CODE).equals(String.valueOf(resultCode));

            if (httpOk && businessSuccess) {
                // 正常响应，记录信息日志
                LogUtil.info(log, logs);
            } else {
                // HTTP 状态码或业务码非成功，记录错误日志
                LogUtil.error(log, logs);
            }

            // 包装结果字节并返回
            DataBuffer buffer;
            try {
                buffer = bufferFactory.wrap(outputStream.toByteArray());
            } catch (Exception e) {
                // 包装失败时包装为业务异常向上抛出：若吞掉异常返回 null，
                // Reactor 的 map 会因 null 抛 NPE，掩盖真正的失败原因
                log.error("wrap response body error", e);
                throw new BusinessResultException(SystemErrorCode.SYSTEM_ERROR, e);
            }

            return buffer;

        } finally {
            // 无论解析或记录日志是否异常都关闭流并清理 MDC，防止线程复用导致数据泄漏
            try {
                outputStream.close();
            } catch (IOException e) {
                log.warn("close response buffer error", e);
            }
            // 仅清理本方法写入的自定义 traceId，避免在 OTel 已接管 MDC 时误清其 trace_id
            if (Objects.nonNull(traceId)) {
                MDC.remove(TraceIdContext.MDC_TRACE_ID_KEY);
            }
        }

    }

}
