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

import com.alibaba.csp.sentinel.Entry;
import com.alibaba.csp.sentinel.EntryType;
import com.alibaba.csp.sentinel.SphU;
import com.alibaba.csp.sentinel.concurrent.NamedThreadFactory;
import com.alibaba.csp.sentinel.context.ContextUtil;
import com.alibaba.csp.sentinel.slots.block.BlockException;
import com.alibaba.csp.sentinel.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import javax.annotation.PreDestroy;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * 演示控制器：提供用于测试 Sentinel 资源、调用链路与流量生产的示例端点。
 *
 * @author maozi
 * @date 2026/11/22
 */
@Controller
@RequestMapping(value = "/demo", produces = MediaType.APPLICATION_JSON_VALUE)
public class DemoController {

    /** 日志记录器。 */
    private static final Logger LOGGER = LoggerFactory.getLogger(DemoController.class);

    /** 首页视图名称。 */
    private static final String INDEX_VIEW_NAME = "index";

    /** 演示流量线程池名称前缀。 */
    private static final String DEMO_THREAD_PREFIX = "demo-traffic";

    /** link 接口创建的四级嵌套调用链资源名序列。 */
    private static final String[] LINK_RESOURCE_NAMES = {"head1", "head2", "head3", "head4"};

    /** 每秒毫秒数，用于将演示时长换算为流逝时间判断。 */
    private static final long MILLIS_PER_SECOND = 1000L;

    /** 慢调用模式下每次 entry 后的休眠时间（毫秒）。 */
    private static final long SLOW_CALL_SLEEP_MS = 3000L;

    /** 每次 loop/slow 请求启动的演示流量线程数，同时作为线程池的核心与最大线程数。 */
    private static final int LOOP_THREAD_COUNT = 10;

    /** 演示流量线程池空闲线程的存活时间（秒）。 */
    private static final long DEMO_KEEP_ALIVE_SECONDS = 60L;

    /** 演示流量线程池的任务队列容量。 */
    private static final int DEMO_QUEUE_CAPACITY = 100;

    /** 演示流量循环每轮之间随机暂停时长的上限（毫秒）。 */
    private static final int LOOP_PAUSE_MAX_MILLIS = 200;

    /** loop/slow 接口允许的最大演示时长（秒），防止线程池被长时间占用。 */
    private static final int MAX_LOOP_SECONDS = 600;

    /** 演示流量线程池，允许核心线程空闲超时回收，避免常驻闲置线程。 */
    private static final ExecutorService DEMO_EXECUTOR = createDemoExecutor();

    /**
     * 创建并配置演示流量线程池，开启核心线程空闲回收以使存活时间生效。
     *
     * @return 配置完成的线程池实例
     */
    private static ExecutorService createDemoExecutor() {
        ThreadPoolExecutor executor = new ThreadPoolExecutor(LOOP_THREAD_COUNT, LOOP_THREAD_COUNT,
                DEMO_KEEP_ALIVE_SECONDS, TimeUnit.SECONDS, new LinkedBlockingQueue<>(DEMO_QUEUE_CAPACITY),
                new NamedThreadFactory(DEMO_THREAD_PREFIX, true), new ThreadPoolExecutor.CallerRunsPolicy());
        executor.allowCoreThreadTimeOut(true);
        return executor;
    }

    /** 容器销毁时立即关闭演示流量线程池，避免后台线程泄漏。 */
    @PreDestroy
    public void destroy() {
        DEMO_EXECUTOR.shutdownNow();
    }

    /**
     * 返回 "index" 视图名。
     *
     * @return 视图名称
     */
    @GetMapping("/greeting")
    public String greeting() {
        return INDEX_VIEW_NAME;
    }

    /**
     * 创建四级嵌套调用链（head1 -> head2 -> head3 -> head4），每级均有 Sentinel entry。
     *
     * @return 创建调用链的结果提示
     * @throws BlockException 任一级资源被 Sentinel 限流或降级时抛出
     */
    @GetMapping("/link")
    @ResponseBody
    public String link() throws BlockException {

        // 记录已成功进入的 entry：后续任一 entry 被限流抛出异常时，在 finally 中按进入的逆序退出，避免 entry 泄漏
        Deque<Entry> enteredEntries = new ArrayDeque<>(LINK_RESOURCE_NAMES.length);
        try {
            for (String resourceName : LINK_RESOURCE_NAMES) {
                enteredEntries.push(SphU.entry(resourceName, EntryType.IN));
            }
        } finally {
            // push 为头插，出栈顺序即进入的逆序
            while (!enteredEntries.isEmpty()) {
                enteredEntries.pop().exit();
            }
        }

        return "successfully create a call link";
    }

