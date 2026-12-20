package com.maozi.db.handler;

import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.type.TypeFactory;
import com.maozi.common.JacksonUtils;

import java.lang.reflect.Field;

/**
 * 通用 JSON 字段处理器
 * <p>
 * 继承 MyBatis-Plus {@link com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler}，
 * 复用全局 {@link JacksonUtils#getObjectMapper()} 并通过反射解析字段泛型，支持普通对象、
 * List、Map 等类型与数据库 JSON 列的双向转换；需配合字段 {@code @TableField(typeHandler = JacksonTypeHandler.class)}
 * 及实体类 {@code @TableName(autoResultMap = true)} 使用。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class JacksonTypeHandler extends com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler {

    /**
     * 仅类型构造（MyBatis 原生实例化路径；MyBatis-Plus autoResultMap 缺少 Field 信息时回退使用）
     *
     * @param type 字段类型
     */
    public JacksonTypeHandler(Class<?> type) {
        super(type);
    }

    /**
     * 类型 + Field 构造（MyBatis-Plus autoResultMap 优先使用此构造，以获取完整泛型信息）
     *
     * @param type  字段类型
     * @param field 字段反射对象（用于解析泛型类型）
     */
    public JacksonTypeHandler(Class<?> type, Field field) {
        super(type, field);
    }

    /**
     * 将 JSON 字符串解析为 Java 对象
     * <p>
     * 通过 {@link #getFieldType()} 获取字段完整泛型类型（如 {@code List<Long>}）进行精确反序列化。
     * </p>
     *
     * @param json JSON 字符串
     * @return Java 对象
     * @throws IllegalStateException JSON 反序列化失败时抛出
     */
    @Override
    public Object parse(String json) {
        // 复用全局 ObjectMapper，按字段完整泛型构造目标 JavaType
        ObjectMapper objectMapper = JacksonUtils.getObjectMapper();
        TypeFactory typeFactory = objectMapper.getTypeFactory();
        JavaType javaType = typeFactory.constructType(super.getFieldType());

        try {
            return objectMapper.readValue(json, javaType);
        } catch (JacksonException e) {
            throw new IllegalStateException("反序列化 JSON 到 " + javaType + " 失败", e);
        }
    }

    /**
     * 将 Java 对象序列化为 JSON 字符串
     *
     * @param obj Java 对象
     * @return JSON 字符串
     * @throws IllegalStateException JSON 序列化失败时抛出
     */
    @Override
    public String toJson(Object obj) {
        try {
            return JacksonUtils.getObjectMapper().writeValueAsString(obj);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("序列化对象为 JSON 失败", e);
        }
    }

}
