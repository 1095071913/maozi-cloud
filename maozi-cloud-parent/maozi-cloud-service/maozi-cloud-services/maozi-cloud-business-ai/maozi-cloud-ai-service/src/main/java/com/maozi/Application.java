package com.maozi;

/**
 * AI服务模块启动类
 * <p>
 * 继承自 BaseApplication，作为 AI 对话服务模块的入口类，
 * 负责初始化并启动 Spring Boot 应用程序。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class Application extends BaseApplication {

    /**
     * 应用程序主入口方法
     *
     * @param args 启动参数，由命令行传入
     */
    public static void main(String[] args) {
        BaseApplication.applicationRun(args);
    }

}
