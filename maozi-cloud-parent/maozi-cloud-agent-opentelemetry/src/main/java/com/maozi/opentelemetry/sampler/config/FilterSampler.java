package com.maozi.opentelemetry.sampler.config;

import com.maozi.opentelemetry.sampler.enums.FilterTypeEnum;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.context.Context;
import io.opentelemetry.sdk.trace.data.LinkData;
import io.opentelemetry.sdk.trace.samplers.Sampler;
import io.opentelemetry.sdk.trace.samplers.SamplingDecision;
import io.opentelemetry.sdk.trace.samplers.SamplingResult;

import java.util.List;
import java.util.Objects;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * 自定义链路追踪采样器，按线程、Span 名称及属性规则过滤噪声 Span，未命中或异常时默认放行采样
 *
 * @author pengjinlong
 * @date 2026/07/04
 */
public class FilterSampler implements Sampler {

    /** JUL 日志器（javaagent 独立类加载环境使用 JUL 避免与宿主 SLF4J 冲突） */
    private static final Logger LOGGER = Logger.getLogger(FilterSampler.class.getName());

    /** 主线程名称：启动阶段的 Span 直接丢弃，避免应用启动过程产生噪声 */
    private static final String MAIN_THREAD_NAME = "main";

    /** 需要直接丢弃的 Span 名称列表（如 Nacos 心跳） */
    private static final List<String> EXCLUDED_TARGETS = List.of("NacosDiscoveryHeartBeatPublisher$$Lambda.run");

    /** 缓存全部过滤器枚举项，避免热路径上重复调用 Enum.values() 克隆数组 */
    private static final FilterTypeEnum[] FILTER_TYPES = FilterTypeEnum.values();

    /**
     * 返回采样器名称，与 SPI 提供者注册名一致
     *
     * @return 采样器注册名称
     */
    @Override
    public String getDescription() {
        return FilterSamplerProvider.PROVIDER_NAME;
    }

    /**
     * 采样决策：按规则过滤噪声 Span，未命中过滤规则或过滤异常时放行采样
     *
     * @param parentContext 父上下文
     * @param traceId 链路追踪 ID
     * @param name Span 名称
     * @param spanKind Span 类型
     * @param attributes Span 携带的属性集合
     * @param parentLinks 父链路列表
     * @return 采样结果（DROP 或 RECORD_AND_SAMPLE）
     */
    @Override
    public SamplingResult shouldSample(Context parentContext, String traceId, String name, SpanKind spanKind,
            Attributes attributes, List<LinkData> parentLinks) {

        // 属性集合空保护：预检查规避空指针，避免依赖运行时异常兜底分支
        if (Objects.isNull(attributes)) {
            return SamplingResult.create(SamplingDecision.RECORD_AND_SAMPLE);
        }

        try {

            // 启动阶段（main 线程）的 Span 直接丢弃，避免上报噪声
            if (MAIN_THREAD_NAME.equals(Thread.currentThread().getName())) {
                return SamplingResult.create(SamplingDecision.DROP);
            }

            // Span 名称命中排除名单（如 Nacos 心跳），直接丢弃
            if (EXCLUDED_TARGETS.contains(name)) {
                return SamplingResult.create(SamplingDecision.DROP);
            }

            // 按 Span 属性逐类型过滤噪声请求
            if (!attributes.isEmpty()) {
                for (FilterTypeEnum type : FILTER_TYPES) {

                    // 任一过滤器命中即丢弃该 Span
                    if (type.getHandle().filter(attributes)) {
                        return SamplingResult.create(SamplingDecision.DROP);
                    }

                }
            }

            // 未命中任何过滤规则，放行采样
            return SamplingResult.create(SamplingDecision.RECORD_AND_SAMPLE);

        } catch (Exception e) {

            // 过滤异常时记录日志并放行采样，使用 Supplier 延迟拼接消息
            LOGGER.log(Level.WARNING, e, () -> "Span filter error, fallback to sample. spanName=" + name);

            return SamplingResult.create(SamplingDecision.RECORD_AND_SAMPLE);

        }

    }

}
