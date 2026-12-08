package com.maozi.base.dto;

import lombok.Data;
import lombok.EqualsAndHashCode;

import java.io.Serial;
import java.util.ArrayList;

/**
 * 整型列表类型，继承 {@link ArrayList}{@code <Integer>} 以在 JSON 反序列化时保留元素泛型类型
 *
 * @author pengjinlong
 * @date 2026/5/11
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class IntegerArrayList extends ArrayList<Integer> {

    /** 序列化版本号，固定取值以保持本类结构变更后的反序列化兼容 */
    @Serial
    private static final long serialVersionUID = 1L;
}
