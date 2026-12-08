package com.maozi;

/**
 * 网关服务启动类
 * <p>
 * 继承 BaseApplication 以复用公共的应用启动逻辑（如 Nacos 配置加载、日志初始化等），
 * 作为 Spring Cloud Gateway 的入口点，负责请求路由、灰度发布、限流等网关核心功能。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class Application extends BaseApplication {

    /**
     * 应用程序主入口方法
     *
     * @param args 命令行启动参数
     */
    public static void main(String[] args) {
        BaseApplication.applicationRun(args);
    }

}
