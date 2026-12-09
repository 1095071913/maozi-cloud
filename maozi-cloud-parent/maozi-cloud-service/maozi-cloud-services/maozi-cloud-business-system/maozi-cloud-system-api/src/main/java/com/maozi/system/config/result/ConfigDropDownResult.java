package com.maozi.system.config.result;

import com.maozi.base.result.DropDownResult;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;

import java.io.Serial;

/**
 * 配置下拉选择结果
 * <p>
 * 继承 {@link DropDownResult}（含 ID 与名称），扩展别名、配置值与排序字段。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
public class ConfigDropDownResult extends DropDownResult {
    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;

    /** 配置别名 */
    @Schema(description = "别名")
    private String alias;

    /** 配置值 */
    @Schema(description = "配置值")
    private String value;

    /** 排序序号，值越小越靠前 */
    @Schema(description = "排序")
    private Integer sort;

}
