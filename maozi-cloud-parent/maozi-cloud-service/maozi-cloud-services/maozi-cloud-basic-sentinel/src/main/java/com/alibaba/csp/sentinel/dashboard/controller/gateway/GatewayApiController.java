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
package com.alibaba.csp.sentinel.dashboard.controller.gateway;

import com.alibaba.csp.sentinel.dashboard.auth.AuthAction;
import com.alibaba.csp.sentinel.dashboard.auth.AuthService;
import com.alibaba.csp.sentinel.dashboard.datasource.entity.gateway.ApiDefinitionEntity;
import com.alibaba.csp.sentinel.dashboard.datasource.entity.gateway.ApiPredicateItemEntity;
import com.alibaba.csp.sentinel.dashboard.domain.Result;
import com.alibaba.csp.sentinel.dashboard.domain.vo.gateway.api.AddApiReqVO;
import com.alibaba.csp.sentinel.dashboard.domain.vo.gateway.api.ApiPredicateItemVO;
import com.alibaba.csp.sentinel.dashboard.domain.vo.gateway.api.UpdateApiReqVO;
import com.alibaba.csp.sentinel.dashboard.repository.gateway.InMemApiDefinitionStore;
import com.alibaba.csp.sentinel.dashboard.rule.DynamicRuleProvider;
import com.alibaba.csp.sentinel.dashboard.rule.DynamicRulePublisher;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.util.CollectionUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.URL_MATCH_STRATEGY_EXACT;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.URL_MATCH_STRATEGY_PREFIX;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.URL_MATCH_STRATEGY_REGEX;

/**
 * 网关 API 分组管理控制器。
 *
 * @author cdfive
 * @date 2026/11/22
 * @since 1.7.0
 */
@RestController
@RequestMapping(value = "/gateway/api")
public class GatewayApiController {

    /** 合法 TCP/UDP 端口的最大值。 */
    private static final int MAX_PORT = 65535;

    /** 日志记录器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(GatewayApiController.class);

    /**
     * 合法的 URL 匹配策略集合（只读），避免在循环体内重复创建临时集合。
     * 本模块沿用 Sentinel 官方父工程、按 Java 8 编译，不能使用 Java 9 才提供的 Set.of。
     */
    private static final Set<Integer> URL_MATCH_STRATEGIES = Collections.unmodifiableSet(new HashSet<>(
            Arrays.asList(URL_MATCH_STRATEGY_EXACT, URL_MATCH_STRATEGY_PREFIX, URL_MATCH_STRATEGY_REGEX)));

    /** 保存网关 API 分组的内存仓储。 */
    private final InMemApiDefinitionStore repository;

    /** 从 Nacos 拉取指定应用网关 API 分组的提供者。 */
    private final DynamicRuleProvider<List<ApiDefinitionEntity>> ruleProvider;
    /** 向指定应用推送网关 API 分组的发布者。 */
    private final DynamicRulePublisher<List<ApiDefinitionEntity>> rulePublisher;

    /**
     * 注入 API 分组仓储、规则提供者与发布者。
     *
     * @param repository    API 分组内存仓储
     * @param ruleProvider  动态网关 API 分组提供者
     * @param rulePublisher 动态网关 API 分组发布者
     */
    public GatewayApiController(InMemApiDefinitionStore repository,
            @Qualifier("apiDefinitionNacosProvider") DynamicRuleProvider<List<ApiDefinitionEntity>> ruleProvider,
            @Qualifier("apiDefinitionNacosPublisher") DynamicRulePublisher<List<ApiDefinitionEntity>> rulePublisher) {
        this.repository = repository;
        this.ruleProvider = ruleProvider;
        this.rulePublisher = rulePublisher;
    }

    /**
     * 从 Nacos 拉取应用的网关 API 分组，为每条补充机器信息后持久化并返回。
     *
     * @param app  应用名称
     * @param ip   机器 IP
     * @param port 机器端口
     * @return API 分组实体列表结果
     */
    @GetMapping("/list.json")
    @AuthAction(AuthService.PrivilegeTypeEnum.READ_RULE)
    public Result<List<ApiDefinitionEntity>> queryApis(String app, String ip, Integer port) {

        String error = checkAppIpPort(app, ip, port);
        if (error != null) {
            return Result.ofFail(Result.CODE_ERROR, error);
        }

        try {
            List<ApiDefinitionEntity> apis = ruleProvider.getRules(app);

            // 规则提供者未返回数据时按空规则集处理，避免遍历 null 抛 NPE
            if (apis == null) {
                apis = Collections.emptyList();
            }

            for (ApiDefinitionEntity entity : apis) {
                entity.setApp(app);
                entity.setIp(ip);
                entity.setPort(port);
            }
            apis = repository.saveAll(apis);
            return Result.ofSuccess(apis);
        } catch (Exception e) {
            LOGGER.error("Error when querying gateway apis", e);
            return Result.ofThrowable(Result.CODE_ERROR, e);
        }
    }

