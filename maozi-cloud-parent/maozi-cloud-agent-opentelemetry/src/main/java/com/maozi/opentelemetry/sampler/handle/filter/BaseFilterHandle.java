package com.maozi.opentelemetry.sampler.handle.filter;

import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.common.Attributes;

import java.util.List;

/**
 * Span 属性过滤器抽象基类，定义按 {@link Attributes} 判断是否丢弃 Span 的统一契约
 *
 * @author pengjinlong
 * @date 2026/07/04
 */
public abstract class BaseFilterHandle {

    /** Span 属性键：数据库来源类型（如 mysql、redis） */
    protected static final AttributeKey<String> DB_SYSTEM_KEY = AttributeKey.stringKey("db.system");

    /** Span 属性键：数据库执行语句 */
    protected static final AttributeKey<String> DB_STATEMENT_KEY = AttributeKey.stringKey("db.statement");

    /**
     * 获取过滤器匹配的标识列表（数据库来源标识或需排除的 URL 路径模式）
     * <p>
     * 实现类应返回只读或不可变的非空列表。
     * </p>
     *
     * @return 匹配标识列表
     */
    public abstract List<String> getNames();

    /**
     * 根据 Span 属性判断该 Span 是否需要过滤丢弃
     * <p>
     * 该方法在采样热路径调用，实现类需对缺失的属性值做空保护，仅命中明确规则时返回 {@code true}。
     * </p>
     *
     * @param attributes Span 携带的属性集合
     * @return {@code true} 命中过滤规则应丢弃；{@code false} 保留
     */
    public abstract boolean filter(Attributes attributes);

}