    /**
     * 启动 10 个线程，在指定秒数内持续进入指定资源。
     *
     * @param name Sentinel 资源名称
     * @param time 演示持续时长（秒）
     * @return 启动结果提示
     */
    @GetMapping("/loop")
    @ResponseBody
    public String loop(String name, int time) {
        return startDemoTraffic(name, time, false);
    }

    /**
     * 启动 10 个线程，在指定秒数内持续进入指定资源，每次 entry 后休眠 3 秒模拟慢调用。
     *
     * @param name Sentinel 资源名称
     * @param time 演示持续时长（秒）
     * @return 启动结果提示
     */
    @GetMapping("/slow")
    @ResponseBody
    public String slow(String name, int time) {
        return startDemoTraffic(name, time, true);
    }

    /**
     * 校验参数并向演示线程池提交并发流量任务。
     *
     * @param name Sentinel 资源名称
     * @param time 演示持续时长（秒）
     * @param slow 是否模拟慢调用
     * @return 提交结果或参数错误提示
     */
    private String startDemoTraffic(String name, int time, boolean slow) {
        // 资源名为空或演示时长非法时不启动演示流量，避免无意义占用线程池
        if (StringUtil.isBlank(name) || time <= 0 || time > MAX_LOOP_SECONDS) {
            return "invalid param: name can't be empty, time should be in (0, " + MAX_LOOP_SECONDS + "]";
        }

        for (int i = 0; i < LOOP_THREAD_COUNT; i++) {
            DEMO_EXECUTOR.execute(new RunTask(name, time, slow));
        }
        return "successfully create a loop thread";
    }

    /**
     * 在独立 context 中持续进入 Sentinel 资源直至时长耗尽的任务。
     *
     * @author maozi
     * @date 2026/11/22
     */
    private static final class RunTask implements Runnable {
        /** 任务持续运行的秒数。 */
        private final int time;
        /** 待进入的 Sentinel 资源名。 */
        private final String name;
        /** 是否在每次 entry 后休眠 3 秒以模拟慢调用。 */
        private final boolean slow;

        /**
         * 构造在指定秒数内进入指定资源的任务，慢调用模式下每次 entry 休眠 3 秒。
         *
         * @param name 待进入的 Sentinel 资源名
         * @param time 任务持续运行秒数
         * @param slow 是否模拟慢调用
         */
        private RunTask(String name, int time, boolean slow) {
            super();
            this.time = time;
            this.name = name;
            this.slow = slow;
        }

        /**
         * 进入以起始时间戳命名的 context，循环进入资源（慢调用模式下休眠 3 秒，
         * 每轮之间最多暂停 200ms）直至时长耗尽。
         */
        @Override
        public void run() {
            long startTime = System.currentTimeMillis();
            ContextUtil.enter(String.valueOf(startTime));

            // 缓存当前线程与线程本地随机数生成器，避免循环与异常处理中重复获取
            Thread currentThread = Thread.currentThread();
            ThreadLocalRandom random = ThreadLocalRandom.current();

            // 任务运行期间无论是否异常，都在 finally 中退出 Sentinel 上下文，避免上下文残留到线程池复用线程
            try {
                boolean stop = false;
                while (!stop) {
                    long now = System.currentTimeMillis();
                    if (now - startTime > time * MILLIS_PER_SECOND) {
                        break;
                    }
                    Entry entry = null;
                    try {
                        entry = SphU.entry(name);
                        if (slow) {
                            TimeUnit.MILLISECONDS.sleep(SLOW_CALL_SLEEP_MS);
                        }

                    } catch (InterruptedException e) {
                        currentThread.interrupt();
                        stop = true;
                    } catch (Exception e) {
                        // 进入演示资源被限流或系统异常：保留堆栈便于观察
                        LOGGER.warn("Demo task entry error, resource: {}", name, e);
                    } finally {
                        if (entry != null) {
                            entry.exit();
                        }
                    }
                    if (stop) {
                        break;
                    }
                    try {
                        TimeUnit.MILLISECONDS.sleep(random.nextInt(LOOP_PAUSE_MAX_MILLIS));
                    } catch (InterruptedException e) {
                        currentThread.interrupt();
                        stop = true;
                        LOGGER.warn("Demo loop task interrupted", e);
                    }
                }
            } finally {
                ContextUtil.exit();
            }
        }
    }

}