    /**
     * 校验通过后新增 API 分组（应用内重复 apiName 被拒绝），随后将应用的
     * API 分组推送至 Nacos。
     *
     * @param reqVo 新增网关 API 分组请求参数
     * @return 新增后的 API 分组实体结果
     */
    @PostMapping("/new.json")
    @AuthAction(AuthService.PrivilegeTypeEnum.WRITE_RULE)
    public Result<ApiDefinitionEntity> addApi(@RequestBody AddApiReqVO reqVo) {

        // 请求体为空（反序列化得到 null）时直接返回错误结果，避免后续取值抛 NPE
        if (reqVo == null) {
            return Result.ofFail(Result.CODE_ERROR, "bad request body");
        }

        // 缓存应用、IP、端口与 API 名称，避免同一方法内重复调用
        String app = reqVo.getApp();
        String ip = reqVo.getIp();
        Integer port = reqVo.getPort();
        String apiName = reqVo.getApiName();

        String error = checkAppIpPort(app, ip, port);
        if (error != null) {
            return Result.ofFail(Result.CODE_ERROR, error);
        }
        String trimmedApp = app.trim();

        // API 名称
        if (StringUtil.isBlank(apiName)) {
            return Result.ofFail(Result.CODE_ERROR, "apiName can't be null or empty");
        }
        // 缓存去除首尾空白后的 API 名称，避免同一方法内重复调用
        String trimmedApiName = apiName.trim();

        ApiDefinitionEntity entity = new ApiDefinitionEntity();
        entity.setApp(trimmedApp);
        entity.setIp(ip.trim());
        entity.setPort(port);
        entity.setApiName(trimmedApiName);

        // 断言条目
        List<ApiPredicateItemEntity> predicateItemEntities;
        try {
            predicateItemEntities = toPredicateItemEntities(reqVo.getPredicateItems());
        } catch (IllegalArgumentException e) {
            return Result.ofFail(Result.CODE_ERROR, e.getMessage());
        }
        entity.setPredicateItems(new LinkedHashSet<>(predicateItemEntities));

        // 应用内 API 名称重复则拒绝
        List<ApiDefinitionEntity> allApis = repository.findAllByApp(trimmedApp);
        if (allApis.stream().map(ApiDefinitionEntity::getApiName).anyMatch(trimmedApiName::equals)) {
            return Result.ofFail(Result.CODE_ERROR, "apiName exists: " + apiName);
        }

        entity.setGmtCreateAndModified(new Date());

        // 持久化与推送均使用去除首尾空白后的应用名，保证推送的应用与刚保存的数据一致
        return saveAndPublish(entity, trimmedApp, "add");
    }

    /**
     * 更新指定 id 的 API 分组的断言条目，随后将应用的 API 分组推送至 Nacos。
     *
     * @param reqVo 更新网关 API 分组请求参数
     * @return 更新后的 API 分组实体结果
     */
    @PostMapping("/save.json")
    @AuthAction(AuthService.PrivilegeTypeEnum.WRITE_RULE)
    public Result<ApiDefinitionEntity> updateApi(@RequestBody UpdateApiReqVO reqVo) {

        // 请求体为空（反序列化得到 null）时直接返回错误结果，避免后续取值抛 NPE
        if (reqVo == null) {
            return Result.ofFail(Result.CODE_ERROR, "bad request body");
        }

        String app = reqVo.getApp();
        if (StringUtil.isBlank(app)) {
            return Result.ofFail(Result.CODE_ERROR, "app can't be null or empty");
        }

        Long id = reqVo.getId();
        if (id == null) {
            return Result.ofFail(Result.CODE_ERROR, "id can't be null");
        }

        ApiDefinitionEntity entity = repository.findById(id);
        if (entity == null) {
            return Result.ofFail(Result.CODE_ERROR, "api does not exist, id=" + id);
        }

        // 断言条目
        List<ApiPredicateItemEntity> predicateItemEntities;
        try {
            predicateItemEntities = toPredicateItemEntities(reqVo.getPredicateItems());
        } catch (IllegalArgumentException e) {
            return Result.ofFail(Result.CODE_ERROR, e.getMessage());
        }
        entity.setPredicateItems(new LinkedHashSet<>(predicateItemEntities));

        entity.setGmtModified(new Date());

        // 以已保存实体所属的应用为准推送，避免请求体应用名与实体不一致时推错应用
        return saveAndPublish(entity, entity.getApp(), "update");
    }

