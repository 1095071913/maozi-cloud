package com.maozi.discovery.config;

import com.maozi.common.CollectionUtil;
import com.maozi.common.constant.SymbolConstant;
import com.maozi.common.context.VersionContext;
import com.maozi.common.result.error.code.SystemErrorCode;
import com.maozi.common.result.error.exception.BusinessResultException;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.loadbalancer.DefaultRequestContext;
import org.springframework.cloud.client.loadbalancer.DefaultResponse;
import org.springframework.cloud.client.loadbalancer.Request;
import org.springframework.cloud.client.loadbalancer.RequestData;
import org.springframework.cloud.client.loadbalancer.Response;
import org.springframework.cloud.loadbalancer.core.NoopServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.core.ReactorServiceInstanceLoadBalancer;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.http.HttpHeaders;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 灰度轮询负载均衡器
 * <p>
 * 实现 Spring Cloud 的 {@link ReactorServiceInstanceLoadBalancer} 接口，
 * 基于请求头中的版本号进行灰度流量路由。将服务实例分为灰度节点和主版本节点两组，
 * 优先路由到匹配版本的灰度节点，否则路由到主版本节点，
 * 在匹配的实例组内使用轮询策略。
 * </p>
 *
 * @author maozi
 * @date 2026/11/08
 */
public class GrayRoundRobinLoadBalancer implements ReactorServiceInstanceLoadBalancer {

    /** 服务实例列表提供者 */
    private final ObjectProvider<ServiceInstanceListSupplier> serviceInstanceListSupplierProvider;

    /** 初始轮询位置随机上界 */
    private static final int INITIAL_POSITION_BOUND = 1000;

    /** 轮询位置计数器（初始位置随机打散，多实例错峰） */
    private final AtomicInteger position =
            new AtomicInteger(ThreadLocalRandom.current().nextInt(INITIAL_POSITION_BOUND));

    /**
     * 构造方法
     *
     * @param serviceInstanceListSupplierProvider 服务实例列表提供者
     */
    public GrayRoundRobinLoadBalancer(ObjectProvider<ServiceInstanceListSupplier> serviceInstanceListSupplierProvider) {
        this.serviceInstanceListSupplierProvider = serviceInstanceListSupplierProvider;
    }

    /**
     * 选择服务实例
     * <p>
     * 从请求上下文中提取请求头，传递给灰度路由逻辑。
     * </p>
     *
     * @param request 负载均衡请求
     * @return 包含选中服务实例的 Mono
     */
    @Override
    public Mono<Response<ServiceInstance>> choose(Request request) {

        // 请求头，用于提取版本号进行灰度匹配，无法提取时使用空请求头
        HttpHeaders headers = HttpHeaders.EMPTY;

        // 负载均衡请求上下文
        Object requestContext = request.getContext();

        // 上下文为 DefaultRequestContext 时，从其封装的客户端请求中提取请求头，
        // 逐级做类型判断，避免客户端请求为 null 或类型不符时强转抛 ClassCastException
        if (requestContext instanceof DefaultRequestContext defaultRequestContext
                && defaultRequestContext.getClientRequest() instanceof RequestData clientRequest) {
            headers = clientRequest.getHeaders();
        } else if (requestContext instanceof HttpHeaders httpHeaders) {
            // 否则上下文本身即请求头对象
            headers = httpHeaders;
        }

        // 获取服务实例列表提供者，容器中不存在时退化为空实现
        ServiceInstanceListSupplier supplier =
                serviceInstanceListSupplierProvider.getIfAvailable(NoopServiceInstanceListSupplier::new);

        // 缓存解析完成的请求头供 lambda 捕获（headers 在上方分支中被重新赋值，不是实际上的最终变量）
        HttpHeaders requestHeaders = headers;

        // 异步获取服务实例列表，并基于请求头进行灰度路由选择
        return supplier.get().next().map(list -> getInstanceResponse(list, requestHeaders));

    }

