package com.maozi.base.param;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 通用分页查询参数，封装页码、每页条数与泛型查询条件
 *
 * @param <D> 查询条件数据类型
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageParam<D> implements Serializable {

    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 当前页码（未传时默认取第 1 页，由分页转换处兜底） */
    @Schema(description = "页数", defaultValue = "1")
    private Long current;

    /** 每页数据条数（未传时默认每页 10 条，由分页转换处兜底） */
    @Schema(description = "每页数量", defaultValue = "10")
    private Long size;

    /** 查询条件数据 */
    @Valid
    @Schema(description = "查询条件")
    private D data;

}
