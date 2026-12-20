package com.maozi.mvc.config.rest;

import jakarta.annotation.Nonnull;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.web.client.DefaultResponseErrorHandler;

import java.io.IOException;

/**
 * LogRestTemplate 构建器
 * <p>
 * 通过 {@link org.springframework.boot.web.client.RestTemplateBuilder} 构建全局共用的
 * 自定义 {@link LogRestTemplate} 实例（doExecute 中集成请求链路日志，
 * 详见其类注释），并自定义错误处理器：当响应状态码为 400 时不抛出异常，
 * 交由调用方自行处理响应内容，其余错误状态码仍按 Spring 默认行为处理。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public final class LogRestTemplateBuilder {

    /** 私有构造器，防止工具类被实例化 */
    private LogRestTemplateBuilder() {}

    /**
     * 构建带链路日志增强与 400 容错错误处理器的 LogRestTemplate
     *
     * @param restTemplateBuilder Spring Boot 提供的 RestTemplate 构建器，用于生成基础实例
     * @return 设置了自定义错误处理器的 LogRestTemplate 实例
     */
    public static LogRestTemplate buildRestTemplate(
            org.springframework.boot.web.client.RestTemplateBuilder restTemplateBuilder) {
        LogRestTemplate restTemplate = restTemplateBuilder.build(LogRestTemplate.class);
        restTemplate.setErrorHandler(new DefaultResponseErrorHandler() {

            /**
             * 重写错误处理逻辑，400 状态码不抛出异常
             *
             * @param response HTTP 客户端响应
             * @throws IOException 读取响应体失败时抛出
             */
            @Override
            public void handleError(@Nonnull ClientHttpResponse response) throws IOException {
                if (response.getStatusCode().value() != HttpStatus.BAD_REQUEST.value()) {
                    super.handleError(response);
                }
            }
        });
        return restTemplate;
    }

}
