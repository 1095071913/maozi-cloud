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
import com.alibaba.csp.sentinel.dashboard.controller.RuleEntityValidator;
import com.alibaba.csp.sentinel.dashboard.datasource.entity.gateway.GatewayFlowRuleEntity;
import com.alibaba.csp.sentinel.dashboard.datasource.entity.gateway.GatewayParamFlowItemEntity;
import com.alibaba.csp.sentinel.dashboard.domain.Result;
import com.alibaba.csp.sentinel.dashboard.domain.vo.gateway.rule.AddFlowRuleReqVO;
import com.alibaba.csp.sentinel.dashboard.domain.vo.gateway.rule.BaseFlowRuleReqVO;
import com.alibaba.csp.sentinel.dashboard.domain.vo.gateway.rule.GatewayParamFlowItemVO;
import com.alibaba.csp.sentinel.dashboard.domain.vo.gateway.rule.UpdateFlowRuleReqVO;
import com.alibaba.csp.sentinel.dashboard.repository.gateway.InMemGatewayFlowRuleStore;
import com.alibaba.csp.sentinel.dashboard.rule.DynamicRuleProvider;
import com.alibaba.csp.sentinel.dashboard.rule.DynamicRulePublisher;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.PARAM_MATCH_STRATEGY_CONTAINS;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.PARAM_MATCH_STRATEGY_EXACT;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.PARAM_MATCH_STRATEGY_REGEX;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.PARAM_PARSE_STRATEGY_CLIENT_IP;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.PARAM_PARSE_STRATEGY_COOKIE;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.PARAM_PARSE_STRATEGY_HEADER;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.PARAM_PARSE_STRATEGY_HOST;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.PARAM_PARSE_STRATEGY_URL_PARAM;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.RESOURCE_MODE_CUSTOM_API_NAME;
import static com.alibaba.csp.sentinel.adapter.gateway.common.SentinelGatewayConstants.RESOURCE_MODE_ROUTE_ID;
import static com.alibaba.csp.sentinel.dashboard.datasource.entity.gateway.GatewayFlowRuleEntity.INTERVAL_UNIT_DAY;
import static com.alibaba.csp.sentinel.dashboard.datasource.entity.gateway.GatewayFlowRuleEntity.INTERVAL_UNIT_HOUR;
import static com.alibaba.csp.sentinel.dashboard.datasource.entity.gateway.GatewayFlowRuleEntity.INTERVAL_UNIT_MINUTE;
import static com.alibaba.csp.sentinel.dashboard.datasource.entity.gateway.GatewayFlowRuleEntity.INTERVAL_UNIT_SECOND;
import static com.alibaba.csp.sentinel.slots.block.RuleConstant.CONTROL_BEHAVIOR_DEFAULT;
import static com.alibaba.csp.sentinel.slots.block.RuleConstant.CONTROL_BEHAVIOR_RATE_LIMITER;
import static com.alibaba.csp.sentinel.slots.block.RuleConstant.FLOW_GRADE_QPS;
import static com.alibaba.csp.sentinel.slots.block.RuleConstant.FLOW_GRADE_THREAD;

/**
 * 网关流控规则管理控制器。
 *
 * @author cdfive
 * @date 2026/11/22
 * @since 1.7.0
 */
@RestController
@RequestMapping(value = "/gateway/flow")
public class GatewayFlowRuleController {

    /** 合法 TCP/UDP 端口的最大值。 */
    private static final int MAX_PORT = 65535;

    /** 日志记录器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(GatewayFlowRuleController.class);

    /** 合法的资源类型集合（Route ID、自定义 API 名称），兼容 Java 8 编译目标。 */
    private static final Set<Integer> VALID_RESOURCE_MODES = unmodifiableIntSet(
            RESOURCE_MODE_ROUTE_ID, RESOURCE_MODE_CUSTOM_API_NAME);

