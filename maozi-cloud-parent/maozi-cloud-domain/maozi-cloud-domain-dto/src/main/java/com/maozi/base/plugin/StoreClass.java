package com.maozi.base.plugin;

import com.maozi.base.enums.StoreClassTypeEnum;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 存储类注册中心
 * <p>
 * 按存储类型维护表名与实体 Class 的映射，供动态查询构建时按表名查找实体 Class。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public final class StoreClass {

    /** 存储类型与（表名 → 实体 Class）映射表 */
    public static final Map<StoreClassTypeEnum, Map<String, Class<?>>> STORE_CLASS_MAP =
            new ConcurrentHashMap<>((int) (StoreClassTypeEnum.values().length / 0.75F + 1.0F));

    /** 私有构造器，防止注册中心类被实例化 */
    private StoreClass() {}

}
