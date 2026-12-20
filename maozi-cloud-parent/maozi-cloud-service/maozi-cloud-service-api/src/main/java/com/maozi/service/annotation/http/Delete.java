package com.maozi.service.annotation.http;

import com.maozi.common.constant.SymbolConstants;
import com.maozi.service.constant.HttpMappingAnnotationConstants;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.core.annotation.AliasFor;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * DELETE 请求映射注解
 * <p>
 * 组合了 {@link RequestMapping}（DELETE 方法）和 {@link Operation}（Swagger 文档）注解，
 * 简化 DELETE 接口的定义。通过 {@code description} 属性同时配置接口描述和 Swagger 摘要。
 * </p>
 *
 * @author maozi
 * @date 2026/12/13
 */
@Operation
@Documented
@Target({ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
@RequestMapping(method = {RequestMethod.DELETE})
public @interface Delete {

    /** 请求路径 */
    @AliasFor(annotation = RequestMapping.class)
    String[] value() default {};

    /** 接口描述，同时作为 Swagger 文档的 summary */
    @AliasFor(value = HttpMappingAnnotationConstants.OPERATION_SUMMARY, annotation = Operation.class)
    String description() default SymbolConstants.EMPTY;

}
