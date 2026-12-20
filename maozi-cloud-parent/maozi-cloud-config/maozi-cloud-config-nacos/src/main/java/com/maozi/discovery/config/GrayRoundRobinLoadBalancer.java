package com.maozi.discovery.config;

import com.maozi.common.CollectionUtils;
import com.maozi.common.constant.SymbolConstants;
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

    /** 初始轮询位置随机上界 */
    private static final int INITIAL_POSITION_BOUND = 1000;

    /** 服务实例列表提供者 */
    private final ObjectProvider<ServiceInstanceListSupplier> serviceInstanceListSupplierProvider;

    /** 轮询位置计数器（初始位置随机打散，多实例错峰） */
    private final AtomicInteger position =
            new AtomicInteger(ThreadLocalRandom.current().nextInt(INITIAL_POSITION_BOUND));

    /**
     * 以指定的服务实例列表提供者构造灰度轮询负载均衡器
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

        HttpHeaders headers = HttpHeaders.EMPTY;
        Object requestContext = request.getContext();

        // 从请求上下文提取请求头（兼容 DefaultRequestContext 与直接传入 HttpHeaders）
        if (requestContext instanceof DefaultRequestContext defaultRequestContext
                && defaultRequestContext.getClientRequest() instanceof RequestData clientRequest) {
            headers = clientRequest.getHeaders();
        } else if (requestContext instanceof HttpHeaders httpHeaders) {
            headers = httpHeaders;
        }

        // 获取服务实例列表提供者，容器中不存在时退化为空实现
        ServiceInstanceListSupplier supplier =
                serviceInstanceListSupplierProvider.getIfAvailable(NoopServiceInstanceListSupplier::new);

        HttpHeaders requestHeaders = headers;

        // 异步获取服务实例列表，并基于请求头进行灰度路由选择
        return supplier.get().next().map(list -> getInstanceResponse(list, requestHeaders));

    }

    /**
     * 根据版本号进行灰度路由并轮询选择实例
     * <p>
     * 优先匹配请求版本对应的灰度节点，无匹配时回退至主版本（main）节点，并在选中组内轮询。
     * </p>
     *
     * @param instances 可用的服务实例列表
     * @param headers HTTP 请求头
     * @return 包含选中服务实例的响应
     * @throws BusinessResultException 无可用服务实例，或灰度与主版本分组均为空时抛出
     */
    private Response<ServiceInstance> getInstanceResponse(List<ServiceInstance> instances, HttpHeaders headers) {

        // 无可用服务实例时直接抛出服务不存在异常
        if (CollectionUtils.isEmpty(instances)) {
            throw new BusinessResultException(SystemErrorCode.SERVICE_NOT_EXIST_ERROR)
                    .setHttpCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE);
        }

        // 提取请求头中的目标版本号（为空时不参与灰度匹配）
        String version = headers.getFirst(VersionContext.KEY);

        int instanceSize = instances.size();

        // 主版本（main）实例分组
        List<ServiceInstance> mainApplicationClients = CollectionUtils.newArrayList(instanceSize);

        // 匹配请求版本的灰度实例分组
        List<ServiceInstance> grayApplicationClients = CollectionUtils.newArrayList(instanceSize);

        boolean hasVersion = StringUtils.isNotBlank(version);

        instances.forEach(instance -> {

            // 实例元数据缺失时跳过
            Map<String, String> metadata = instance.getMetadata();
            if (CollectionUtils.isEmpty(metadata)) {
                return;
            }

            // 元数据 version 格式为 "{标识}-{版本}"，取 "-" 分割后的最后一段作为版本号
            String versionMetadata = metadata.get(VersionContext.NACOS_VERSION_KEY);
            if (StringUtils.isBlank(versionMetadata)) {
                return;
            }

            String[] clientApplicationVersionSplit = versionMetadata.split(SymbolConstants.HYPHEN);

            // 防御元数据仅含 "-" 导致 split 结果为空数组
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
                CollectionUtils.isNotEmpty(grayApplicationClients)
                        ? grayApplicationClients
                        : mainApplicationClients;

        // 灰度分组与主版本分组均为空时，抛出服务不存在异常
        if (CollectionUtils.isEmpty(applicationClients)) {
            throw new BusinessResultException(SystemErrorCode.SERVICE_NOT_EXIST_ERROR)
                    .setHttpCode(SystemErrorCode.SYSTEM_ERROR_DEFAULT_CODE);
        }

        // 计数器自增并屏蔽符号位保证非负，取模实现组内轮询
        int pos = this.position.incrementAndGet() & Integer.MAX_VALUE;

        ServiceInstance instance = applicationClients.get(pos % applicationClients.size());

        return new DefaultResponse(instance);

    }

}
