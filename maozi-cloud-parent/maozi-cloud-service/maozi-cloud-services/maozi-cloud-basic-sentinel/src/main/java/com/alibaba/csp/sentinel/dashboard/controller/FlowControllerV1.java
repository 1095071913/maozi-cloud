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
package com.alibaba.csp.sentinel.dashboard.controller;

import com.alibaba.csp.sentinel.dashboard.auth.AuthAction;
import com.alibaba.csp.sentinel.dashboard.auth.AuthService.PrivilegeTypeEnum;
import com.alibaba.csp.sentinel.dashboard.datasource.entity.rule.FlowRuleEntity;
import com.alibaba.csp.sentinel.dashboard.discovery.AppManagement;
import com.alibaba.csp.sentinel.dashboard.domain.Result;
import com.alibaba.csp.sentinel.dashboard.repository.rule.AbstractInMemoryRuleRepository;
import com.alibaba.csp.sentinel.dashboard.rule.DynamicRuleProvider;
import com.alibaba.csp.sentinel.dashboard.rule.DynamicRulePublisher;
import com.alibaba.csp.sentinel.slots.block.RuleConstant;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Date;
import java.util.List;

/**
 * v1 流控规则 API 控制器，基于内存仓储与 Nacos 提供者/发布者实现。
 *
 * @author leyou
 * @author Eric Zhao
 * @date 2026/11/22
 */
@RestController
@RequestMapping(value = "/v1/flow")
public class FlowControllerV1 extends AbstractFlowRuleController {

    /** 合法 TCP/UDP 端口的最大值。 */
    private static final int MAX_PORT = 65535;

    /** 规则 ID 为空时的参数校验提示。 */
    private static final String ID_NULL_MSG = "id can't be null";

    /** 用于校验机器与应用归属关系的应用管理服务。 */
    private final AppManagement appManagement;

    /**
     * 注入规则仓储、应用管理、规则提供者与发布者。
     *
     * @param repository    流控规则内存仓储
     * @param appManagement 应用与机器管理服务
     * @param ruleProvider  动态流控规则提供者
     * @param rulePublisher 动态流控规则发布者
     */
    public FlowControllerV1(AbstractInMemoryRuleRepository<FlowRuleEntity> repository,
            AppManagement appManagement,
            @Qualifier("flowRuleNacosProvider") DynamicRuleProvider<List<FlowRuleEntity>> ruleProvider,
            @Qualifier("flowRuleNacosPublisher") DynamicRulePublisher<List<FlowRuleEntity>> rulePublisher) {
        super(repository, ruleProvider, rulePublisher);
        this.appManagement = appManagement;
    }

    /**
     * 从 Nacos 拉取应用的流控规则，为每条补充机器信息后持久化并返回。
     *
     * @param app  应用名称
     * @param ip   机器 IP
     * @param port 机器端口
     * @return 流控规则实体列表结果
     */
    @GetMapping("/rules")
    @AuthAction(PrivilegeTypeEnum.READ_RULE)
    public Result<List<FlowRuleEntity>> apiQueryMachineRules(@RequestParam String app,
            @RequestParam String ip,
            @RequestParam Integer port) {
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
        if (!appManagement.isValidMachineOfApp(app, ip)) {
            return Result.ofFail(Result.CODE_ERROR, "given ip does not belong to given app");
        }
        return super.fetchAndSaveRules(app, rules -> {
            for (FlowRuleEntity entity : rules) {
                entity.setApp(app);
                entity.setIp(ip);
                entity.setPort(port);
            }
        });
    }

    /**
     * 先校验机器字段（app/ip/port 及机器与应用归属关系），再校验流控规则特有字段；
     * 返回首个错误结果，校验通过返回 null。
     *
     * @param entity 待校验的流控规则实体
     * @param <R>    结果数据类型
     * @return 错误结果，校验通过返回 null
     */
    @Override
    protected <R> Result<R> checkEntityInternal(FlowRuleEntity entity) {
        Result<R> baseResult = RuleEntityValidator.checkBaseFields(entity, appManagement);
        if (baseResult != null) {
            return baseResult;
        }
        return RuleEntityValidator.checkFlowRuleFields(entity);
    }

