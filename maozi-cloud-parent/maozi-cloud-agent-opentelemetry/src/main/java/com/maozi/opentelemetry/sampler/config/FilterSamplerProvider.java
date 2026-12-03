package com.maozi.opentelemetry.sampler.config;

import com.google.auto.service.AutoService;
import io.opentelemetry.sdk.autoconfigure.spi.ConfigProperties;
import io.opentelemetry.sdk.autoconfigure.spi.traces.ConfigurableSamplerProvider;
import io.opentelemetry.sdk.trace.samplers.Sampler;

/**
 * 自定义采样器 SPI 提供者，将 {@link FilterSampler} 注册为可配置的 OpenTelemetry 采样器
 *
 * @author pengjinlong
 * @date 2026/07/04
 */
@AutoService(ConfigurableSamplerProvider.class)
public class FilterSamplerProvider implements ConfigurableSamplerProvider {

    /** 采样器在 SPI 体系中的注册名称 */
    public static final String PROVIDER_NAME = "FilterSamplerProvider";

    /**
     * 创建自定义采样器实例
     *
     * @param configProperties OpenTelemetry 配置属性
     * @return {@link FilterSampler} 实例
     */
    @Override
    public Sampler createSampler(ConfigProperties configProperties) {
        return new FilterSampler();
    }

    /**
     * 返回采样器注册名称，供 {@code otel.traces.sampler} 配置项选用
     *
     * @return 采样器注册名称
     */
    @Override
    public String getName() {
        return PROVIDER_NAME;
    }

}
