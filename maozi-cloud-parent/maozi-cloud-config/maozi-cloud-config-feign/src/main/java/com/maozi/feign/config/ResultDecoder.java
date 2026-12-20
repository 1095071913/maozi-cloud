package com.maozi.feign.config;

import com.maozi.common.CollectionUtils;
import com.maozi.common.JacksonUtils;
import com.maozi.common.ObjectUtils;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.result.AbstractBaseResult;
import com.maozi.common.result.success.SuccessResult;
import feign.FeignException;
import feign.Response;
import feign.codec.DecodeException;
import feign.codec.Decoder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectFactory;
import org.springframework.boot.autoconfigure.http.HttpMessageConverters;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpMessageConverterExtractor;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Feign 结果解码器
 * <p>
 * 自定义 Feign 响应解码逻辑，将远程调用的响应体反序列化为统一结果对象：
 * 返回类型包含 {@link AbstractBaseResult} 时封装为 {@link SuccessResult}，
 * 否则反序列化为其首个泛型参数类型；内置 Feign 响应到 Spring {@link ClientHttpResponse} 的适配器。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
@RequiredArgsConstructor
public class ResultDecoder implements Decoder {

    /** HTTP 消息转换器工厂 */
    private final ObjectFactory<HttpMessageConverters> messageConverters;

    /**
     * 解码 Feign 响应
     * <p>
     * 要求目标返回类型为参数化类型（如 {@code Result<T>}），取其首个泛型参数提取响应体，
     * 非参数化类型或响应体非 JSON 对象时抛出 {@link DecodeException}。
     * </p>
     *
     * @param response Feign 响应对象
     * @param type 目标返回类型（须为参数化类型）
     * @return 反序列化后的对象；返回类型包含 {@link AbstractBaseResult} 时封装为 {@link SuccessResult}
     * @throws IOException 读取响应体发生 IO 异常时抛出
     * @throws DecodeException 返回类型非参数化类型或响应体非 JSON 对象时抛出
     * @throws FeignException Feign 解码异常
     */
    @Override
    public Object decode(Response response, Type type) throws IOException, FeignException {

        // 非参数化类型无法定位数据泛型，先做 instanceof 预检查
        // 抛出明确异常而非 ClassCastException
        if (!(type instanceof ParameterizedType parameterizedType)) {
            throw new DecodeException(response.status(),
                    "Feign 返回类型必须为参数化类型: " + type.getTypeName(), response.request());
        }

        // 取目标返回类型的第一个泛型参数作为实际数据类型（如 Result<User> 中的 User）
        Type dataType = parameterizedType.getActualTypeArguments()[0];

        // 基于 Spring 消息转换器构建提取器，
        // 借助 FeignResponseAdapter 将 Feign 响应适配为 ClientHttpResponse
        HttpMessageConverterExtractor<?> extractor = new HttpMessageConverterExtractor<>(dataType,
                this.messageConverters.getObject().getConverters());

        // 提取响应体并解析为 Map 结构，供后续按目标类型二次转换；
        // 适配器实现了 Closeable，用完即关，避免响应体资源泄漏
        Map<?, ?> extractData;
        try (FeignResponseAdapter responseAdapter = new FeignResponseAdapter(response)) {
            Object extracted = extractor.extractData(responseAdapter);

            // 直接强转在消息转换器返回非 Map 类型时会抛 ClassCastException，先做类型判断
            if (!(extracted instanceof LinkedHashMap<?, ?> linkedHashMap)) {
                String actualType = ObjectUtils.isNull(extracted) ? "empty" : extracted.getClass().getName();
                throw new DecodeException(response.status(),
                        "Feign 响应体不是 JSON 对象: " + actualType, response.request());
            }

            extractData = linkedHashMap;
        }

        // 返回类型包含 AbstractBaseResult 时封装为 SuccessResult，否则按实际数据类型转换
        return type.getTypeName().contains(AbstractBaseResult.class.getName())
                ? JacksonUtils.mapToObject(extractData, SuccessResult.class)
                : JacksonUtils.mapToObject(extractData, dataType);

    }

    /**
     * Feign 响应到 Spring ClientHttpResponse 的适配器
     *
     * @author maozi
     * @date 2026/11/08
     */
    @Slf4j
    public static final class FeignResponseAdapter implements ClientHttpResponse {

        /** Feign 原始响应 */
        private final Response response;

        /**
         * 构造适配器
         *
         * @param response Feign 响应对象
         */
        private FeignResponseAdapter(Response response) {
            this.response = response;
        }

        /**
         * 获取 HTTP 状态码枚举
         *
         * @return Feign 响应状态码对应的 HttpStatus
         * @throws IOException 接口声明异常，本实现不会抛出
         */
        @NonNull
        @Override
        public HttpStatus getStatusCode() throws IOException {
            return HttpStatus.valueOf(this.response.status());
        }

        /**
         * 获取状态描述
         *
         * @return Feign 响应的状态描述文本（HTTP/2 等场景 reason 可能为 null，兜底返回空串满足 @NonNull 契约）
         * @throws IOException 接口声明异常，本实现不会抛出
         */
        @NonNull
        @Override
        public String getStatusText() throws IOException {
            return Objects.requireNonNullElse(this.response.reason(), SymbolConstants.EMPTY);
        }

        /**
         * 关闭响应体
         */
        @Override
        public void close() {

            // 无响应体时 body 为 null，无需关闭
            Response.Body body = this.response.body();
            if (ObjectUtils.isNull(body)) {
                return;
            }

            try {
                body.close();
            } catch (IOException ex) {
                // 关闭失败不影响主流程；按日志级别开关判断后再输出 debug 日志
                if (log.isDebugEnabled()) {
                    log.debug("Close feign response body failed", ex);
                }
            }

        }

        /**
         * 获取响应体输入流
         *
         * @return Feign 响应体对应的输入流（无响应体时返回空输入流）
         * @throws IOException 打开响应体流失败时抛出
         */
        @NonNull
        @Override
        public InputStream getBody() throws IOException {
            // 无响应体（如 204）时 body 为 null，返回空流避免解引用抛 NPE
            Response.Body body = this.response.body();
            return ObjectUtils.isNull(body) ? InputStream.nullInputStream() : body.asInputStream();
        }

        /**
         * 获取响应头
         *
         * @return 转换为 Spring HttpHeaders 的响应头
         */
        @NonNull
        @Override
        public HttpHeaders getHeaders() {
            return getHttpHeaders(this.response.headers());
        }

    }

    /**
     * 将 Feign 响应头转换为 Spring HttpHeaders
     *
     * @param headers Feign 响应头映射
     * @return Spring HttpHeaders 对象
     */
    private static HttpHeaders getHttpHeaders(Map<String, Collection<String>> headers) {
        HttpHeaders httpHeaders = new HttpHeaders();
        // 逐项复制 Feign 响应头到 Spring HttpHeaders
        for (Map.Entry<String, Collection<String>> entry : headers.entrySet()) {
            httpHeaders.put(entry.getKey(), CollectionUtils.newArrayList(entry.getValue()));
        }
        return httpHeaders;
    }

}
