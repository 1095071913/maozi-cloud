package com.maozi.gateway.config;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Hooks;
import reactor.netty.channel.AbortedException;

/**
 * Reactor 全局丢弃异常钩子配置
 * <p>
 * 客户端在响应发送前断连时，Reactor Netty 抛出的 {@link AbortedException} 发生在
 * {@code ErrorWebExceptionHandler} 之后且无订阅者接收。通过 {@link Hooks#onErrorDropped}
 * 将该类断连异常静默丢弃，其他丢弃异常仍以 ERROR 级别记录。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@Component
public class ReactorHooksConfiguration {

    /**
     * 在容器刷新阶段注册全局丢弃异常钩子，确保运行期所有丢弃异常均经过自定义处理
     */
    @PostConstruct
    public void registerOnErrorDroppedHook() {

        Hooks.onErrorDropped(e -> {

            // 客户端主动断连属正常现象，静默丢弃
            if (e instanceof AbortedException) {
                return;
            }

            // 其他丢弃异常保持 ERROR 记录，避免遗漏真实错误
            log.error("Operator called custom onErrorDropped", e);

        });

    }

}
