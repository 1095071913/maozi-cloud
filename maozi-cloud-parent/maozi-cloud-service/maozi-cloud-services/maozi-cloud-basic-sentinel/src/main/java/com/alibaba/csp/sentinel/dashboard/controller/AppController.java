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

import com.alibaba.csp.sentinel.dashboard.discovery.AppInfo;
import com.alibaba.csp.sentinel.dashboard.discovery.AppManagement;
import com.alibaba.csp.sentinel.dashboard.discovery.MachineInfo;
import com.alibaba.csp.sentinel.dashboard.domain.Result;
import com.alibaba.csp.sentinel.dashboard.domain.vo.MachineInfoVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 控制台的应用与机器查询、机器移除控制器。
 *
 * @author Carpenter Lee
 * @date 2026/11/22
 */
@RestController
@RequestMapping(value = "/app")
public class AppController {

    /** 应用与机器注册表。 */
    private final AppManagement appManagement;

    /**
     * 注入应用与机器注册表。
     *
     * @param appManagement 应用与机器注册表
     */
    public AppController(AppManagement appManagement) {
        this.appManagement = appManagement;
    }

    /**
     * 获取全部已注册应用的名称列表。
     *
     * @return 应用名称列表结果
     */
    @GetMapping("/names.json")
    public Result<List<String>> queryApps() {
        return Result.ofSuccess(appManagement.getAppNames());
    }

    /**
     * 获取全部应用的简要信息，按应用名排序。
     *
     * @return 按应用名排序后的应用简要信息列表结果
     */
    @GetMapping("/briefinfos.json")
    public Result<List<AppInfo>> queryAppInfos() {
        List<AppInfo> list = new ArrayList<>(appManagement.getBriefApps());
        list.sort(Comparator.comparing(AppInfo::getApp));
        return Result.ofSuccess(list);
    }

    /**
     * 获取指定应用的机器列表（按 app/ip/port 排序）；应用不存在时成功返回（数据为 null）。
     *
     * @param app 应用名称
     * @return 机器视图对象列表结果
     */
    @GetMapping(value = "/{app}/machines.json")
    public Result<List<MachineInfoVO>> getMachinesByApp(@PathVariable("app") String app) {
        AppInfo appInfo = appManagement.getDetailApp(app);
        if (appInfo == null) {
            return Result.ofSuccess(null);
        }
        List<MachineInfo> list = new ArrayList<>(appInfo.getMachines());
        list.sort(Comparator.comparing(MachineInfo::getApp).thenComparing(MachineInfo::getIp)
                .thenComparingInt(MachineInfo::getPort));
        return Result.ofSuccess(MachineInfoVO.fromMachineInfoList(list));
    }

    /**
     * 从注册表移除 app/ip/port 标识的机器；应用不存在时成功返回（数据为 null），
     * 移除失败返回 code 1。
     *
     * @param app  应用名称
     * @param ip   机器 IP
     * @param port 机器端口
     * @return 移除操作结果
     */
    @PostMapping(value = "/{app}/machine/remove.json")
    public Result<String> removeMachineById(
            @PathVariable("app") String app,
            @RequestParam(name = "ip") String ip,
            @RequestParam(name = "port") int port) {
        AppInfo appInfo = appManagement.getDetailApp(app);
        if (appInfo == null) {
            return Result.ofSuccess(null);
        }
        if (appManagement.removeMachine(app, ip, port)) {
            return Result.ofSuccessMsg(Result.DEFAULT_SUCCESS_MSG);
        }
        return Result.ofFail(Result.CODE_FAIL, "remove failed");
    }
}