    /**
     * 校验通过后新增流控规则（重置 id 以便仓储生成），并推送应用的规则。
     *
     * @param entity 待新增的流控规则实体
     * @return 新增后的流控规则实体结果
     */
    @PostMapping("/rule")
    @AuthAction(PrivilegeTypeEnum.WRITE_RULE)
    public Result<FlowRuleEntity> apiAddFlowRule(@RequestBody FlowRuleEntity entity) {
        return super.addFlowRule(entity);
    }

    /**
     * 更新指定 id 的规则：仅应用非空参数，随后将应用的规则推送至 Nacos。
     * strategy != 0 时必须提供 refResource；controlBehavior 为 1 / 2 时必须提供
     * warmUpPeriodSec / maxQueueingTimeMs。
     *
     * @param param 流控规则更新参数（由 Spring MVC 自动绑定查询或表单参数）
     * @return 更新后的流控规则实体结果
     */
    @PutMapping("/save.json")
    @AuthAction(PrivilegeTypeEnum.WRITE_RULE)
    public Result<FlowRuleEntity> apiUpdateFlowRule(FlowRuleUpdateParam param) {
        if (param == null) {
            return Result.ofFail(Result.CODE_ERROR, ID_NULL_MSG);
        }
        Long id = param.getId();
        if (id == null) {
            return Result.ofFail(Result.CODE_ERROR, ID_NULL_MSG);
        }
        FlowRuleEntity entity = repository.findById(id);
        if (entity == null) {
            return Result.ofFail(Result.CODE_ERROR, "id " + id + " does not exist");
        }
        Result<FlowRuleEntity> checkResult = applyBasicUpdateFields(entity, param);
        if (checkResult != null) {
            return checkResult;
        }
        checkResult = applyStrategyUpdate(entity, param.getStrategy(), param.getRefResource());
        if (checkResult != null) {
            return checkResult;
        }
        checkResult = applyControlBehaviorUpdate(entity, param.getControlBehavior(),
                param.getWarmUpPeriodSec(), param.getMaxQueueingTimeMs());
        if (checkResult != null) {
            return checkResult;
        }
        entity.setGmtModified(new Date());
        return super.saveAndPublish(entity);
    }

    /**
     * 删除指定 id 的规则并推送应用的规则；id 不存在时直接成功返回（数据为 null）。
     *
     * @param id 规则 ID
     * @return 删除的规则 ID 结果
     */
    @DeleteMapping("/delete.json")
    @AuthAction(PrivilegeTypeEnum.DELETE_RULE)
    public Result<Long> apiDeleteFlowRule(Long id) {
        if (id == null) {
            return Result.ofFail(Result.CODE_ERROR, ID_NULL_MSG);
        }
        return super.deleteAndPublish(id);
    }

    /**
     * 校验并应用基础更新字段（app、limitApp、resource、grade、count）。
     *
     * @param entity 待更新的规则实体
     * @param param  更新参数
     * @return 校验失败时返回错误结果，通过返回 null
     */
    private Result<FlowRuleEntity> applyBasicUpdateFields(FlowRuleEntity entity, FlowRuleUpdateParam param) {
        String app = param.getApp();
        if (StringUtil.isNotBlank(app)) {
            entity.setApp(app.trim());
        }
        String limitApp = param.getLimitApp();
        if (StringUtil.isNotBlank(limitApp)) {
            entity.setLimitApp(limitApp.trim());
        }
        String resource = param.getResource();
        if (StringUtil.isNotBlank(resource)) {
            entity.setResource(resource.trim());
        }
        Integer grade = param.getGrade();
        if (grade != null) {
            if (grade != RuleConstant.FLOW_GRADE_THREAD && grade != RuleConstant.FLOW_GRADE_QPS) {
                return Result.ofFail(Result.CODE_ERROR, "grade must be 0 or 1, but " + grade + " got");
            }
            entity.setGrade(grade);
        }
        Double count = param.getCount();
        if (count != null) {
            // 与新增规则校验保持一致：阈值不能为负数
            if (count < 0) {
                return Result.ofFail(Result.CODE_ERROR, "count should be at least zero");
            }
            entity.setCount(count);
        }
        return null;
    }

