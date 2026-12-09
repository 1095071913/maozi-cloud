package com.maozi.base.dto;

import java.io.Serial;
import java.util.ArrayList;

/**
 * 字符串列表类型，继承 {@link ArrayList}{@code <String>} 以保留元素泛型类型，用于 OpenAPI Schema 引用及序列化场景
 *
 * @author maozi
 * @date 2026/11/08
 */
public class StringArrayList extends ArrayList<String> {

    /** 序列化标识 */
    @Serial
    private static final long serialVersionUID = 1L;
}
