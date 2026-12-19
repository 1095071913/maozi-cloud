package com.maozi.service.constant;

/**
 * HTTP 请求映射注解的目标注解属性名常量
 * <p>
 * 定义 {@code @Get}/{@code @Post} 等组合注解经 {@code @AliasFor} 向目标注解
 * （{@code RequestMapping}、{@code Operation}）透传属性时使用的属性名称，
 * 集中声明避免魔法值分散在各注解定义中。
 * </p>
 *
 * @author maozi
 * @date 2026/12/19
 */
public final class HttpMappingAnnotationConstants {

    /** Swagger {@code Operation} 注解的 summary 属性名 */
    public static final String OPERATION_SUMMARY = "summary";

    /** {@code RequestMapping} 注解的 produces 属性名 */
    public static final String REQUEST_MAPPING_PRODUCES = "produces";

    /** {@code RequestMapping} 注解的 consumes 属性名 */
    public static final String REQUEST_MAPPING_CONSUMES = "consumes";

    /** 常量类私有构造，禁止实例化 */
    private HttpMappingAnnotationConstants() {}

}