    /** 合法的参数解析策略集合。 */
    private static final Set<Integer> VALID_PARAM_PARSE_STRATEGIES = unmodifiableIntSet(
            PARAM_PARSE_STRATEGY_CLIENT_IP, PARAM_PARSE_STRATEGY_HOST, PARAM_PARSE_STRATEGY_HEADER,
            PARAM_PARSE_STRATEGY_URL_PARAM, PARAM_PARSE_STRATEGY_COOKIE);

    /** 必须提供字段名的参数解析策略集合（Header、URL 参数、Cookie）。 */
    private static final Set<Integer> FIELD_REQUIRED_PARSE_STRATEGIES = unmodifiableIntSet(
            PARAM_PARSE_STRATEGY_HEADER, PARAM_PARSE_STRATEGY_URL_PARAM, PARAM_PARSE_STRATEGY_COOKIE);

    /** 合法的参数匹配策略集合。 */
    private static final Set<Integer> VALID_PARAM_MATCH_STRATEGIES = unmodifiableIntSet(
            PARAM_MATCH_STRATEGY_EXACT, PARAM_MATCH_STRATEGY_CONTAINS, PARAM_MATCH_STRATEGY_REGEX);

    /** 合法的限流阈值类型集合（线程数、QPS）。 */
    private static final Set<Integer> VALID_FLOW_GRADES = unmodifiableIntSet(
            FLOW_GRADE_THREAD, FLOW_GRADE_QPS);

    /** 合法的统计窗口时长单位集合（秒、分、时、天）。 */
    private static final Set<Integer> VALID_INTERVAL_UNITS = unmodifiableIntSet(
            INTERVAL_UNIT_SECOND, INTERVAL_UNIT_MINUTE, INTERVAL_UNIT_HOUR, INTERVAL_UNIT_DAY);

    /** 合法的流控效果集合（快速失败、匀速排队）。 */
    private static final Set<Integer> VALID_CONTROL_BEHAVIORS = unmodifiableIntSet(
            CONTROL_BEHAVIOR_DEFAULT, CONTROL_BEHAVIOR_RATE_LIMITER);

    /** 保存网关流控规则的内存仓储。 */
    private final InMemGatewayFlowRuleStore repository;

    /** 从 Nacos 拉取指定应用网关流控规则的提供者。 */
    private final DynamicRuleProvider<List<GatewayFlowRuleEntity>> ruleProvider;
    /** 向指定应用推送网关流控规则的发布者。 */
    private final DynamicRulePublisher<List<GatewayFlowRuleEntity>> rulePublisher;

    /**
     * 注入网关流控规则仓储、规则提供者与发布者。
     *
     * @param repository    网关流控规则内存仓储
     * @param ruleProvider  动态网关流控规则提供者
     * @param rulePublisher 动态网关流控规则发布者
     */
    public GatewayFlowRuleController(InMemGatewayFlowRuleStore repository,
            @Qualifier("gatewayFlowRuleNacosProvider") DynamicRuleProvider<List<GatewayFlowRuleEntity>> ruleProvider,
            @Qualifier("gatewayFlowRuleNacosPublisher")
            DynamicRulePublisher<List<GatewayFlowRuleEntity>> rulePublisher) {
        this.repository = repository;
        this.ruleProvider = ruleProvider;
        this.rulePublisher = rulePublisher;
    }

    /**
     * 构造只读整型枚举值集合，按负载因子计算初始容量避免扩容（本模块按 Java 8 编译，不使用 Set.of）。
     *
     * @param values 合法整型枚举值
     * @return 只读集合
     */
    private static Set<Integer> unmodifiableIntSet(Integer... values) {
        Set<Integer> set = new HashSet<>((int) (values.length / 0.75F + 1.0F));
        Collections.addAll(set, values);
        return Collections.unmodifiableSet(set);
    }

