/*
 * Copyright 1999-2018 Alibaba Group Holding Ltd.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.alibaba.csp.sentinel.dashboard.domain.vo.gateway.rule;

import com.alibaba.csp.sentinel.dashboard.domain.vo.gateway.BasePatternItemVO;

/**
 * 网关流控规则的热点参数项，供新增/修改规则请求使用。
 *
 * @author cdfive
 * @date 2026/11/22
 * @since 1.7.0
 */
public class GatewayParamFlowItemVO extends BasePatternItemVO {

    /** 从网关请求中提取参数的策略（Client IP、Host、Header、URL 参数或 Cookie，见 SentinelGatewayConstants）。 */
    private Integer parseStrategy;

    /** 提取字段名称（Header 名、URL 参数名或 Cookie 名，取决于 parseStrategy）。 */
    private String fieldName;

    /** 获取从网关请求中提取参数的策略。 */
    public Integer getParseStrategy() {
        return parseStrategy;
    }

    /** 设置从网关请求中提取参数的策略。 */
    public void setParseStrategy(Integer parseStrategy) {
        this.parseStrategy = parseStrategy;
    }

    /** 获取提取字段名称。 */
    public String getFieldName() {
        return fieldName;
    }

    /** 设置提取字段名称。 */
    public void setFieldName(String fieldName) {
        this.fieldName = fieldName;
    }

    /** 返回该 VO 的字符串表示。 */
    @Override
    public String toString() {
        return "GatewayParamFlowItemVO{"
                + "parseStrategy=" + parseStrategy
                + ", fieldName='" + fieldName + '\''
                + ", pattern='" + pattern + '\''
                + ", matchStrategy=" + matchStrategy
                + '}';
    }
}
