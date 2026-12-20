package com.maozi.mvc.config.rest;

import com.maozi.common.EnvironmentUtils;
import com.maozi.common.LogUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.context.CurrentUserInfoContext;
import com.maozi.common.context.SqlLogContext;
import com.maozi.common.dto.CurrentUserInfoDTO;
import com.maozi.common.enums.EnvironmentTypeEnum;
import com.maozi.common.enums.LogCommonTypeEnum;
import jakarta.annotation.Nonnull;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.lang.Nullable;
import org.springframework.util.Assert;
import org.springframework.web.client.RequestCallback;
import org.springframework.web.client.ResponseExtractor;
import org.springframework.web.client.RestClientException;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 自定义 LogRestTemplate
 * <p>
 * 扩展 Spring 的 {@link org.springframework.web.client.RestTemplate}，
 * 在 {@link #doExecute} 方法中集成请求日志记录、
 * SQL 日志收集和异常处理。所有 HTTP 请求（GET/POST/HEAD/EXCHANGE 等）
 * 最终均经由基类公开方法内部调用的 {@link #doExecute} 统一走增强后的流程。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
public class LogRestTemplate extends org.springframework.web.client.RestTemplate {

    /** 请求链路日志 Map 的初始容量 */
    private static final int LOG_MAP_INITIAL_CAPACITY = 16;

    /**
     * 执行 HTTP 请求的核心方法（增强版）
     * <p>
     * 在原始执行逻辑基础上添加了请求日志、响应日志、异常日志、
     * SQL 日志收集。
     * </p>
     *
     * @param url 请求 URL，不能为空
     * @param uriTemplate URI 模板（本实现未使用，仅为匹配父类方法签名）
     * @param method HTTP 方法，不能为空
     * @param requestCallback 请求回调，用于写入请求头和请求体，可为空
     * @param responseExtractor 响应提取器，用于反序列化响应体，可为空
     * @param <T> 响应数据类型
     * @return 响应提取器解析出的数据，未提供响应提取器时返回 null
     * @throws RestClientException RestClientException 原样上抛，
     *     其他异常记录日志后包装为 RestClientException 抛出
     */
    @Nullable
    @Override
    protected <T> T doExecute(@Nonnull URI url, @Nullable String uriTemplate, @Nullable HttpMethod method,
            @Nullable RequestCallback requestCallback, @Nullable ResponseExtractor<T> responseExtractor)
        throws RestClientException {

        // 标记请求是否发生异常，用于最终日志级别判断
        boolean error = false;

        // 捕获的异常引用，供 finally 中合并输出结构化日志与异常堆栈
        Throwable ex = null;

        // 使用有序 Map 收集请求全链路日志信息
        Map<String, String> logs = new LinkedHashMap<>(LOG_MAP_INITIAL_CAPACITY);

        // HTTP 请求与响应对象，用于 finally 中统一关闭
        ClientHttpRequest request = null;
        ClientHttpResponse response = null;
        try {

            // 校验 URL 和 HTTP 方法不能为空
            Assert.notNull(url, "URI is required");
            Assert.notNull(method, "HttpMethod is required");

            // 创建 HTTP 请求对象
            request = super.createRequest(url, method);

            // 记录请求类型、URI 和 HTTP 方法到日志
            logs.put(LogTagConstants.TYPE, LogCommonTypeEnum.REST_TEMPLATE.getDesc());
            logs.put(LogTagConstants.URL, request.getURI().toString());
            logs.put(LogTagConstants.METHOD, request.getMethod().toString());

            // 执行请求回调，设置请求头和请求体
            if (requestCallback != null) {
                requestCallback.doWithRequest(request);
            }

            // 执行 HTTP 请求并获取响应
            response = request.execute();

            // 处理响应状态码，错误状态码（4xx/5xx）时抛出异常
            super.handleResponse(url, method, response);

            // 使用响应提取器将响应体反序列化为目标类型
            T data = (responseExtractor != null ? responseExtractor.extractData(response) : null);

            // 记录响应状态码和响应数据到日志
            logs.put(LogTagConstants.CODE, Integer.toString(response.getStatusCode().value()));
            if (ObjectUtils.isNotNull(data)) {
                logs.put(LogTagConstants.DATA, data.toString());
            }

            // 非生产环境才记录请求参数，避免生产环境敏感信息写入日志；
            // 辅助日志读取失败不得影响已经成功的业务请求结果，单独隔离
            if (EnvironmentUtils.notEnvironment(EnvironmentTypeEnum.PROD)) {
                try {
                    appendRequestParamLog(request, logs);
                } catch (Exception e) {
                    log.warn("Read request param for log failed", e);
                }
            }

            return data;

        } catch (Exception e) {

            // 标记为异常状态，并暂存异常引用
            // （堆栈在 finally 中随结构化日志合并输出，避免重复打印）
            error = true;
            ex = e;

            // 记录异常相关的用户与请求参数到日志
            fillErrorLog(request, logs, ex);

            // RestClientException 原样上抛，其他异常包装为 RestClientException
            throw ex instanceof RestClientException restClientException ? restClientException
                    : new RestClientException(ex.getMessage(), ex);

        } catch (Error e) {

            // Error 同样记录链路日志后原样上抛，避免 finally 中因无返回结果被误记为成功
            error = true;
            ex = e;

            // 记录异常相关的用户与请求参数到日志
            fillErrorLog(request, logs, ex);

            throw e;

        } finally {

            // 关闭响应、收集 SQL 日志并输出完整的请求链路日志
            outputFinallyLog(response, logs, error, ex);

        }

    }

    /**
     * 关闭响应并输出请求链路日志
     * <p>
     * 确保响应流被关闭防止资源泄漏，收集本次请求链路中累积的 SQL 日志，
     * 并根据是否有异常以对应级别输出完整日志
     * （异常时结构化字段与异常堆栈合并为一条日志，避免重复打印）。
     * </p>
     *
     * @param response HTTP 响应对象，可能为 null（请求执行前即失败）
     * @param logs 请求链路日志收集 Map
     * @param error 是否发生异常，决定最终日志级别
     * @param ex 捕获的异常引用，无异常时为 null
     */
    private void outputFinallyLog(ClientHttpResponse response, Map<String, String> logs, boolean error, Throwable ex) {

        // 确保响应流被关闭，防止资源泄漏；关闭失败不向外抛出，避免覆盖 try 块中的原始异常并跳过后续日志输出
        if (response != null) {
            try {
                response.close();
            } catch (Exception e) {
                log.warn("Close response failed", e);
            }
        }

        // 日志输出异常不得覆盖原始业务异常，单独隔离降级记录
        try {

            // 收集本次请求链路中累积的 SQL 日志
            StringBuilder sqlLog = SqlLogContext.CONTEXT.get();
            if (ObjectUtils.isNotNull(sqlLog)) {
                logs.put(LogTagConstants.SQL, sqlLog.toString());
            }

            // 根据是否有异常，以对应日志级别输出完整的请求日志
            LogUtils.log(log, error, logs, ex);

        } catch (Exception logEx) {
            log.warn("Output rest template log failed", logEx);
        }

    }

    /**
     * 追加请求参数日志
     * <p>
     * 从缓冲型请求输出流中读取请求参数内容并写入日志，
     * 仅供非生产环境或异常时的请求链路日志使用。
     * </p>
     *
     * @param request HTTP 请求对象
     * @param logs 请求链路日志收集 Map
     * @throws IOException 获取请求体输出流失败时抛出
     * @throws IllegalStateException 请求体不是缓冲型输出流、无法读取时抛出
     */
    private void appendRequestParamLog(ClientHttpRequest request, Map<String, String> logs) throws IOException {
        OutputStream body = request.getBody();
        // 流式请求实现（如非缓冲请求工厂）的请求体不是 ByteArrayOutputStream，直接强转会抛 ClassCastException
        if (!(body instanceof ByteArrayOutputStream byteArrayOutputStream)) {
            String bodyType = ObjectUtils.isNull(body) ? "null" : body.getClass().getName();
            throw new IllegalStateException(
                    "Request body is not buffered and cannot be read for logging: " + bodyType);
        }
        logs.put(LogTagConstants.PARAM, byteArrayOutputStream.toString(StandardCharsets.UTF_8));
    }

    /**
     * 记录异常上下文日志
     * <p>
     * 将异常发生时的当前用户标识与请求参数写入日志；
     * 辅助读取请求参数失败不覆盖原始异常，追加为被抑制异常保留原因链。
     * </p>
     *
     * @param request HTTP 请求对象，可能为 null（请求创建前即失败）
     * @param logs 请求链路日志收集 Map
     * @param ex 原始异常引用
     */
    private void fillErrorLog(ClientHttpRequest request, Map<String, String> logs, Throwable ex) {

        // 记录异常相关的用户标识
        Long userId = CurrentUserInfoContext.CONTEXT.get(CurrentUserInfoDTO::getUserId);
        if (ObjectUtils.isNotNull(userId)) {
            logs.put(LogTagConstants.ERROR_USER, userId.toString());
        }

        // 记录请求参数，读取失败时追加为被抑制异常，不覆盖原始异常
        if (ObjectUtils.isNotNull(request)) {
            try {
                appendRequestParamLog(request, logs);
            } catch (Exception exc) {
                ex.addSuppressed(exc);
            }
        }

    }

}