    /**
     * 从 Nacos 拉取应用的网关流控规则，为每条补充机器信息后持久化并返回。
     *
     * @param app  应用名称
     * @param ip   机器 IP
     * @param port 机器端口
     * @return 网关流控规则实体列表结果
     */
    @GetMapping("/list.json")
    @AuthAction(AuthService.PrivilegeTypeEnum.READ_RULE)
    public Result<List<GatewayFlowRuleEntity>> queryFlowRules(String app, String ip, Integer port) {

        if (StringUtil.isEmpty(app)) {
            return Result.ofFail(Result.CODE_ERROR, "app can't be null or empty");
        }
        if (StringUtil.isEmpty(ip)) {
            return Result.ofFail(Result.CODE_ERROR, "ip can't be null or empty");
        }
        if (port == null) {
            return Result.ofFail(Result.CODE_ERROR, "port can't be null");
        }
        if (port <= 0 || port > MAX_PORT) {
            return Result.ofFail(Result.CODE_ERROR, "port should be in (0, 65535]");
        }

        try {
            List<GatewayFlowRuleEntity> rules = ruleProvider.getRules(app);

            // 规则提供者未返回数据时按空规则集处理，避免遍历 null 抛 NPE
            if (rules == null) {
                rules = Collections.emptyList();
            }

            for (GatewayFlowRuleEntity entity : rules) {
                entity.setApp(app);
                entity.setIp(ip);
                entity.setPort(port);
            }
            rules = repository.saveAll(rules);
            return Result.ofSuccess(rules);
        } catch (Exception e) {
            LOGGER.error("Error when querying gateway flow rules", e);
            return Result.ofThrowable(Result.CODE_ERROR, e);
        }
    }

    /**
     * 全字段校验通过后新增网关流控规则，并将应用的规则推送至 Nacos。
     *
     * @param reqVo 新增网关流控规则请求参数
     * @return 新增后的网关流控规则实体结果
     */
    @PostMapping("/new.json")
    @AuthAction(AuthService.PrivilegeTypeEnum.WRITE_RULE)
    public Result<GatewayFlowRuleEntity> addFlowRule(@RequestBody AddFlowRuleReqVO reqVo) {

        // 请求体为空（反序列化得到 null）时直接返回错误结果，避免后续取值抛 NPE
        if (reqVo == null) {
            return Result.ofFail(Result.CODE_ERROR, "bad request body");
        }

        // 缓存应用名与 IP，基础校验通过后直接复用变量去空白，避免重复读写实体 getter
        String app = reqVo.getApp();
        String ip = reqVo.getIp();
        GatewayFlowRuleEntity entity = new GatewayFlowRuleEntity();
        entity.setApp(app);
        entity.setIp(ip);
        entity.setPort(reqVo.getPort());
        Result<GatewayFlowRuleEntity> baseResult = RuleEntityValidator.checkBaseFields(entity);
        if (baseResult != null) {
            return baseResult;
        }
        entity.setApp(app.trim());
        entity.setIp(ip.trim());

        // 资源类型：Route ID 或 API 分组名
        Integer resourceMode = reqVo.getResourceMode();
        if (resourceMode == null) {
            return Result.ofFail(Result.CODE_ERROR, "resourceMode can't be null");
        }
        if (!VALID_RESOURCE_MODES.contains(resourceMode)) {
            return Result.ofFail(Result.CODE_ERROR, "invalid resourceMode: " + resourceMode);
        }
        entity.setResourceMode(resourceMode);

        // API 名称
        String resource = reqVo.getResource();
        if (StringUtil.isBlank(resource)) {
            return Result.ofFail(Result.CODE_ERROR, "resource can't be null or empty");
        }
        entity.setResource(resource.trim());

        Result<GatewayFlowRuleEntity> checkResult = checkAndFillParamItem(reqVo.getParamItem(), entity);
        if (checkResult != null) {
            return checkResult;
        }
        checkResult = checkAndFillRuleFields(reqVo, entity);
        if (checkResult != null) {
            return checkResult;
        }

        entity.setGmtCreateAndModified(new Date());
        return saveAndPublish(entity, "add");
    }

