package com.maozi.base.result;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serial;
import java.io.Serializable;

/**
 * 通用下拉选项结果，封装选项 ID 与名称
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DropDownResult implements Serializable {

    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 选项 ID */
    @Schema(description = "ID")
    private Long id;

    /** 选项名称 */
    @Schema(description = "名称")
    private String name;

}