    /**
     * 删除指定 id 的 API 分组并推送应用的 API 分组；id 不存在时直接成功返回（数据为 null）。
     *
     * @param id API 分组 ID
     * @return 删除的 API 分组 ID 结果
     */
    @PostMapping("/delete.json")
    @AuthAction(AuthService.PrivilegeTypeEnum.DELETE_RULE)
    public Result<Long> deleteApi(Long id) {
        if (id == null) {
            return Result.ofFail(Result.CODE_ERROR, "id can't be null");
        }

        ApiDefinitionEntity oldEntity = repository.findById(id);
        if (oldEntity == null) {
            return Result.ofSuccess(null);
        }

        try {
            repository.delete(id);
        } catch (Exception e) {
            LOGGER.error("Error when deleting gateway api, id={}", id, e);
            return Result.ofThrowable(Result.CODE_ERROR, e);
        }

        String app = oldEntity.getApp();
        if (!publishApis(app)) {
            LOGGER.warn("publish gateway apis fail after delete, app={}", app);
        }

        return Result.ofSuccess(id);
    }

    /**
     * 校验 app、ip、port 三个参数，全部合法返回 null，否则返回错误信息。
     *
     * @param app  应用名称
     * @param ip   机器 IP
     * @param port 机器端口
     * @return 错误描述，全部合法时返回 null
     */
    private String checkAppIpPort(String app, String ip, Integer port) {
        if (StringUtil.isBlank(app)) {
            return "app can't be null or empty";
        }
        if (StringUtil.isBlank(ip)) {
            return "ip can't be null or empty";
        }
        if (port == null) {
            return "port can't be null";
        }
        if (port <= 0 || port > MAX_PORT) {
            return "port should be in (0, 65535]";
        }
        return null;
    }

    /**
     * 校验并转换断言条目 VO 列表为实体列表，非法时抛出携带错误信息的 {@link IllegalArgumentException}。
     *
     * @param predicateItems 断言条目 VO 列表
     * @return 转换后的断言条目实体列表
     */
    private List<ApiPredicateItemEntity> toPredicateItemEntities(List<ApiPredicateItemVO> predicateItems) {
        if (CollectionUtils.isEmpty(predicateItems)) {
            throw new IllegalArgumentException("predicateItems can't empty");
        }

        List<ApiPredicateItemEntity> entities = new ArrayList<>(predicateItems.size());
        for (ApiPredicateItemVO predicateItem : predicateItems) {
            // 列表元素为 null（前端传入 [null]）时直接拒绝，避免取值抛 NPE
            if (predicateItem == null) {
                throw new IllegalArgumentException("predicateItem can't be null");
            }

            // 匹配策略
            Integer matchStrategy = predicateItem.getMatchStrategy();
            if (!URL_MATCH_STRATEGIES.contains(matchStrategy)) {
                throw new IllegalArgumentException("invalid matchStrategy: " + matchStrategy);
            }

            // 匹配模式
            String pattern = predicateItem.getPattern();
            if (StringUtil.isBlank(pattern)) {
                throw new IllegalArgumentException("pattern can't be null or empty");
            }

            ApiPredicateItemEntity predicateItemEntity = new ApiPredicateItemEntity();
            predicateItemEntity.setMatchStrategy(matchStrategy);
            predicateItemEntity.setPattern(pattern);
            entities.add(predicateItemEntity);
        }
        return entities;
    }

    /**
     * 保存 API 分组并将应用全部分组推送至 Nacos；action 用于区分日志（add/update）。
     *
     * @param entity 待保存的 API 分组实体
     * @param app    目标应用名称
     * @param action 操作名称（用于日志标识）
     * @return 保存并推送后的结果
     */
    private Result<ApiDefinitionEntity> saveAndPublish(ApiDefinitionEntity entity, String app, String action) {
        ApiDefinitionEntity saved;
        try {
            saved = repository.save(entity);
            // 仓储保存失败（返回 null）时不再推送规则
            if (saved == null) {
                return Result.ofFail(Result.CODE_ERROR, "Failed to save gateway api");
            }
        } catch (Exception e) {
            LOGGER.error("{} gateway api error:", action, e);
            return Result.ofThrowable(Result.CODE_ERROR, e);
        }

        if (!publishApis(app)) {
            LOGGER.warn("publish gateway apis fail after {}, app={}", action, app);
        }
        return Result.ofSuccess(saved);
    }

    /**
     * 将应用在本地的全部 API 分组推送至 Nacos；出错时返回 false。
     *
     * @param app 应用名称
     * @return 推送成功返回 true，失败返回 false
     */
    private boolean publishApis(String app) {
        try {
            List<ApiDefinitionEntity> apis = repository.findAllByApp(app);
            rulePublisher.publish(app, apis);
            return true;
        } catch (Exception e) {
            LOGGER.error("Error when publishing gateway apis to Nacos, app={}", app, e);
            return false;
        }
    }
}
