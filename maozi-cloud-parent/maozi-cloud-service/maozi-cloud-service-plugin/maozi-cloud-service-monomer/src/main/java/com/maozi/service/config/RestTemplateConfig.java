package com.maozi.service.config;

import com.maozi.mvc.config.rest.RestTemplate;
import com.maozi.mvc.config.rest.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 单体模式 RestTemplate HTTP 客户端配置
 * <p>
 * 通过 {@link RestTemplateBuilder} 构建全局 {@link RestTemplate}（带链路日志增强，400 响应不抛异常）。
 * 与分布式版本不同，本配置不接入 Sentinel 流量防护。
 * </p>
 *
 * @author pengjinlong
 * @date 2026/10/12
 */
@Configuration
public class RestTemplateConfig {

    /**
     * 构建全局共用的 RestTemplate
     *
     * @param restTemplateBuilder Spring Boot RestTemplate 构建器
     * @return RestTemplate 实例
     */
    @Bean
    public RestTemplate restTemplate(org.springframework.boot.web.client.RestTemplateBuilder restTemplateBuilder) {
        return RestTemplateBuilder.buildRestTemplate(restTemplateBuilder);
    }

}
