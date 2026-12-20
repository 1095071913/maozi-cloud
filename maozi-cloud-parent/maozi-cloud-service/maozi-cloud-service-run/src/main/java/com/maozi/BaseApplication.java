package com.maozi;

import cn.hutool.extra.spring.SpringUtil;
import com.maozi.common.LogUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.constant.SpringPropertyConstants;
import com.maozi.common.constant.SymbolConstants;
import com.maozi.common.context.ApplicationEnvironmentContext;
import com.maozi.common.context.VersionContext;
import com.maozi.common.enums.EnvironmentTypeEnum;
import com.maozi.common.spi.ConfigInitializer;
import com.maozi.exception.ApplicationBootstrapException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.Banner.Mode;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.context.WebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternResolver;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.net.URISyntaxException;
import java.net.URL;
import java.security.CodeSource;
import java.security.ProtectionDomain;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 应用启动基类
 * <p>
 * 微服务统一启动基类，负责初始化运行环境、应用名、日志等基础启动参数；
 * 启动前扫描 {@code META-INF/run/config/*.properties} 登记的 {@link ConfigInitializer} 写入组件配置，
 * 并安装 {@link BannerFilterPrintStream} 统一过滤通过 {@link #addBannerFilter(String)} 注册的启动 banner。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Slf4j
@SpringBootApplication
@Import({SpringUtil.class})
@DependsOn({ApplicationEnvironmentContext.CLASS_NAME})
public class BaseApplication {

    /** 运行时配置初始化器扫描模式：classpath（含 JAR 内）META-INF/run/config 下所有 .properties 文件，每行以实现类全路径为 key 登记 */
    private static final String CONFIG_LOCATION_PATTERN = "classpath*:META-INF/run/config/*.properties";

    /** 构建产物目录名集合，目录运行时往上跳过这些目录以推导项目根目录名 */
    private static final Set<String> BUILD_DIR_NAMES = Set.of(
            "target", "build", "classes", "bin", "java", "main", "test");

    /** banner 过滤特征列表，由各组件模块在配置初始化阶段注册，{@link BannerFilterPrintStream} 过滤时实时读取 */
    private static final CopyOnWriteArrayList<String> BANNER_FILTERS = new CopyOnWriteArrayList<>();

    /** 启动日志 Map 初始容量 */
    private static final int START_LOG_INITIAL_CAPACITY = 8;

    /** 环境变量名：运行环境 */
    private static final String APPLICATION_ENVIRONMENT_ENV = "APPLICATION_ENVIRONMENT";

    /** 属性键：应用版本 */
    private static final String APPLICATION_VERSION_KEY = "application.version";

    /** 环境变量名：应用版本 */
    private static final String APPLICATION_VERSION_ENV = "APPLICATION_VERSION";

    /** 项目名统一前缀 */
    private static final String PROJECT_PREFIX = "maozi-cloud";

    /** 项目简称截取时去除的尾部字符数（服务名去掉统一前缀后截掉末尾该长度字符） */
    private static final int PROJECT_NAME_SUFFIX_LENGTH = 9;

    /** 属性键：项目简称 */
    private static final String PROJECT_ABBREVIATION_KEY = "application-project-abbreviation";

    /** 属性键：是否输出启动信息日志 */
    private static final String LOG_STARTUP_INFO_KEY = "spring.main.log-startup-info";

    /** 属性键：是否允许循环依赖 */
    private static final String ALLOW_CIRCULAR_REFERENCES_KEY = "spring.main.allow-circular-references";

    /** 属性键：根日志级别 */
    private static final String LOGGING_LEVEL_ROOT_KEY = "logging.level.root";

    /** 日志级别：错误 */
    private static final String LOG_LEVEL_ERROR = "ERROR";

    /** 属性键：com.maozi 包日志级别 */
    private static final String LOGGING_LEVEL_PROJECT_KEY = "logging.level.com.maozi";

    /** 日志级别：信息 */
    private static final String LOG_LEVEL_INFO = "INFO";

    /** 属性键：日志输出方式 */
    private static final String LOGGING_APPENDER_KEY = "logging.appender";

    /** 日志输出方式：异步文件 */
    private static final String APPENDER_ASYNC_FILE = "ASYNC_FILE";

    /** 日志输出方式：异步控制台 */
    private static final String APPENDER_ASYNC_CONSOLE = "ASYNC_CONSOLE";

    /** 属性键：日志文件路径 */
    private static final String LOGGING_FILE_NAME_KEY = "logging.file.name";

    /** 日志文件路径值：按服务名输出到 logs 目录（占位符由日志系统解析） */
    private static final String LOGGING_FILE_NAME_VALUE = "logs/${spring.application.name}.log";

    /** jar 包文件后缀 */
    private static final String JAR_SUFFIX = ".jar";

    /** 应用启动入口方法名 */
    private static final String MAIN_METHOD_NAME = "main";

    /** Windows 路径盘符分隔符所在下标（如 /C:/path 中冒号位于下标 2） */
    private static final int WINDOWS_DRIVE_SEPARATOR_INDEX = 2;

    /**
     * 应用启动入口方法
     * <p>
     * 依次安装 banner 过滤流、初始化系统属性与 SPI 组件配置后启动 Spring Boot 应用，
     * 记录启动耗时与实际服务端口；启动失败时记录错误日志并退出进程。
     * </p>
     *
     * @param args 命令行参数
     */
    protected static void applicationRun(String[] args) {

        // 安装 banner 过滤流、初始化基础系统属性并加载 SPI 运行时配置
        initBannerFilter();

        initProperties();

        initFileProperties();

        Map<String, String> logs = new LinkedHashMap<>(START_LOG_INITIAL_CAPACITY);

        long begin = System.currentTimeMillis();

        SpringApplicationBuilder builder = new SpringApplicationBuilder(BaseApplication.class);

        try {

            // 启动应用并记录初始化耗时
            ConfigurableApplicationContext context = builder.bannerMode(Mode.OFF).run(args);
            logs.put(LogTagConstants.INIT_TIME, (System.currentTimeMillis() - begin) + LogTagConstants.RT_UNIT);

            // Web 应用记录实际服务端口
            if (context instanceof WebServerApplicationContext webServerContext) {
                int actualPort = webServerContext.getWebServer().getPort();
                logs.put(LogTagConstants.SERVICE_PORT, Integer.toString(actualPort));
            }

            LogUtils.info(log, logs);

        } catch (Exception e) {

            // 记录错误日志并退出进程
            LogUtils.error(log, logs, e);

            System.exit(1);

        }

    }

    /**
     * 安装启动 banner 过滤输出流
     * <p>
     * 将标准输出包装为 {@link BannerFilterPrintStream}；已安装时跳过，
     * 保证全局仅一层包装（多层嵌套会绕过内层过滤）。
     * </p>
     */
    private static void initBannerFilter() {

        PrintStream stdout = System.out;
        if (!(stdout instanceof BannerFilterPrintStream)) {
            System.setOut(new BannerFilterPrintStream(stdout, BANNER_FILTERS));
        }

    }

    /**
     * 注册启动 banner 过滤特征
     * <p>
     * 由各组件模块（如 Dubbo、SnailJob 配置模块）在配置初始化阶段调用，
     * 注册后标准输出中含该特征片段的内容将被 {@link BannerFilterPrintStream} 整体丢弃。
     * 特征重复注册或为空时忽略。
     * </p>
     *
     * @param flag banner 特征片段
     */
    public static void addBannerFilter(String flag) {

        if (StringUtils.isEmpty(flag)) {
            return;
        }

        // 使用 CopyOnWriteArrayList 原子去重写入，消除先判重再写入的竞态窗口
        BANNER_FILTERS.addIfAbsent(flag);

    }

    /**
     * 初始化系统属性
     * <p>
     * 按“系统属性 → 环境变量 → 默认值”的优先级解析运行环境与应用版本，推导应用名及项目简称，
     * 并写入循环依赖与日志配置（本地环境使用异步控制台，非本地环境使用异步文件）。
     * </p>
     *
     * @throws ApplicationBootstrapException 应用名读取失败或格式不合法时抛出
     */
    private static void initProperties() {

        Properties properties = System.getProperties();

        String localEnvironment = EnvironmentTypeEnum.LOCAL.getDesc();

        // 解析运行环境：系统属性 > 环境变量 > 默认本地环境
        String environment = properties.getProperty(SpringPropertyConstants.APPLICATION_ENVIRONMENT);
        if (StringUtils.isEmpty(environment)) {
            environment = System.getenv(APPLICATION_ENVIRONMENT_ENV);
            if (StringUtils.isEmpty(environment)) {
                environment = localEnvironment;
            }
            properties.setProperty(SpringPropertyConstants.APPLICATION_ENVIRONMENT, environment);
        }

        // 解析应用版本：系统属性 > 环境变量 > 默认版本号
        String version = properties.getProperty(APPLICATION_VERSION_KEY);
        if (StringUtils.isEmpty(version)) {
            version = System.getenv(APPLICATION_VERSION_ENV);
            if (StringUtils.isEmpty(version)) {
                version = VersionContext.APPLICATION_DEFAULT_VERSION;
            }
            properties.setProperty(APPLICATION_VERSION_KEY, version);
        }

        // 推导应用名并截取项目简称，服务名读取失败或格式不符时终止启动
        String applicationName = getApplicationName();
        if (StringUtils.isEmpty(applicationName)) {
            throw new ApplicationBootstrapException("服务名读取失败");
        }
        String applicationProjectAbbreviation = applicationName.replace(PROJECT_PREFIX, SymbolConstants.EMPTY);

        // 截取前先校验长度：服务名须形如 maozi-cloud-{项目简称}-service，否则截取项目简称会越界
        int abbreviationLength = applicationProjectAbbreviation.length();
        if (abbreviationLength <= PROJECT_NAME_SUFFIX_LENGTH) {
            throw new ApplicationBootstrapException(
                    "服务名格式非法，应形如 maozi-cloud-{项目简称}-service：" + applicationName);
        }

        applicationProjectAbbreviation = applicationProjectAbbreviation.substring(0,
                abbreviationLength - PROJECT_NAME_SUFFIX_LENGTH);

        // 设置应用名、项目简称及基础启动参数（统一通过 setProperty 写入字符串值，遵循 Properties 契约）
        properties.setProperty(SpringPropertyConstants.SPRING_APPLICATION_NAME, applicationName);
        properties.setProperty(PROJECT_ABBREVIATION_KEY, applicationProjectAbbreviation);

        properties.setProperty(LOG_STARTUP_INFO_KEY, Boolean.FALSE.toString());
        properties.setProperty(ALLOW_CIRCULAR_REFERENCES_KEY, Boolean.TRUE.toString());

        // 设置日志级别：根日志 ERROR，项目包 INFO
        properties.setProperty(LOGGING_LEVEL_ROOT_KEY, LOG_LEVEL_ERROR);
        properties.setProperty(LOGGING_LEVEL_PROJECT_KEY, LOG_LEVEL_INFO);

        // 本地环境输出异步控制台日志，非本地环境输出异步文件日志
        if (Objects.equals(environment, localEnvironment)) {
            properties.setProperty(LOGGING_APPENDER_KEY, APPENDER_ASYNC_CONSOLE);
        } else {
            properties.setProperty(LOGGING_APPENDER_KEY, APPENDER_ASYNC_FILE);
            properties.setProperty(LOGGING_FILE_NAME_KEY, LOGGING_FILE_NAME_VALUE);
        }

    }

    /**
     * 加载并执行运行时配置初始化器
     * <p>
     * 扫描 classpath 下 {@code META-INF/run/config/*.properties}，
     * 实例化登记的 {@link ConfigInitializer} 实现类并依次写入系统属性。
     * </p>
     *
     * @throws ApplicationBootstrapException 加载或执行配置初始化器失败时抛出
     */
    private static void initFileProperties() {

        Properties properties = System.getProperties();

        ResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        try {
            // 扫描配置登记文件，逐个实例化并执行登记的初始化器
            Resource[] resources = resolver.getResources(CONFIG_LOCATION_PATTERN);
            for (Resource resource : resources) {
                Properties registrations = new Properties();
                try (InputStream inputStream = resource.getInputStream()) {
                    registrations.load(inputStream);
                }
                for (String className : registrations.stringPropertyNames()) {
                    ConfigInitializer initializer = instantiateInitializer(className);
                    initializer.initialize(properties);
                }
            }
        } catch (ApplicationBootstrapException e) {
            // 保留原始启动异常与精确错误提示，避免被兜底分支二次包装
            throw e;
        } catch (IOException e) {
            throw new ApplicationBootstrapException(
                    "加载运行时配置初始化器失败：" + CONFIG_LOCATION_PATTERN, e);
        } catch (Exception e) {
            throw new ApplicationBootstrapException("执行运行时配置初始化器失败", e);
        }

    }

    /**
     * 实例化配置初始化器
     *
     * @param className 实现类全路径
     * @return 配置初始化器实例
     * @throws ApplicationBootstrapException 反射加载或实例化失败时抛出
     */
    private static ConfigInitializer instantiateInitializer(String className) {
        try {
            Class<?> clazz = Class.forName(className.trim());
            return (ConfigInitializer) clazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            throw new ApplicationBootstrapException("实例化配置初始化器失败：" + className, e);
        }
    }

    /**
     * 获取应用名称
     *
     * @return 应用名称（jar 运行取文件名去 {@code .jar} 后缀，目录运行向上推导项目根目录名）；无法定位时返回 null
     */
    public static String getApplicationName() {
        Class<?> mainClass = findMainClass();
        if (mainClass == null) {
            return null;
        }

        File codeLocation = getCodeLocation(mainClass);
        if (codeLocation == null) {
            return null;
        }

        String name = codeLocation.getName();

        // jar 包：直接取文件名去掉 .jar
        if (name.endsWith(JAR_SUFFIX)) {
            return name.substring(0, name.length() - JAR_SUFFIX.length());
        }

        // 目录：往上跳过构建目录，取项目根目录名
        return deriveProjectName(codeLocation);
    }

    /**
     * 从线程栈中找到 main 方法所在的类
     *
     * @return main 方法所在的类；线程栈中无 main 方法或类加载失败时返回 {@code null}
     */
    private static Class<?> findMainClass() {
        for (StackTraceElement element : Thread.currentThread().getStackTrace()) {
            if (MAIN_METHOD_NAME.equals(element.getMethodName())) {
                String className = element.getClassName();
                try {
                    return Class.forName(className);
                } catch (ClassNotFoundException e) {
                    log.error("main class not loadable: {}", className, e);
                }
            }
        }
        return null;
    }

    /**
     * 从目录往上推导项目根目录名
     *
     * @param dir 启动类所在的目录
     * @return 自下而上第一个非构建产物目录的名称；
     *         祖先均为构建产物目录时返回 dir 自身名称，
     *         dir 为 {@code null} 时返回 {@code null}
     */
    private static String deriveProjectName(File dir) {
        File current = dir;
        while (current != null) {
            String name = current.getName();
            if (!isBuildDir(name.toLowerCase(Locale.ROOT))) {
                return name;
            }
            current = current.getParentFile();
        }

        if (dir != null) {
            return dir.getName();
        }

        return null;
    }

    /**
     * 获取类所在的代码路径
     * <p>
     * Location 形如 jar 包（含 Spring Boot 3 的 nested jar）时，截取其中的 jar 文件路径；
     * 否则视为 IDE/目录运行场景，直接将 Location 转为文件。
     * </p>
     *
     * @param clazz 目标类
     * @return 类所在的 jar 文件或目录；无法获取代码来源时返回 null
     * @throws ApplicationBootstrapException 目录运行场景解析代码路径 URI 失败时抛出
     */
    private static File getCodeLocation(Class<?> clazz) {
        ProtectionDomain domain = clazz.getProtectionDomain();
        CodeSource codeSource = domain.getCodeSource();
        if (codeSource == null) {
            return null;
        }

        URL location = codeSource.getLocation();
        if (location == null) {
            return null;
        }

        String urlStr = location.toString();

        // 场景1：jar 包运行（包括传统 jar 和 Spring Boot 3 nested jar），
        // 形如 jar:file:/path/to/app.jar!/ 或 jar:nested:/path/to/app.jar/!BOOT-INF/classes/!/
        int jarEndIndex = urlStr.indexOf(JAR_SUFFIX);
        if (jarEndIndex != -1) {
            // 截取 URL 开头至 .jar 结束（含 .jar）的部分
            String beforeJar = urlStr.substring(0, jarEndIndex + JAR_SUFFIX.length());
            // 找到最后一个冒号的位置，跳过协议前缀
            int colonIndex = beforeJar.lastIndexOf(SymbolConstants.COLON_CHAR);
            if (colonIndex != -1) {
                String path = beforeJar.substring(colonIndex + 1);
                // 处理 Windows 路径可能出现的前导 /
                if (path.startsWith(SymbolConstants.SLASH) && path.length() > WINDOWS_DRIVE_SEPARATOR_INDEX
                        && path.charAt(WINDOWS_DRIVE_SEPARATOR_INDEX) == SymbolConstants.COLON_CHAR) {
                    path = path.substring(1);
                }
                return new File(path);
            }
        }

        // 场景2：IDE/目录运行，直接用 URI
        try {
            return new File(location.toURI());
        } catch (URISyntaxException e) {
            throw new ApplicationBootstrapException("解析代码路径 URI 失败：" + location, e);
        }
    }

    /**
     * 判断给定目录名是否为构建产物目录（target、build、classes、bin、java、main、test）
     *
     * @param name 目录名（已转小写）
     * @return 是构建产物目录返回 true
     */
    private static boolean isBuildDir(String name) {
        return BUILD_DIR_NAMES.contains(name);
    }

}
