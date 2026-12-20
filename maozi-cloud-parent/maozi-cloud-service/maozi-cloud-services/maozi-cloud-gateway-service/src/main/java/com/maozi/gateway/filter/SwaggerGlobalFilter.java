package com.maozi.gateway.filter;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alibaba.fastjson.parser.Feature;
import com.maozi.common.constant.SymbolConstants;
import jakarta.annotation.Nonnull;
import org.reactivestreams.Publisher;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map.Entry;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Swagger/OpenAPI 文档聚合全局过滤器
 * <p>
 * 拦截以 {@code /v3/api-docs} 结尾的文档请求，改写下游返回的 OpenAPI JSON：
 * 将 {@code host} 指向网关地址、设置 {@code basePath} 为微服务路由前缀，
 * 并为全部 {@code paths} 补齐微服务前缀，使 Swagger UI 经网关正确调用各服务接口。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class SwaggerGlobalFilter implements GlobalFilter, Ordered {

    /** Swagger/OpenAPI 文档请求的路径后缀 */
    private static final String API_DOC_PATH = "/v3/api-docs";

    /** OpenAPI 文档 host 字段名 */
    private static final String HOST_KEY = "host";

    /** OpenAPI 文档 basePath 字段名 */
    private static final String BASE_PATH_KEY = "basePath";

    /** OpenAPI 文档 paths 字段名 */
    private static final String PATHS_KEY = "paths";

    /** 过滤器顺序：置于大多数默认过滤器之前 */
    private static final int FILTER_ORDER = -2;

    /** URL 路径分隔符切分模式（预编译） */
    private static final Pattern PATH_SPLIT_PATTERN = Pattern.compile(SymbolConstants.SLASH);

    /** 微服务标识在路径切分结果中的下标（下标 0 为前导斜杠产生的空串） */
    private static final int BASE_PATH_INDEX = 1;

    /** 带微服务前缀的文档路径切分后的最少分段数（/服务名/v3/api-docs） */
    private static final int MIN_PATH_SEGMENTS_WITH_PREFIX = 4;

    /**
     * 拦截带微服务前缀的 {@code /v3/api-docs} 请求，通过响应装饰器改写 OpenAPI JSON，其余请求直接放行
     *
     * @param exchange 服务端 Web 交换上下文
     * @param chain    网关过滤器链
     * @return 过滤器链执行结果
     */
    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {

        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().toString();

        // 非 Swagger API 文档请求直接放行
        if (!path.endsWith(API_DOC_PATH)) {
            return chain.filter(exchange);
        }

        // 从路径提取微服务标识（如 /user-service/v3/api-docs -> user-service），不带前缀时直接放行
        String[] pathSegments = PATH_SPLIT_PATTERN.split(path);
        if (pathSegments.length < MIN_PATH_SEGMENTS_WITH_PREFIX) {
            return chain.filter(exchange);
        }
        String basePath = pathSegments[BASE_PATH_INDEX];

        InetSocketAddress localAddress = request.getLocalAddress();
        String host = Objects.requireNonNull(localAddress).getHostString();
        int port = localAddress.getPort();

        ServerHttpResponse originalResponse = exchange.getResponse();

        // 通过响应装饰器拦截并改写 200 的 OpenAPI JSON 响应
        ServerHttpResponseDecorator decoratedResponse = new ServerHttpResponseDecorator(originalResponse) {
            /**
             * 拦截响应体写入：响应为 200 且为 Flux 时改写 OpenAPI JSON，否则原样透传
             *
             * @param body 响应体数据流
             * @return 写入完成的 Void Mono
             */
            @Override
            public Mono<Void> writeWith(@Nonnull Publisher<? extends DataBuffer> body) {

                if (Objects.equals(super.getStatusCode(), HttpStatus.OK) && body instanceof Flux<?>) {

                    Flux<DataBuffer> fluxBody = Flux.from(body);
                    return DataBufferUtils.join(fluxBody).flatMap(dataBuffer -> {

                        byte[] content = new byte[dataBuffer.readableByteCount()];
                        dataBuffer.read(content);
                        DataBufferUtils.release(dataBuffer);

                        // 改写后同步更新 Content-Length，避免客户端截断或等待超时
                        byte[] responseBytes = rewriteOpenApiDocument(content, host, port, basePath);
                        HttpHeaders headers = originalResponse.getHeaders();
                        headers.setContentLength(responseBytes.length);

                        DataBuffer buffer = super.bufferFactory().wrap(responseBytes);
                        return super.writeWith(Mono.just(buffer));

                    });
                }
                return super.writeWith(body);
            }

        };

        return chain.filter(exchange.mutate().response(decoratedResponse).build());

    }

    /**
     * 改写 OpenAPI 文档 JSON：设置网关 host、微服务 basePath，并为所有 paths 添加微服务前缀
     *
     * @param content 原始响应体字节数据
     * @param host 网关主机地址
     * @param port 网关端口
     * @param basePath 微服务路由前缀
     * @return 改写后文档的 UTF-8 字节数组
     */
    private byte[] rewriteOpenApiDocument(byte[] content, String host, int port, String basePath) {
        String response = new String(content, StandardCharsets.UTF_8);

        // 禁用 fastjson 特殊 key 检测，避免 OpenAPI 字段（如 $ref）被误解析
        JSONObject jsonObject = JSON.parseObject(response, Feature.DisableSpecialKeyDetect);
        if (Objects.isNull(jsonObject)) {
            return content;
        }

        // 文档缺少 paths 或类型不符时无需改写，原样透传
        Object pathsValue = jsonObject.get(PATHS_KEY);
        if (!(pathsValue instanceof JSONObject paths)) {
            return content;
        }

        jsonObject.put(HOST_KEY, host + SymbolConstants.COLON + port);

        String pathPrefix = SymbolConstants.SLASH + basePath;
        jsonObject.put(BASE_PATH_KEY, pathPrefix);

        // 为每个 API 路径补齐微服务前缀
        Set<Entry<String, Object>> entries = paths.entrySet();
        JSONObject pathJsonObject = new JSONObject((int) (entries.size() / 0.75F + 1.0F));
        for (Entry<String, Object> entry : entries) {
            pathJsonObject.put(pathPrefix + entry.getKey(), entry.getValue());
        }
        jsonObject.put(PATHS_KEY, pathJsonObject);

        // 统一按 UTF-8 编码，保证 Content-Length 与字节数一致
        return JSON.toJSONString(jsonObject).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 获取过滤器执行顺序（-2，置于大多数默认过滤器之前）
     *
     * @return 过滤器顺序值
     */
    @Override
    public int getOrder() {
        return FILTER_ORDER;
    }

}
