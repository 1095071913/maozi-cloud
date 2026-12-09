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

import com.alibaba.csp.sentinel.dashboard.datasource.entity.rule.FlowRuleEntity;
import com.alibaba.csp.sentinel.slots.block.flow.ClusterFlowConfig;
import org.springframework.stereotype.Component;

import java.util.concurrent.atomic.AtomicLong;

/**
 * 将 {@link FlowRuleEntity} 存储在内存中。
 *
 * @author leyou
 * @date 2026/11/22
 */
@Component
public class InMemFlowRuleStore extends AbstractInMemoryRuleRepository<FlowRuleEntity> {

    /** 存储实体的静态 id 生成器。 */
    private static final AtomicLong IDS = new AtomicLong(0);

    /**
     * 使用静态计数器生成下一个自增 id。
     *
     * @return 下一个自增 id
     */
    @Override
    protected long nextId() {
        return IDS.incrementAndGet();
    }

    /**
     * 实体处于集群模式时确保其存在集群流控配置，
     * 并将规则 id 写入配置作为集群流控 id。
     *
     * @param entity 待预处理的流控规则实体
     * @return 预处理后的流控规则实体
     */
    @Override
    protected FlowRuleEntity preProcess(FlowRuleEntity entity) {
        if (entity != null && entity.isClusterMode()) {
            ClusterFlowConfig config = entity.getClusterConfig();
            if (config == null) {
                config = new ClusterFlowConfig();
                entity.setClusterConfig(config);
            }
            // 设置集群规则 id
            config.setFlowId(entity.getId());
        }
        return entity;
    }
}
