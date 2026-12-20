package com.maozi.mvc.config.aop;

import com.maozi.common.ObjectUtils;
import com.maozi.common.WebUtils;
import com.maozi.common.constant.LogTagConstants;
import com.maozi.common.context.ApplicationEnvironmentContext;
import com.maozi.common.enums.LogCommonTypeEnum;
import com.maozi.log.config.AbstractRequestEntranceLogAop;
import jakarta.servlet.http.HttpServletRequest;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * REST 接口请求入口日志切面
 * <p>
 * 拦截 REST 实现层（{@code api.impl.rest} 包）与基础服务实现类
 * （{@code BaseDbDtoServiceResultImpl}，其方法可经接口路由继承暴露为 REST 端点）
 * 的方法入口，复用 {@link AbstractRequestEntranceLogAop} 的统一日志逻辑。
 * 权限拒绝异常（Spring Security 的 {@code AccessDeniedException}）原样抛出，
 * 交由 Spring Security 处理，不封装为统一响应。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
@Aspect
@Component
public class RestRequestEntranceLogAop extends AbstractRequestEntranceLogAop {

    /** REST 实现层切点表达式（匹配 api.impl.rest 包下的方法） */
    private static final String REST_POINT = "* " + ApplicationEnvironmentContext.PACKAGE_PREFIX
            + ".*.*.api.impl.rest..*(..)";

    /** 基础服务实现类切点表达式 */
    private static final String BASE_RPC_POINT = ApplicationEnvironmentContext.PACKAGE_PREFIX
            + ".common.result.AbstractBaseResult "
            + ApplicationEnvironmentContext.PACKAGE_PREFIX
            + ".service.api.impl.result.BaseDbDtoServiceResultImpl.*(..)";

    /** 组合切点表达式 */
    private static final String POINT = "execution(" + REST_POINT + ") || execution(" + BASE_RPC_POINT + ")";

    /**
     * 环绕通知，绑定 REST 切点并委托给基类的统一日志逻辑
     *
     * @param proceedingJoinPoint AOP 连接点
     * @return 业务方法执行结果；HTTP 请求下业务异常或系统异常时为基类封装的统一错误结果
     * @throws Throwable 权限拒绝异常（Spring Security 的 {@code AccessDeniedException}）等
     * 透传异常与 Error 经基类原样上抛，交由对应框架处理
     */
    @Around(POINT)
    @Override
    public Object doAround(ProceedingJoinPoint proceedingJoinPoint) throws Throwable {

        // 非 HTTP 流量时直接放行，不记录 HTTP 入口日志
        if (WebUtils.notHttpRequest()) {
            return proceedingJoinPoint.proceed();
        }

        return super.doAround(proceedingJoinPoint);
    }

    /**
     * 返回 WEB 类型的入口日志标识
     *
     * @return WEB 日志类型
     */
    @Override
    protected LogCommonTypeEnum getType() {
        return LogCommonTypeEnum.WEB;
    }

    /**
     * 返回当前 HTTP 请求的客户端真实 IP（穿透代理头解析）作为来源记录
     *
     * @return 客户端真实 IP
     */
    @Override
    protected String getLocalHost() {
        return WebUtils.getRequestHost();
    }

    /**
     * 追加 REST 请求专属日志信息
     *
     * @param logs 日志容器，写入当前请求的 URL（含协议、主机与路径，不含查询参数）与请求方法
     */
    @Override
    protected void requestLog(Map<String, String> logs) {
        HttpServletRequest request = WebUtils.getRequest();
        if(ObjectUtils.isNotNull(request)){
            logs.put(LogTagConstants.URL, request.getRequestURL().toString());
            logs.put(LogTagConstants.METHOD, request.getMethod());
        }
    }
}
