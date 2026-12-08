package com.maozi.base.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.util.ArrayList;

/**
 * 字符串列表类型，继承 {@link ArrayList}{@code <String>} 以在 JSON 反序列化时保留元素泛型类型
 *
 * @author maozi
 * @date 2026/11/08
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class StringArrayList extends ArrayList<String> {

    /** 序列化版本号，固定取值以保持本类结构变更后的反序列化兼容 */
    @Serial
    private static final long serialVersionUID = 1L;
}