    /**
     * 更新指定 id 的规则（参数条目被替换，请求未携带时清空），校验通过后推送应用的规则。
     *
     * @param reqVo 更新网关流控规则请求参数
     * @return 更新后的网关流控规则实体结果
     */
    @PostMapping("/save.json")
    @AuthAction(AuthService.PrivilegeTypeEnum.WRITE_RULE)
    public Result<GatewayFlowRuleEntity> updateFlowRule(@RequestBody UpdateFlowRuleReqVO reqVo) {

        // 请求体为空（反序列化得到 null）时直接返回错误结果，避免后续取值抛 NPE
        if (reqVo == null) {
            return Result.ofFail(Result.CODE_ERROR, "bad request body");
        }

        if (StringUtil.isBlank(reqVo.getApp())) {
            return Result.ofFail(Result.CODE_ERROR, "app can't be null or empty");
        }

        Long id = reqVo.getId();
        if (id == null) {
            return Result.ofFail(Result.CODE_ERROR, "id can't be null");
        }

        GatewayFlowRuleEntity entity = repository.findById(id);
        if (entity == null) {
            return Result.ofFail(Result.CODE_ERROR, "gateway flow rule does not exist, id=" + id);
        }

        Result<GatewayFlowRuleEntity> checkResult = checkAndFillParamItem(reqVo.getParamItem(), entity);
        if (checkResult != null) {
            return checkResult;
        }
        checkResult = checkAndFillRuleFields(reqVo, entity);
        if (checkResult != null) {
            return checkResult;
        }

        entity.setGmtModified(new Date());
        return saveAndPublish(entity, "update");
    }

    /**
     * 删除指定 id 的规则并推送应用的规则；id 不存在时直接成功返回（数据为 null）。
     *
     * @param id 网关流控规则 ID
     * @return 删除的规则 ID 结果
     */
    @PostMapping("/delete.json")
    @AuthAction(AuthService.PrivilegeTypeEnum.DELETE_RULE)
    public Result<Long> deleteFlowRule(Long id) {

        if (id == null) {
            return Result.ofFail(Result.CODE_ERROR, "id can't be null");
        }

        GatewayFlowRuleEntity oldEntity = repository.findById(id);
        if (oldEntity == null) {
            return Result.ofSuccess(null);
        }

        try {
            repository.delete(id);
        } catch (Exception e) {
            LOGGER.error("Error when deleting gateway flow rule, id={}", id, e);
            return Result.ofThrowable(Result.CODE_ERROR, e);
        }

        String app = oldEntity.getApp();
        if (!publishRules(app)) {
            LOGGER.warn("publish gateway flow rules fail after delete, app={}", app);
        }

        return Result.ofSuccess(id);
    }

