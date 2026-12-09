/*
 * Licensed to the Apache Software Foundation (ASF) under one or more
 * contributor license agreements.  See the NOTICE file distributed with
 * this work for additional information regarding copyright ownership.
 * The ASF licenses this file to You under the Apache License, Version 2.0
 * (the "License"); you may not use this file except in compliance with
 * the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.maozi.dubbo.provider;

import org.apache.dubbo.registry.support.DefaultProviderFirstParams;

import java.util.Set;

import static org.apache.dubbo.common.constants.CommonConstants.DUBBO_VERSION_KEY;
import static org.apache.dubbo.common.constants.CommonConstants.METHODS_KEY;
import static org.apache.dubbo.common.constants.CommonConstants.RELEASE_KEY;
import static org.apache.dubbo.common.constants.CommonConstants.TAG_KEY;
import static org.apache.dubbo.common.constants.CommonConstants.TIMESTAMP_KEY;

/**
 * Dubbo 服务提供者优先参数配置
 * <p>
 * 扩展 {@link DefaultProviderFirstParams}，将 {@code release}、{@code dubbo}、{@code methods}、
 * {@code timestamp}、{@code tag} 及自定义灰度参数 {@code application.version} 设为提供者优先，
 * 防止被消费者端覆盖。通过 Dubbo SPI 加载。
 * </p>
 *
 * @author maozi
 * @date 2024/01/01
 * @see DefaultProviderFirstParams
 */
public class ProviderFirstParams extends DefaultProviderFirstParams {

    /** 自定义的应用版本参数名（值随服务注册写入 URL，供灰度路由做版本匹配） */
    public static final String APPLICATION_VERSION_KEY = "application.version";

    /** 不可变的服务提供者优先参数名集合（冲突时以提供者值为准，不被消费者覆盖） */
    private static final Set<String> PARAMS = Set.of(
            RELEASE_KEY, DUBBO_VERSION_KEY, METHODS_KEY, TIMESTAMP_KEY, TAG_KEY, APPLICATION_VERSION_KEY
    );

    /**
     * 获取服务提供者优先参数名集合
     *
     * @return 不可变的参数名集合（服务注册与引用冲突时以提供者端值为准）
     */
    @Override
    public Set<String> params() {
        return PARAMS;
    }

}
