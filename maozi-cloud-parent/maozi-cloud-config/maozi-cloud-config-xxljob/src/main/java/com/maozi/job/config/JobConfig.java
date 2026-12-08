package com.maozi.job.config;

import com.maozi.job.properties.JobProperties;
import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Objects;

/**
 * XXL-Job 分布式任务调度配置
 * <p>
 * 通过 {@link JobProperties} 读取调度中心地址、执行器名称、
 * 端口、日志路径和访问令牌等参数，注册 XXL-Job 执行器实例。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Configuration
public class JobConfig {

    /** 执行器默认端口：0 表示由 XXL-Job 自动探测可用端口 */
    private static final int AUTO_DETECT_PORT = 0;

    /** 执行器默认日志保留天数：0 表示关闭定时日志清理 */
    private static final int DISABLE_LOG_CLEANUP_DAYS = 0;

    /** XXL-Job 配置属性 */
    @Resource
    private JobProperties properties;

    /**
     * 创建 XXL-Job 执行器实例
     *
     * @return 配置好的 XxlJobSpringExecutor
     */
    @Bean
    public XxlJobSpringExecutor xxlJobExecutor() {

        JobProperties.Admin admin = properties.getAdmin();
        JobProperties.Executor executor = properties.getExecutor();

        // 配置缺失时快速失败并给出明确提示，避免无默认值后的空指针难以定位
        Objects.requireNonNull(admin, "xxl.job.admin 调度中心配置缺失");
        Objects.requireNonNull(executor, "xxl.job.executor 执行器配置缺失");

        XxlJobSpringExecutor xxlJobSpringExecutor = new XxlJobSpringExecutor();
        xxlJobSpringExecutor.setAdminAddresses(admin.getAddresses());
        xxlJobSpringExecutor.setAppname(executor.getAppName());
        xxlJobSpringExecutor.setIp(executor.getIp());
        xxlJobSpringExecutor.setPort(Objects.requireNonNullElse(executor.getPort(), AUTO_DETECT_PORT));
        xxlJobSpringExecutor.setAccessToken(properties.getAccessToken());
        xxlJobSpringExecutor.setLogPath(executor.getLogPath());
        xxlJobSpringExecutor.setLogRetentionDays(
                Objects.requireNonNullElse(executor.getLogRetentionDays(), DISABLE_LOG_CLEANUP_DAYS));
        return xxlJobSpringExecutor;
    }

}
