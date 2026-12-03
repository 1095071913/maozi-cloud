package com.maozi.opentelemetry.sampler.handle.filter.impl;

import com.maozi.opentelemetry.sampler.handle.filter.BaseFilterHandle;
import io.opentelemetry.api.common.AttributeType;
import io.opentelemetry.api.common.Attributes;
import io.opentelemetry.api.internal.InternalAttributeKeyImpl;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Redis Span 过滤器，按 {@code db.statement} 丢弃保活与认证等噪声指令
 *
 * @author pengjinlong
 * @date 2026/07/04
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RedisFilterHandle extends BaseFilterHandle {

    /** 来源标识，匹配 Span 属性 {@code db.system} */
    private final List<String> names = List.of("redis");

    /** 需要排除的 Redis 指令集合（连接保活、认证等指令；Set 类型保证热路径 O(1) 查找） */
    private static final Set<String> EXCLUDED_STATEMENT = Set.of(
            "PING",
            "AUTH ?",
            "INFO server",
            "HELLO 3 AUTH ? ?"
    );

    /**
     * 校验 {@code db.system} 为 redis 后，比对 {@code db.statement} 是否命中排除指令
     *
     * @param attributes Span 携带的属性集合
     * @return {@code true} 命中排除指令应丢弃；{@code false} 保留
     */
    @Override
    public Boolean filter(Attributes attributes) {

        // 读取 db.system 来源标识，非 redis 来源不过滤
        String type = attributes.get(InternalAttributeKeyImpl.create(ATTR_DB_SYSTEM, AttributeType.STRING));
        if (Objects.isNull(type) || !getNames().contains(type)) {
            return false;
        }

        // 比对 db.statement 是否命中排除指令列表
        // （属性缺失时不过滤，避免不可变集合 contains(null) 抛 NPE）
        String statement = attributes.get(InternalAttributeKeyImpl.create(ATTR_DB_STATEMENT, AttributeType.STRING));
        if (Objects.isNull(statement)) {
            return false;
        }
        return EXCLUDED_STATEMENT.contains(statement);

    }

}
