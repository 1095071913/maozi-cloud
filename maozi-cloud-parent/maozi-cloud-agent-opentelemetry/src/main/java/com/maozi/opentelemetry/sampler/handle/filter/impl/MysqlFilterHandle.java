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
 * MySQL Span 过滤器，按 {@code db.statement} 丢弃连接探活、锁检测及元数据查询等噪声 SQL
 *
 * @author pengjinlong
 * @date 2026/07/04
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class MysqlFilterHandle extends BaseFilterHandle {

    /** 来源标识，匹配 Span 属性 {@code db.system} */
    private final List<String> names = List.of("mysql");

    /** 需要排除的 SQL 语句集合（连接探活、版本查询、锁检测等框架内部维护 SQL；Set 类型保证热路径 O(1) 查找） */
    private static final Set<String> EXCLUDED_STATEMENT = Set.of(

            "SELECT ?",
            "SELECT version()",
            "SELECT DATABASE()",
            "SELECT GET_LOCK(?,?)",
            "SELECT RELEASE_LOCK(?)",

            "SELECT @@sql_safe_updates",
            "SELECT @@foreign_key_checks",
            "SELECT @@GLOBAL.ENFORCE_GTID_CONSISTENCY",

            "SELECT SUBSTRING_INDEX(USER(),?,?)",
            "SET foreign_key_checks=?, sql_safe_updates=?",
            "SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = ?",
            "SELECT COUNT(?) FROM information_schema.schemata WHERE schema_name=? LIMIT ?",
            "select VARIABLE_VALUE from performance_schema.global_variables where variable_name = ?",
            "SELECT variable_name FROM performance_schema.user_variables_by_thread WHERE variable_value IS NOT NULL"

    );

    /**
     * 校验 {@code db.system} 为 mysql 后，比对 {@code db.statement} 是否命中排除语句
     *
     * @param attributes Span 携带的属性集合
     * @return {@code true} 命中排除语句应丢弃；{@code false} 保留
     */
    @Override
    public Boolean filter(Attributes attributes) {

        // 读取 db.system 来源标识，非 mysql 来源不过滤
        String type = attributes.get(InternalAttributeKeyImpl.create(ATTR_DB_SYSTEM, AttributeType.STRING));
        if (Objects.isNull(type) || !getNames().contains(type)) {
            return false;
        }

        // 比对 db.statement 是否命中排除语句列表
        // （属性缺失时不过滤，避免不可变集合 contains(null) 抛 NPE）
        String statement = attributes.get(InternalAttributeKeyImpl.create(ATTR_DB_STATEMENT, AttributeType.STRING));
        if (Objects.isNull(statement)) {
            return false;
        }
        return EXCLUDED_STATEMENT.contains(statement);

    }

}
