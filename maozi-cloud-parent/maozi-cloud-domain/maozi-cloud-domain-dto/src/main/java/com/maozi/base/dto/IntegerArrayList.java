package com.maozi.base.dto;

import java.io.Serial;
import java.util.ArrayList;

/**
 * 整型列表类型，继承 {@link ArrayList}{@code <Integer>} 以保留元素泛型类型，用于 OpenAPI Schema 引用及序列化场景
 *
 * @author pengjinlong
 * @date 2026/5/11
 */
public class IntegerArrayList extends ArrayList<Integer> {

    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;
}
