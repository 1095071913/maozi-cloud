package com.maozi.db.config;

import com.maozi.common.constant.SymbolConstants;
import jakarta.annotation.Nonnull;
import org.springframework.beans.BeansException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.context.EnvironmentAware;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.regex.Pattern;

/**
 * 数据库自动初始化处理器（基于 {@link BeanFactoryPostProcessor}）
 * <p>
 * 在所有 Bean 实例化之前执行（此时 {@link Environment} 已含 Nacos 远程配置，且不会触发
 * {@code @Configuration} 类提前实例化），检测目标 MySQL 数据库并在缺失时自动创建
 * （字符集 utf8mb4，排序规则 utf8mb4_general_ci），确保 DataSource 与 Flyway 初始化时库已存在。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Component
public class DatabaseInitBeanFactoryPostProcessor implements BeanFactoryPostProcessor, EnvironmentAware {

    /** 数据源 URL 配置键 */
    private static final String DATASOURCE_URL = "spring.datasource.url";

    /** 数据源用户名配置键 */
    private static final String DATASOURCE_USERNAME = "spring.datasource.username";

    /** 数据源密码配置键 */
    private static final String DATASOURCE_PASSWORD = "spring.datasource.password";

    /** JDBC MySQL 前缀 */
    private static final String JDBC_MYSQL_PREFIX = "jdbc:mysql://";

    /** 合法数据库名标识符（DDL 拼接前校验用，预编译） */
    private static final Pattern VALID_DB_NAME_PATTERN = Pattern.compile("[A-Za-z0-9_-]+");

    /** Spring 环境上下文，用于读取数据源配置 */
    private Environment environment;

    /**
     * 注入 Spring 环境上下文
     *
     * @param environment Spring 环境对象
     */
    @Override
    public void setEnvironment(@Nonnull Environment environment) {
        this.environment = environment;
    }

    /**
     * 在 Bean 工厂后处理阶段检测目标 MySQL 数据库，不存在则自动创建
     * <p>
     * 仅处理 {@code jdbc:mysql://} 数据源且已配置用户名与库名的场景，其余情况直接跳过。
     * </p>
     *
     * @param beanFactory Bean 工厂（未使用，由 Spring 框架传入）
     * @throws BeansException Spring BeanFactory 后处理契约声明异常
     * @throws IllegalArgumentException 数据库名称未通过白名单校验时抛出
     * @throws IllegalStateException 连接 MySQL 或执行检查/建库语句失败时抛出
     */
    @Override
    public void postProcessBeanFactory(@Nonnull ConfigurableListableBeanFactory beanFactory) throws BeansException {

        String url = environment.getProperty(DATASOURCE_URL);
        String username = environment.getProperty(DATASOURCE_USERNAME);
        String password = environment.getProperty(DATASOURCE_PASSWORD, SymbolConstants.EMPTY);

        // 非 MySQL 数据源或未配置时跳过
        if (url == null || !url.startsWith(JDBC_MYSQL_PREFIX) || username == null) {
            return;
        }

        String dbName = extractDatabaseName(url);
        if (dbName == null || dbName.isBlank()) {
            return;
        }

        String serverUrl = buildServerUrl(url);

        // 连接到 MySQL 服务器（不指定具体数据库），用于检查和创建数据库
        try (Connection connection = DriverManager.getConnection(serverUrl, username, password)) {

            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = ?")) {
                ps.setString(1, dbName);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        // 数据库不存在，自动创建
                        createDatabase(connection, dbName);
                    }
                }
            }

        } catch (SQLException e) {
            throw new IllegalStateException("数据库初始化失败: " + dbName, e);
        }

    }

    /**
     * 创建目标数据库（utf8mb4 字符集、utf8mb4_general_ci 排序规则）
     * <p>
     * JDBC 不支持 DDL 库名标识符参数化，拼接前通过 {@link #VALID_DB_NAME_PATTERN}
     * 白名单校验（仅放行字母、数字、下划线与连字符）以防 SQL 注入。
     * </p>
     *
     * @param connection 数据库连接
     * @param dbName 数据库名称
     * @throws IllegalArgumentException 数据库名称未通过白名单校验时抛出
     * @throws SQLException 执行建库语句失败时抛出
     */
    @SuppressWarnings("java:S2077")
    private void createDatabase(Connection connection, String dbName) throws SQLException {

        if (!VALID_DB_NAME_PATTERN.matcher(dbName).matches()) {
            throw new IllegalArgumentException("非法数据库名称: " + dbName);
        }

        try (Statement createStmt = connection.createStatement()) {
            createStmt.executeUpdate("CREATE DATABASE `" + dbName
                    + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci");
        }

    }

    /**
     * 从 JDBC URL 中提取数据库名称
     * <p>
     * 示例：{@code jdbc:mysql://localhost:3306/my_db?useUnicode=true} → {@code my_db}
     * </p>
     *
     * @param url JDBC URL
     * @return 数据库名称；URL 中未找到路径分隔符时返回 {@code null}
     */
    private String extractDatabaseName(String url) {
        int dbStart = url.indexOf(SymbolConstants.SLASH_CHAR, JDBC_MYSQL_PREFIX.length());
        if (dbStart < 0) {
            return null;
        }
        int paramStart = url.indexOf(SymbolConstants.QUESTION_MARK_CHAR, dbStart);
        if (paramStart > 0) {
            return url.substring(dbStart + 1, paramStart);
        }
        return url.substring(dbStart + 1);
    }

    /**
     * 构建 MySQL 服务器连接 URL（不含数据库名）
     * <p>
     * 示例：{@code jdbc:mysql://localhost:3306/my_db?useUnicode=true}
     * → {@code jdbc:mysql://localhost:3306/?useUnicode=true}
     * </p>
     *
     * @param url 原始 JDBC URL
     * @return 服务器级别连接 URL
     */
    private String buildServerUrl(String url) {
        int dbStart = url.indexOf(SymbolConstants.SLASH_CHAR, JDBC_MYSQL_PREFIX.length());
        int paramStart = url.indexOf(SymbolConstants.QUESTION_MARK_CHAR, dbStart);
        if (paramStart > 0) {
            return url.substring(0, dbStart + 1) + url.substring(paramStart);
        }
        return url.substring(0, dbStart + 1);
    }
}