    /**
     * 根据版本号进行灰度路由并轮询选择实例
     * <p>
     * 从请求头中获取版本号，将服务实例分为灰度节点和主版本节点两组。
     * 优先使用灰度节点，若无匹配的灰度节点则使用主版本节点。
     * 在选中的实例组内使用轮询策略选择具体实例。
     * </p>
     *
     * @param instances 可用的服务实例列表
     * @param headers HTTP 请求头
     * @return 包含选中服务实例的响应
     */
    private Response<ServiceInstance> getInstanceResponse(List<ServiceInstance> instances, HttpHeaders headers) {

        // 无可用服务实例时直接抛出服务不存在异常
        if (CollectionUtil.isEmpty(instances)) {
            throw new BusinessResultException(SystemErrorCode.SERVICE_NOT_EXIST_ERROR)
                    .setHttpCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE);
        }

        // 从请求头获取调用方携带的版本号（可能为空，为空时不参与灰度匹配）
        String version = headers.getFirst(VersionContext.KEY);

        // 缓存实例总数，避免两次预分配分组容量时重复调用 size()
        int instanceSize = instances.size();

        // 主版本（main）实例分组，按实例数预分配容量避免扩容
        List<ServiceInstance> mainApplicationClients = CollectionUtil.newArrayList(instanceSize);

        // 与请求版本匹配的灰度实例分组，按实例数预分配容量避免扩容
        List<ServiceInstance> grayApplicationClients = CollectionUtil.newArrayList(instanceSize);

        // 请求版本是否非空在循环内保持不变，提到循环外只判断一次
        boolean hasVersion = StringUtils.isNotBlank(version);

        instances.forEach(instance -> {

            // 实例元数据缺失时无法读取 version，跳过该实例
            Map<String, String> metadata = instance.getMetadata();
            if (CollectionUtil.isEmpty(metadata)) {
                return;
            }

            // 实例元数据 version 的格式为 "{标识}-{版本}"，
            // 按 "-" 分割后取最后一段作为实际版本号参与灰度匹配
            String versionMetadata = metadata.get(VersionContext.NACOS_VERSION_KEY);

            // 元数据缺失 version 时跳过该实例，避免级联调用 NPE
            if (StringUtils.isBlank(versionMetadata)) {
                return;
            }

            String[] clientApplicationVersionSplit = versionMetadata.split(SymbolConstant.HYPHEN);

            // 按 split 结果做索引访问前先校验长度：元数据仅由 "-" 组成时切分结果为空数组
            if (clientApplicationVersionSplit.length == 0) {
                return;
            }

            String clientApplicationVersion = clientApplicationVersionSplit[clientApplicationVersionSplit.length - 1];

            // 请求携带版本且与实例版本一致时，归入灰度实例分组
            if (hasVersion && Objects.equals(version, clientApplicationVersion)) {
                grayApplicationClients.add(instance);
            }

            // 实例版本为主版本时，归入主版本实例分组
            if (VersionContext.APPLICATION_DEFAULT_VERSION.equals(clientApplicationVersion)) {
                mainApplicationClients.add(instance);
            }

        });

        // 优先使用灰度节点，若无匹配的灰度节点则回退到主版本节点
        List<ServiceInstance> applicationClients =
                CollectionUtil.isNotEmpty(grayApplicationClients)
                        ? grayApplicationClients
                        : mainApplicationClients;

        // 灰度分组与主版本分组均为空时，抛出服务不存在异常
        if (CollectionUtil.isEmpty(applicationClients)) {
            throw new BusinessResultException(SystemErrorCode.SERVICE_NOT_EXIST_ERROR)
                    .setHttpCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE);
        }

        // 轮询计数器自增后按位与 Integer.MAX_VALUE 屏蔽符号位保证非负，
        // 再对实例数取模实现组内均匀轮询
        int pos = this.position.incrementAndGet() & Integer.MAX_VALUE;

        ServiceInstance instance = applicationClients.get(pos % applicationClients.size());

        return new DefaultResponse(instance);

    }

}
