package com.maozi.common;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JavaType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.deser.std.StringDeserializer;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.ser.std.ToStringSerializer;
import com.fasterxml.jackson.databind.type.TypeFactory;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

import java.io.IOException;
import java.lang.reflect.Type;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TimeZone;

/**
 * Jackson JSON 工具类
 * <p>
 * 封装 Jackson {@link ObjectMapper} 的常用操作，包括 JSON 序列化/反序列化、
 * 对象与 Map 的互转等。全局配置了 Long 转字符串（防止前端精度丢失）、
 * 空字符串转 null、Java 8 日期时间支持等特性。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
public final class JacksonUtils {

    /** 日期时间序列化/反序列化格式（含毫秒） */
    private static final String DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss.SSS";

    /** 预编译的 LocalDateTime 格式化器（线程安全，全局复用） */
    private static final DateTimeFormatter DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern(DATE_TIME_PATTERN);

    /** 东八区时区 ID */
    private static final String TIME_ZONE_GMT_8 = "GMT+8";

    /** 全局 ObjectMapper 实例 */
    private static final ObjectMapper OBJECT_MAPPER;

    static {
        OBJECT_MAPPER = initObjectMapperConfig();
    }

    /** 私有构造器，防止工具类被实例化 */
    private JacksonUtils() {}

    /**
     * 获取全局共享的 ObjectMapper 实例
     *
     * @return 初始化配置完成后的全局 ObjectMapper
     */
    public static ObjectMapper getObjectMapper() {
        return OBJECT_MAPPER;
    }

    /**
     * 使用默认 ObjectMapper 初始化配置
     *
     * @return 配置好的 ObjectMapper
     */
    public static ObjectMapper initObjectMapperConfig() {
        return initObjectMapperConfig(new ObjectMapper());
    }

    /**
     * 初始化 ObjectMapper 配置（非空序列化、东八区时区、Long 转字符串、
     * 空字符串转 null、Java 8 日期时间支持等）
     *
     * @param objectMapper 待配置的 ObjectMapper 实例
     * @return 配置好的 ObjectMapper，传入为空时返回 null
     */
    public static ObjectMapper initObjectMapperConfig(ObjectMapper objectMapper) {

        if (Objects.isNull(objectMapper)) {
            return null;
        }

        objectMapper.setSerializationInclusion(JsonInclude.Include.NON_NULL);

        objectMapper.setTimeZone(TimeZone.getTimeZone(TIME_ZONE_GMT_8));
        // java.util.Date 的序列化/反序列化日期格式
        objectMapper.setDateFormat(new java.text.SimpleDateFormat(DATE_TIME_PATTERN));
        objectMapper.configure(JsonParser.Feature.ALLOW_COMMENTS, true);
        objectMapper.configure(SerializationFeature.FAIL_ON_EMPTY_BEANS, false);
        objectMapper.configure(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS, false);
        objectMapper.configure(SerializationFeature.WRITE_ENUMS_USING_TO_STRING, true);
        objectMapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        objectMapper.configure(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL, true);
        objectMapper.configure(DeserializationFeature.ACCEPT_EMPTY_STRING_AS_NULL_OBJECT, true);

        SimpleModule module = new SimpleModule();
        // Long 序列化为字符串，防止前端精度丢失
        module.addSerializer(Long.class, ToStringSerializer.instance);
        module.addSerializer(Long.TYPE, ToStringSerializer.instance);
        // 空字符串反序列化为 null
        module.addDeserializer(String.class, new StdDeserializer<>(String.class) {

            /**
             * 反序列化字符串，并将空字符串转为 null
             *
             * @param jsonParser JSON 解析器
             * @param deserializationContext 反序列化上下文
             * @return 反序列化后的字符串，为空字符串时返回 null
             * @throws IOException 解析 JSON 流失败时抛出
             */
            @Override
            public String deserialize(JsonParser jsonParser,
                    DeserializationContext deserializationContext) throws IOException {
                String result = StringDeserializer.instance.deserialize(jsonParser, deserializationContext);
                if (StringUtils.isEmpty(result)) {
                    return null;
                }
                return result;
            }
        });

        // LocalDateTime 自定义序列化/反序列化（yyyy-MM-dd HH:mm:ss.SSS，不含 T）
        module.addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(DATE_TIME_FORMATTER));
        module.addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(DATE_TIME_FORMATTER));

        // 注册 JavaTimeModule，支持 Java 8 日期时间类型
        objectMapper.registerModule(new JavaTimeModule());
        // 自定义 SimpleModule 最后注册，确保 LocalDateTime 使用自定义格式而非 ISO-8601（带 T）
        objectMapper.registerModule(module);

        return objectMapper;

    }

    /**
     * 将对象序列化为 JSON 字符串
     *
     * @param data Java 对象
     * @return JSON 字符串，异常时返回 null
     */
    public static String objectToJson(Object data) {

        try {
            return OBJECT_MAPPER.writeValueAsString(data);
        } catch (JsonProcessingException e) {
            log.error(e.getLocalizedMessage(), e);
            return null;
        }

    }

    /**
     * 将 JSON 字符串反序列化为 Java 对象
     *
     * @param jsonString JSON 字符串
     * @param type 目标类型
     * @param <T> 目标类型泛型
     * @return Java 对象，入参为空白或异常时返回 null
     */
    public static <T> T jsonToObject(String jsonString, Class<T> type) {

        // readValue(null,...) 抛 IllegalArgumentException 而非 JsonProcessingException，前置判空保证契约
        if (StringUtils.isBlank(jsonString)) {
            return null;
        }

        try {
            return OBJECT_MAPPER.readValue(jsonString, type);
        } catch (JsonProcessingException e) {
            log.error(e.getLocalizedMessage(), e);
            return null;
        }

    }

    /**
     * 将 JSON 字符串反序列化为 List
     *
     * @param json JSON 字符串
     * @param <T> 列表元素类型
     * @return List 对象，入参为空白或异常时返回空列表
     */
    public static <T> List<T> jsonToList(String json) {

        // 空白字符串直接返回空列表，避免 readValue 抛异常并记录错误日志
        if (StringUtils.isBlank(json)) {
            return Collections.emptyList();
        }

        TypeReference<List<T>> typeReference = new TypeReference<>() {};

        try {
            return OBJECT_MAPPER.readValue(json, typeReference);
        } catch (Exception e) {
            log.error("json deserialize failed, json={}", json, e);
            return Collections.emptyList();
        }

    }

    /**
     * 将 JSON 字符串反序列化为 Map
     *
     * @param json JSON 字符串
     * @param <T> Map 值类型
     * @return Map 对象，入参为空白或异常时返回空 Map
     */
    public static <T> Map<String, T> jsonToMap(String json) {

        // 空白字符串直接返回空 Map，避免 readValue 抛异常并记录错误日志
        if (StringUtils.isBlank(json)) {
            return Collections.emptyMap();
        }

        TypeReference<Map<String, T>> typeReference = new TypeReference<>() {};

        try {
            return OBJECT_MAPPER.readValue(json, typeReference);
        } catch (Exception e) {
            log.error(e.getLocalizedMessage(), e);
            return Collections.emptyMap();
        }

    }

    /**
     * 将 Java 对象转换为 Map
     *
     * @param data Java 对象
     * @param <T> Map 值类型
     * @return Map 对象，入参为 null 时返回 null，异常时返回空 Map
     */
    public static <T> Map<String, T> objectToMap(Object data) {

        TypeReference<Map<String, T>> typeReference = new TypeReference<>() {};

        try {
            return OBJECT_MAPPER.convertValue(data, typeReference);
        } catch (Exception e) {
            log.error(e.getLocalizedMessage(), e);
            return Collections.emptyMap();
        }

    }

    /**
     * 将 Map 转换为 Java 对象
     *
     * @param data Map 数据
     * @param type 目标类型
     * @param <T> 目标类型泛型
     * @return Java 对象，入参为 null 或异常时返回 null
     */
    public static <T> T mapToObject(Map<?, ?> data, Class<T> type) {

        try {
            return OBJECT_MAPPER.convertValue(data, type);
        } catch (Exception e) {
            log.error(e.getLocalizedMessage(), e);
            return null;
        }

    }

    /**
     * 将 Map 转换为 Java 对象（支持泛型类型）
     *
     * @param data Map 数据
     * @param type 目标类型（含泛型信息）
     * @param <T> 目标类型泛型
     * @return Java 对象，入参为 null 或异常时返回 null
     */
    public static <T> T mapToObject(Map<?, ?> data, Type type) {

        JavaType constructType = TypeFactory.defaultInstance().constructType(type);

        try {
            return OBJECT_MAPPER.convertValue(data, constructType);
        } catch (Exception e) {
            log.error(e.getLocalizedMessage(), e);
            return null;
        }

    }

    /**
     * 将 Map 列表转换为对象列表
     *
     * @param data Map 列表
     * @param <T> 目标类型泛型
     * @return 对象列表，入参为 null 时返回 null，异常时返回空列表
     */
    public static <T> List<T> mapListToListObject(List<Map<String, Object>> data) {

        TypeReference<List<T>> typeReference = new TypeReference<>() {};

        try {
            return OBJECT_MAPPER.convertValue(data, typeReference);
        } catch (Exception e) {
            log.error(e.getLocalizedMessage(), e);
            return Collections.emptyList();
        }

    }

    /**
     * 将对象列表转换为 Map 列表
     *
     * @param data 对象列表
     * @return Map 列表，入参为 null 时返回 null，异常时返回空列表
     */
    public static List<Map<String, Object>> listObjectToMapList(List<?> data) {

        TypeReference<List<Map<String, Object>>> typeReference = new TypeReference<>() {};

        try {
            return OBJECT_MAPPER.convertValue(data, typeReference);
        } catch (Exception e) {
            log.error(e.getLocalizedMessage(), e);
            return Collections.emptyList();
        }

    }

}