    /**
     * 校验并应用流控策略及关联资源字段。
     *
     * @param entity      待更新的规则实体
     * @param strategy    流控策略
     * @param refResource 关联资源名
     * @return 校验失败时返回错误结果，通过返回 null
     */
    private Result<FlowRuleEntity> applyStrategyUpdate(FlowRuleEntity entity, Integer strategy, String refResource) {
        if (strategy == null) {
            return null;
        }
        if (strategy != RuleConstant.STRATEGY_DIRECT && strategy != RuleConstant.STRATEGY_RELATE
                && strategy != RuleConstant.STRATEGY_CHAIN) {
            return Result.ofFail(Result.CODE_ERROR, "strategy must be in [0, 1, 2], but " + strategy + " got");
        }
        entity.setStrategy(strategy);
        if (strategy != RuleConstant.STRATEGY_DIRECT) {
            if (StringUtil.isBlank(refResource)) {
                return Result.ofFail(Result.CODE_ERROR, "refResource can't be null or empty when strategy!=0");
            }
            entity.setRefResource(refResource.trim());
        }
        return null;
    }

    /**
     * 校验并应用流控效果及其关联的预热时长与排队超时时间。
     *
     * @param entity            待更新的规则实体
     * @param controlBehavior   流控效果
     * @param warmUpPeriodSec   Warm Up 预热时长（秒）
     * @param maxQueueingTimeMs 匀速排队最大超时时间（毫秒）
     * @return 校验失败时返回错误结果，通过返回 null
     */
    private Result<FlowRuleEntity> applyControlBehaviorUpdate(FlowRuleEntity entity, Integer controlBehavior,
            Integer warmUpPeriodSec, Integer maxQueueingTimeMs) {
        if (controlBehavior == null) {
            return null;
        }
        if (controlBehavior != RuleConstant.CONTROL_BEHAVIOR_DEFAULT
                && controlBehavior != RuleConstant.CONTROL_BEHAVIOR_WARM_UP
                && controlBehavior != RuleConstant.CONTROL_BEHAVIOR_RATE_LIMITER) {
            return Result.ofFail(Result.CODE_ERROR,
                    "controlBehavior must be in [0, 1, 2], but " + controlBehavior + " got");
        }
        if (controlBehavior == RuleConstant.CONTROL_BEHAVIOR_WARM_UP && warmUpPeriodSec == null) {
            return Result.ofFail(Result.CODE_ERROR, "warmUpPeriodSec can't be null when controlBehavior==1");
        }
        if (controlBehavior == RuleConstant.CONTROL_BEHAVIOR_RATE_LIMITER && maxQueueingTimeMs == null) {
            return Result.ofFail(Result.CODE_ERROR, "maxQueueingTimeMs can't be null when controlBehavior==2");
        }
        entity.setControlBehavior(controlBehavior);
        if (warmUpPeriodSec != null) {
            entity.setWarmUpPeriodSec(warmUpPeriodSec);
        }
        if (maxQueueingTimeMs != null) {
            entity.setMaxQueueingTimeMs(maxQueueingTimeMs);
        }
        return null;
    }

    /**
     * v1 流控规则更新请求参数对象，用于 Spring MVC 绑定查询/表单参数以保持既有 HTTP 协议兼容。
     *
     * @author maozi
     * @date 2026/11/22
     */
    public static class FlowRuleUpdateParam {

        /** 规则 ID。 */
        private Long id;
        /** 应用名称。 */
        private String app;
        /** 调用来源应用。 */
        private String limitApp;
        /** 资源名称。 */
        private String resource;
        /** 阈值类型：0 并发线程数，1 QPS。 */
        private Integer grade;
        /** 限流阈值。 */
        private Double count;
        /** 流控策略：0 直接，1 关联，2 链路。 */
        private Integer strategy;
        /** 关联或链路策略对应的关联资源名。 */
        private String refResource;
        /** 流控效果：0 快速失败，1 预热，2 匀速排队。 */
        private Integer controlBehavior;
        /** Warm Up 预热时长（秒）。 */
        private Integer warmUpPeriodSec;
        /** 匀速排队最大等待时间（毫秒）。 */
        private Integer maxQueueingTimeMs;

