package com.maozi.base.result;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 通用分页查询结果，封装当前页码、每页条数、数据总条数与当前页数据列表
 *
 * @param <D> 当前页数据类型（通常为业务 VO）
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResult<D> implements Serializable {

    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 当前页码，从 1 开始计数 */
    @Schema(description = "页数")
    private Long current;

    /** 每页数据条数 */
    @Schema(description = "每页数量")
    private Long size;

    /** 符合条件的数据总条数 */
    @Schema(description = "数据总数")
    private Long total;

    /** 当前页数据列表 */
    @Valid
    private List<D> data;

}
