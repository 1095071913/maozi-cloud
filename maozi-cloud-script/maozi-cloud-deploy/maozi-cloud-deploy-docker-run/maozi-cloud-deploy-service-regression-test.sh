# 从 maozi-cloud-business-docker/.env 读取 APIFOX_TEST_ID(测试用例编号)与 APIFOX_ENVIRONMENT_ID(环境编号)
ENV_FILE="$(cd "$(dirname "$0")/../maozi-cloud-deploy-docker/maozi-cloud-business-docker" && pwd)/.env"
APIFOX_TEST_ID="$(sed -n 's/^APIFOX_TEST_ID=//p' "${ENV_FILE}" 2>/dev/null | head -n 1 | tr -d '"\r')"
APIFOX_ENVIRONMENT_ID="$(sed -n 's/^APIFOX_ENVIRONMENT_ID=//p' "${ENV_FILE}" 2>/dev/null | head -n 1 | tr -d '"\r')"

if [ -z "${APIFOX_TEST_ID}" ]; then
  echo "测试用例编号未设置"
  exit 1
fi
if [ -z "${APIFOX_ENVIRONMENT_ID}" ]; then
  echo "环境编号未设置"
  exit 1
fi
if [ -z "${APPLICATION_APIFOX_TOKEN}" ]; then
  echo "令牌未设置"
  exit 1
fi

# ENVIRONMENT / VERSION 与业务 compose 同款回退链, 用于定位运行中的业务容器
ENVIRONMENT="$(sed -n 's/^ENVIRONMENT=//p' "${ENV_FILE}" 2>/dev/null | head -n 1 | tr -d '"\r')"
ENVIRONMENT="${ENVIRONMENT:-${APPLICATION_ENVIRONMENT:-dev}}"
VERSION="${VERSION:-${APPLICATION_VERSION:-main}}"

# 业务服务健康前置检查:微服务组(distributeds)4 个容器 或 聚合组(monomer)1 个容器,
# 任一组「启动完成且健康」才继续执行回归测试;
# 未启动完则每 5 秒轮询等待启动完成(最长约 300 秒),超时打印容器状态并退出
all_healthy() {
  for name in "$@"; do
    running="$(docker inspect -f '{{.State.Running}}' "${name}" 2>/dev/null)"
    health="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{end}}' "${name}" 2>/dev/null)"
    if [ "${running}" != "true" ] || [ "${health}" != "healthy" ]; then
      return 1
    fi
  done
  return 0
}

HEALTHY_STACK=""
wait_count=0
while [ -z "${HEALTHY_STACK}" ]; do
  if all_healthy \
    "maozi-cloud-gateway-service-${ENVIRONMENT}-${VERSION}" \
    "maozi-cloud-oauth-service-${ENVIRONMENT}-${VERSION}" \
    "maozi-cloud-system-service-${ENVIRONMENT}-${VERSION}" \
    "maozi-cloud-ai-service-${ENVIRONMENT}-${VERSION}"; then
    HEALTHY_STACK="微服务组(distributeds)"
  elif all_healthy "maozi-cloud-service-monomer-${ENVIRONMENT}-${VERSION}"; then
    HEALTHY_STACK="聚合服务组(monomer)"
  else
    if [ "${wait_count}" -eq 0 ]; then
      echo "业务服务未启动完,等待启动完成(每 5 秒检查一次,最长约 300 秒)..."
    fi
    wait_count=$((wait_count + 1))
    if [ "${wait_count}" -ge 60 ]; then
      echo "等待业务服务启动超时(约 300 秒),当前容器状态(ENVIRONMENT=${ENVIRONMENT} VERSION=${VERSION}):"
      for c in \
        "maozi-cloud-gateway-service-${ENVIRONMENT}-${VERSION}" \
        "maozi-cloud-oauth-service-${ENVIRONMENT}-${VERSION}" \
        "maozi-cloud-system-service-${ENVIRONMENT}-${VERSION}" \
        "maozi-cloud-ai-service-${ENVIRONMENT}-${VERSION}" \
        "maozi-cloud-service-monomer-${ENVIRONMENT}-${VERSION}"; do
        c_running="$(docker inspect -f '{{.State.Running}}' "${c}" 2>/dev/null)"
        c_health="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{end}}' "${c}" 2>/dev/null)"
        echo "  ${c}: running=${c_running:-无} health=${c_health:-无}"
      done
      exit 1
    fi
    sleep 5
  fi
done
if [ "${wait_count}" -gt 0 ]; then
  echo "${HEALTHY_STACK}已启动且健康(等待约 $((wait_count * 5)) 秒),继续执行回归测试"
else
  echo "${HEALTHY_STACK}已启动且健康,继续执行回归测试"
fi

# nginx 前置检查: 聚合组(monomer)已启动则对应 maozi-cloud-nginx-monomer-docker.yml,
# 未启动(即微服务组 distributeds)则对应 maozi-cloud-nginx-distributeds-docker.yml;
# 两者同占 GATEWAY_PORT 端口, 只启动其一. 对应 nginx 容器未运行则拉起,
# 启动失败直接退出 (无网关时回归测试会整体误报失败)
if [ "${HEALTHY_STACK}" = "聚合服务组(monomer)" ]; then
  nginx_mode="monomer"
else
  nginx_mode="distributeds"
fi
NGINX_COMPOSE_FILE="maozi-cloud-nginx-${nginx_mode}-docker.yml"
NGINX_CONTAINER="maozi-cloud-nginx-${nginx_mode}-${ENVIRONMENT}-${VERSION}"
if [ "$(docker inspect -f '{{.State.Running}}' "${NGINX_CONTAINER}" 2>/dev/null)" != "true" ]; then
  echo "nginx 容器(${NGINX_CONTAINER})未运行,正在启动: ${NGINX_COMPOSE_FILE}"
  # v1 docker-compose 只从工作目录读 .env (GATEWAY_PORT / ENVIRONMENT 等插值变量),
  # 需 cd 进 compose 目录执行并显式指定项目名 (与业务 compose 同款项目名);
  # 子 shell 内 cd, 不改变脚本自身工作目录
  (cd "$(dirname "${ENV_FILE}")" && docker-compose -p "maozi-cloud-business-docker-${ENVIRONMENT}-${VERSION}" -f "${NGINX_COMPOSE_FILE}" up -d)
  if [ $? -ne 0 ]; then
    echo "nginx(${nginx_mode})启动失败"
    exit 1
  fi
fi

apifox run --access-token "${APPLICATION_APIFOX_TOKEN}" -t "${APIFOX_TEST_ID}" -e "${APIFOX_ENVIRONMENT_ID}" -n 1 -r cli --on-error end