    /**
     * 校验请求中的参数条目（解析策略、Header/URL 参数/Cookie 策略所需的字段名、
     * 匹配模式及其匹配策略）并填充到实体；请求未携带时清空实体的参数条目；
     * 返回首个错误结果，校验通过返回 null。
     *
     * @param paramItem 请求中的热点参数条目 VO
     * @param entity    待填充的网关流控规则实体
     * @param <R>       结果数据类型
     * @return 错误结果，校验通过返回 null
     */
    private <R> Result<R> checkAndFillParamItem(GatewayParamFlowItemVO paramItem, GatewayFlowRuleEntity entity) {
        if (paramItem == null) {
            entity.setParamItem(null);
            return null;
        }

        GatewayParamFlowItemEntity itemEntity = new GatewayParamFlowItemEntity();
        entity.setParamItem(itemEntity);

        // 解析策略：0-ClientIP、1-Remote Host、2-Header、3-URL 参数、4-Cookie
        Integer parseStrategy = paramItem.getParseStrategy();
        if (!VALID_PARAM_PARSE_STRATEGIES.contains(parseStrategy)) {
            return Result.ofFail(Result.CODE_ERROR, "invalid parseStrategy: " + parseStrategy);
        }
        itemEntity.setParseStrategy(parseStrategy);

        // 解析策略 2-Header、3-URL 参数、4-Cookie 必须提供字段名
        if (FIELD_REQUIRED_PARSE_STRATEGIES.contains(parseStrategy)) {
            // 字段名
            String fieldName = paramItem.getFieldName();
            if (StringUtil.isBlank(fieldName)) {
                return Result.ofFail(Result.CODE_ERROR, "fieldName can't be null or empty");
            }
            itemEntity.setFieldName(fieldName);
        }

        String pattern = paramItem.getPattern();
        // 匹配模式非空时才校验匹配策略
        if (StringUtil.isNotEmpty(pattern)) {
            itemEntity.setPattern(pattern);
            Integer matchStrategy = paramItem.getMatchStrategy();
            if (!VALID_PARAM_MATCH_STRATEGIES.contains(matchStrategy)) {
                return Result.ofFail(Result.CODE_ERROR, "invalid matchStrategy: " + matchStrategy);
            }
            itemEntity.setMatchStrategy(matchStrategy);
        }
        return null;
    }

    /**
     * 校验新增与更新共有的规则字段（grade、count、interval 及其单位、controlBehavior
     * 及其要求的 burst / maxQueueingTimeoutMs）并填充到实体；
     * 返回首个错误结果，校验通过返回 null。
     *
     * @param reqVo  新增或更新请求参数基类对象
     * @param entity 待填充的网关流控规则实体
     * @param <R>    结果数据类型
     * @return 错误结果，校验通过返回 null
     */
    private <R> Result<R> checkAndFillRuleFields(BaseFlowRuleReqVO reqVo, GatewayFlowRuleEntity entity) {
        Result<R> thresholdResult = checkAndFillThresholdAndInterval(reqVo, entity);
        if (thresholdResult != null) {
            return thresholdResult;
        }
        return checkAndFillControlBehavior(reqVo, entity);
    }

    /**
     * 校验并填充阈值类型、限流阈值、统计窗口时长及其时间单位。
     *
     * @param reqVo  规则请求参数
     * @param entity 待填充的网关流控规则实体
     * @param <R>    结果数据类型
     * @return 错误结果，校验通过返回 null
     */
    private <R> Result<R> checkAndFillThresholdAndInterval(BaseFlowRuleReqVO reqVo, GatewayFlowRuleEntity entity) {
        // 阈值类型：0-线程数、1-QPS
        Integer grade = reqVo.getGrade();
        if (grade == null) {
            return Result.ofFail(Result.CODE_ERROR, "grade can't be null");
        }
        if (!VALID_FLOW_GRADES.contains(grade)) {
            return Result.ofFail(Result.CODE_ERROR, "invalid grade: " + grade);
        }
        entity.setGrade(grade);

        // QPS 阈值
        Double count = reqVo.getCount();
        if (count == null) {
            return Result.ofFail(Result.CODE_ERROR, "count can't be null");
        }
        if (count < 0) {
            return Result.ofFail(Result.CODE_ERROR, "count should be at least zero");
        }
        entity.setCount(count);

        // 统计窗口时长
        Long interval = reqVo.getInterval();
        if (interval == null) {
            return Result.ofFail(Result.CODE_ERROR, "interval can't be null");
        }
        if (interval <= 0) {
            return Result.ofFail(Result.CODE_ERROR, "interval should be greater than zero");
        }
        entity.setInterval(interval);

        // 统计窗口时长单位
        Integer intervalUnit = reqVo.getIntervalUnit();
        if (intervalUnit == null) {
            return Result.ofFail(Result.CODE_ERROR, "intervalUnit can't be null");
        }
        if (!VALID_INTERVAL_UNITS.contains(intervalUnit)) {
            return Result.ofFail(Result.CODE_ERROR, "Invalid intervalUnit: " + intervalUnit);
        }
        entity.setIntervalUnit(intervalUnit);
        return null;
    }

