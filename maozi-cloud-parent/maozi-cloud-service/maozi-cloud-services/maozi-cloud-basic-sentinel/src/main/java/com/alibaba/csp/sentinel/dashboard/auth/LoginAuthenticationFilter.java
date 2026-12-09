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
package com.alibaba.csp.sentinel.dashboard.auth;

import javax.servlet.Filter;

/**
 * 登录认证 Servlet 过滤器接口。
 * 首页（{@code /}）、登录登出（{@code /auth/login}、{@code /auth/logout}）、机器注册
 * （{@code /registry/machine}）、版本查询（{@code /version}）及静态资源等免认证 URL 与后缀
 * 均可在 {@code application.properties} 中配置放行。
 *
 * @author cdfive
 * @author wxq
 * @date 2026/11/22
 * @since 1.6.0
 */
public interface LoginAuthenticationFilter extends Filter {}
