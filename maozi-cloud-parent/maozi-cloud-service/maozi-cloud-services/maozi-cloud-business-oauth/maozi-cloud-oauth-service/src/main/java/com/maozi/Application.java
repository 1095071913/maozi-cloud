package com.maozi;

/**
 * OAuth认证授权服务启动类
 * <p>
 * 作为OAuth2认证授权微服务的入口，负责启动Spring Boot应用。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class Application extends BaseApplication {

    /**
     * 应用程序主入口方法
     *
     * @param args 启动参数
     */
    public static void main(String[] args) {
        BaseApplication.applicationRun(args);
    }

}