    /**
     * 校验并填充流控效果及其关联的突发增量或排队超时时间。
     *
     * @param reqVo  规则请求参数
     * @param entity 待填充的网关流控规则实体
     * @param <R>    结果数据类型
     * @return 错误结果，校验通过返回 null
     */
    private <R> Result<R> checkAndFillControlBehavior(BaseFlowRuleReqVO reqVo, GatewayFlowRuleEntity entity) {
        // 流控效果：0-快速失败、2-匀速排队
        Integer controlBehavior = reqVo.getControlBehavior();
        if (controlBehavior == null) {
            return Result.ofFail(Result.CODE_ERROR, "controlBehavior can't be null");
        }
        if (!VALID_CONTROL_BEHAVIORS.contains(controlBehavior)) {
            return Result.ofFail(Result.CODE_ERROR, "invalid controlBehavior: " + controlBehavior);
        }
        entity.setControlBehavior(controlBehavior);

        if (controlBehavior == CONTROL_BEHAVIOR_DEFAULT) {
            // 流控效果 0（快速失败）必须提供突发增量
            Integer burst = reqVo.getBurst();
            if (burst == null) {
                return Result.ofFail(Result.CODE_ERROR, "burst can't be null");
            }
            if (burst < 0) {
                return Result.ofFail(Result.CODE_ERROR, "invalid burst: " + burst);
            }
            entity.setBurst(burst);
        } else if (controlBehavior == CONTROL_BEHAVIOR_RATE_LIMITER) {
            // 流控效果 2（匀速排队）必须提供排队超时时间
            Integer maxQueueingTimeoutMs = reqVo.getMaxQueueingTimeoutMs();
            if (maxQueueingTimeoutMs == null) {
                return Result.ofFail(Result.CODE_ERROR, "maxQueueingTimeoutMs can't be null");
            }
            if (maxQueueingTimeoutMs < 0) {
                return Result.ofFail(Result.CODE_ERROR, "invalid maxQueueingTimeoutMs: " + maxQueueingTimeoutMs);
            }
            entity.setMaxQueueingTimeoutMs(maxQueueingTimeoutMs);
        }
        return null;
    }

    /**
     * 保存实体并推送应用的规则（失败时记录指定动作的日志）；返回保存后的实体或失败结果。
     *
     * @param entity 待保存的网关流控规则实体
     * @param action 操作名称（用于日志标识）
     * @return 保存并推送后的结果
     */
    private Result<GatewayFlowRuleEntity> saveAndPublish(GatewayFlowRuleEntity entity, String action) {
        GatewayFlowRuleEntity saved;
        try {
            saved = repository.save(entity);
            // 仓储保存失败（返回 null）时不再推送规则
            if (saved == null) {
                return Result.ofFail(Result.CODE_ERROR, "Failed to save gateway flow rule");
            }
        } catch (Exception e) {
            LOGGER.error("{} gateway flow rule error:", action, e);
            return Result.ofThrowable(Result.CODE_ERROR, e);
        }

        String app = saved.getApp();
        if (!publishRules(app)) {
            LOGGER.warn("publish gateway flow rules fail after {}, app={}", action, app);
        }

        return Result.ofSuccess(saved);
    }

    /**
     * 将应用在本地的全部规则推送至 Nacos；出错时返回 false。
     *
     * @param app 应用名称
     * @return 推送成功返回 true，失败返回 false
     */
    private boolean publishRules(String app) {
        try {
            List<GatewayFlowRuleEntity> rules = repository.findAllByApp(app);
            rulePublisher.publish(app, rules);
            return true;
        } catch (Exception e) {
            LOGGER.error("Error when publishing gateway flow rules to Nacos, app={}", app, e);
            return false;
        }
    }
}
