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
package com.alibaba.csp.sentinel.dashboard.repository.rule;

import com.alibaba.csp.sentinel.dashboard.datasource.entity.rule.RuleEntity;
import com.alibaba.csp.sentinel.dashboard.discovery.MachineInfo;
import com.alibaba.csp.sentinel.util.AssertUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 规则实体的内存仓储抽象基类，按 id、机器与应用三个维度索引。
 *
 * @param <T> 规则实体类型
 * @author leyou
 * @date 2026/11/22
 */
public abstract class AbstractInMemoryRuleRepository<T extends RuleEntity> implements RuleRepository<T, Long> {

    /** 集合初始化的默认容量。 */
    private static final int INITIAL_CAPACITY = 16;

    /** 按机器分组的规则（{@code <machine, <id, rule>>}）。 */
    private final Map<MachineInfo, Map<Long, T>> machineRules = new ConcurrentHashMap<>(INITIAL_CAPACITY);
    /** 按规则 id 索引的全部规则（{@code <id, rule>}）。 */
    private final Map<Long, T> allRules = new ConcurrentHashMap<>(INITIAL_CAPACITY);

    /** 按应用名分组的规则（{@code <app, <id, rule>>}）。 */
    private final Map<String, Map<Long, T>> appRules = new ConcurrentHashMap<>(INITIAL_CAPACITY);

    /**
     * 保存给定实体，无 id 时自动分配；经 {@link #preProcess} 处理后非空则写入三个索引，
     * 否则跳过存储并返回 {@code null}。
     *
     * @param entity 待保存的规则实体
     * @return 处理并保存后的实体，入参或预处理结果为 {@code null} 时返回 {@code null}
     */
    @Override
    public T save(T entity) {
        if (entity == null) {
            return null;
        }
        if (entity.getId() == null) {
            entity.setId(nextId());
        }
        T processedEntity = preProcess(entity);
        if (processedEntity != null) {
            Long entityId = processedEntity.getId();
            String app = processedEntity.getApp();
            allRules.put(entityId, processedEntity);
            machineRules.computeIfAbsent(MachineInfo.of(app, processedEntity.getIp(),
                            processedEntity.getPort()), e -> new ConcurrentHashMap<>(INITIAL_CAPACITY))
                .put(entityId, processedEntity);
            appRules.computeIfAbsent(app, v -> new ConcurrentHashMap<>(INITIAL_CAPACITY))
                    .put(entityId, processedEntity);
        }

        return processedEntity;
    }

    /**
     * 用给定列表全量替换已存规则：先清空三个索引中的既有规则，
     * 再逐条调用 {@link #save} 保存；入参为 {@code null} 时返回空列表。
     *
     * @param rules 待保存的规则列表
     * @return 保存后的规则列表
     */
    @Override
    public List<T> saveAll(List<T> rules) {
        allRules.clear();
        machineRules.clear();
        appRules.clear();

        if (rules == null) {
            return new ArrayList<>();
        }
        List<T> savedRules = new ArrayList<>(rules.size());
        for (T rule : rules) {
            savedRules.add(save(rule));
        }
        return savedRules;
    }

    /**
     * 从三个索引中移除指定 id 的规则并返回该规则，
     * id 为 {@code null} 或不存在时返回 {@code null}。
     *
     * @param id 待删除的规则 id
     * @return 被移除的规则实体，不存在时返回 {@code null}
     */
    @Override
    public T delete(Long id) {
        if (id == null) {
            return null;
        }
        T entity = allRules.remove(id);
        if (entity != null) {
            String app = entity.getApp();
            Map<Long, T> appRuleMap = appRules.get(app);
            if (appRuleMap != null) {
                appRuleMap.remove(id);
            }
            // 与应用索引一致，机器索引在整体替换或清空（saveAll/clearAll）并发时可能不存在，需判空防止 NPE
            Map<Long, T> machineRuleMap = machineRules.get(MachineInfo.of(app, entity.getIp(), entity.getPort()));
            if (machineRuleMap != null) {
                machineRuleMap.remove(id);
            }
        }
        return entity;
    }

    /**
     * 查询指定 id 的规则。
     *
     * @param id 规则 id
     * @return 对应 id 的规则实体，id 为 {@code null} 或不存在时返回 {@code null}
     */
    @Override
    public T findById(Long id) {
        if (id == null) {
            return null;
        }
        return allRules.get(id);
    }

    /**
     * 查询绑定到指定机器的全部规则。
     *
     * @param machineInfo 机器信息
     * @return 该机器对应的规则列表，入参为 {@code null} 或无规则时返回空列表
     */
    @Override
    public List<T> findAllByMachine(MachineInfo machineInfo) {
        if (machineInfo == null) {
            return new ArrayList<>();
        }
        Map<Long, T> entities = machineRules.get(machineInfo);
        if (entities == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(entities.values());
    }

    /**
     * 查询指定应用的全部规则。
     *
     * @param appName 应用名，不能为空
     * @return 该应用的规则列表，应用不存在时返回空列表
     * @throws IllegalArgumentException {@code appName} 为空时抛出
     */
    @Override
    public List<T> findAllByApp(String appName) {
        AssertUtil.notEmpty(appName, "appName cannot be empty");
        Map<Long, T> entities = appRules.get(appName);
        if (entities == null) {
            return new ArrayList<>();
        }
        return new ArrayList<>(entities.values());
    }

    /** 清空三个索引中的全部规则。 */
    public void clearAll() {
        allRules.clear();
        machineRules.clear();
        appRules.clear();
    }

    /**
     * 供子类在实体存储前进行转换或校验的钩子方法，默认原样返回；
     * 返回 {@code null} 表示跳过存储。
     *
     * @param entity 待预处理的规则实体
     * @return 预处理后的规则实体，返回 {@code null} 则跳过存储
     */
    protected T preProcess(T entity) {
        return entity;
    }

    /**
     * 获取下一个未使用的规则 id；子类实现需保证并发安全与唯一性。
     *
     * @return 下一个未使用的 id
     */
    protected abstract long nextId();
}