        /**
         * 获取规则 ID。
         *
         * @return 规则 ID
         */
        public Long getId() {
            return id;
        }

        /**
         * 设置规则 ID。
         *
         * @param id 规则 ID
         */
        public void setId(Long id) {
            this.id = id;
        }

        /**
         * 获取应用名称。
         *
         * @return 应用名称
         */
        public String getApp() {
            return app;
        }

        /**
         * 设置应用名称。
         *
         * @param app 应用名称
         */
        public void setApp(String app) {
            this.app = app;
        }

        /**
         * 获取调用来源应用。
         *
         * @return 调用来源应用
         */
        public String getLimitApp() {
            return limitApp;
        }

        /**
         * 设置调用来源应用。
         *
         * @param limitApp 调用来源应用
         */
        public void setLimitApp(String limitApp) {
            this.limitApp = limitApp;
        }

        /**
         * 获取资源名称。
         *
         * @return 资源名称
         */
        public String getResource() {
            return resource;
        }

        /**
         * 设置资源名称。
         *
         * @param resource 资源名称
         */
        public void setResource(String resource) {
            this.resource = resource;
        }

        /**
         * 获取阈值类型。
         *
         * @return 阈值类型
         */
        public Integer getGrade() {
            return grade;
        }

        /**
         * 设置阈值类型。
         *
         * @param grade 阈值类型
         */
        public void setGrade(Integer grade) {
            this.grade = grade;
        }

        /**
         * 获取限流阈值。
         *
         * @return 限流阈值
         */
        public Double getCount() {
            return count;
        }

        /**
         * 设置限流阈值。
         *
         * @param count 限流阈值
         */
        public void setCount(Double count) {
            this.count = count;
        }

        /**
         * 获取流控策略。
         *
         * @return 流控策略
         */
        public Integer getStrategy() {
            return strategy;
        }

        /**
         * 设置流控策略。
         *
         * @param strategy 流控策略
         */
        public void setStrategy(Integer strategy) {
            this.strategy = strategy;
        }

        /**
         * 获取关联资源名称。
         *
         * @return 关联资源名称
         */
        public String getRefResource() {
            return refResource;
        }

        /**
         * 设置关联资源名称。
         *
         * @param refResource 关联资源名称
         */
        public void setRefResource(String refResource) {
            this.refResource = refResource;
        }

        /**
         * 获取流控效果。
         *
         * @return 流控效果
         */
        public Integer getControlBehavior() {
            return controlBehavior;
        }

        /**
         * 设置流控效果。
         *
         * @param controlBehavior 流控效果
         */
        public void setControlBehavior(Integer controlBehavior) {
            this.controlBehavior = controlBehavior;
        }

        /**
         * 获取 Warm Up 预热时长（秒）。
         *
         * @return 预热时长（秒）
         */
        public Integer getWarmUpPeriodSec() {
            return warmUpPeriodSec;
        }

        /**
         * 设置 Warm Up 预热时长（秒）。
         *
         * @param warmUpPeriodSec 预热时长（秒）
         */
        public void setWarmUpPeriodSec(Integer warmUpPeriodSec) {
            this.warmUpPeriodSec = warmUpPeriodSec;
        }

        /**
         * 获取匀速排队最大等待时间（毫秒）。
         *
         * @return 最大排队等待时间（毫秒）
         */
        public Integer getMaxQueueingTimeMs() {
            return maxQueueingTimeMs;
        }

        /**
         * 设置匀速排队最大等待时间（毫秒）。
         *
         * @param maxQueueingTimeMs 最大排队等待时间（毫秒）
         */
        public void setMaxQueueingTimeMs(Integer maxQueueingTimeMs) {
            this.maxQueueingTimeMs = maxQueueingTimeMs;
        }
    }
}
