package com.maozi.service.api.impl.rest;

import org.springframework.beans.factory.annotation.Autowired;

/**
 * 业务服务结果实现基类
 * <p>
 * 持有一个自动注入的通用业务服务实例，供各业务 REST 控制器与 RPC 服务实现继承复用。
 * </p>
 *
 * @param <S> 关联的通用业务服务类型
 * @author pengjinlong
 * @date 2026/11/19 14:42
 */
public class BaseServiceResultImpl<S> {

    /**
     * 关联的通用业务服务
     * <p>
     * 继承层级深且子类普遍使用 Lombok {@code @RequiredArgsConstructor}，
     * 改构造器注入需全链路显式透传 {@code super(...)}，权衡后维持字段注入。
     * </p>
     */
    @SuppressWarnings("java:S6813")
    @Autowired
    protected S service;

}
