# 从 maozi-cloud-business-docker/.env 读取 SONAR_TOKEN
ENV_FILE="$(cd "$(dirname "$0")/../maozi-cloud-deploy-docker/maozi-cloud-business-docker" && pwd)/.env"
SONAR_TOKEN="$(sed -n 's/^SONAR_TOKEN=//p' "${ENV_FILE}" 2>/dev/null | head -n 1 | tr -d '"\r')"
if [ -z "${SONAR_TOKEN}" ]; then
  echo "SonarQube令牌未设置(.env 中未找到 SONAR_TOKEN: ${ENV_FILE})"
  exit 1
fi

# 从 .env 读取 ENVIRONMENT(标识当前运行环境,决定 SonarQube 项目名),获取不到默认 local
ENVIRONMENT="$(sed -n 's/^ENVIRONMENT=//p' "${ENV_FILE}" 2>/dev/null | head -n 1 | tr -d '"\r')"
ENVIRONMENT="${ENVIRONMENT:-local}"

# APPLICATION_SONAR_SERVER 未设置时默认使用 http://localhost:9000
APPLICATION_SONAR_SERVER="${APPLICATION_SONAR_SERVER:-http://localhost:9000}"

# SonarQube 容器(maozi-cloud-basics-sonarqube-docker)未启动则启动
SONAR_COMPOSE_FILE="$(cd "$(dirname "$0")/../maozi-cloud-deploy-docker/maozi-cloud-basics-sonarqube-docker" && pwd)/docker-compose.yml"
if [ "$(docker inspect -f '{{.State.Running}}' maozi-cloud-basic-sonarqube 2>/dev/null)" != "true" ]; then
  echo "SonarQube 容器未运行,正在启动: ${SONAR_COMPOSE_FILE}"
  docker compose -f "${SONAR_COMPOSE_FILE}" up -d
  echo "等待 SonarQube 就绪(首次启动初始化约需 1-2 分钟)..."
  wait_count=0
  until curl -s "${APPLICATION_SONAR_SERVER}/api/system/status" 2>/dev/null | grep -qE '"status": *"UP"'; do
    wait_count=$((wait_count + 1))
    if [ "${wait_count}" -ge 90 ]; then
      echo "等待 SonarQube 超时(180 秒),请检查容器日志后重试"
      exit 1
    fi
    sleep 2
  done
  echo "SonarQube 已就绪"
fi

# 进入 maozi-cloud-parent 项目目录(Maven 扫描需在项目根执行)
cd "$(dirname "$0")/../../../maozi-cloud-parent" || { echo "maozi-cloud-parent 项目目录不存在,程序结束"; exit 1; }

cpu_cores="$(getconf _NPROCESSORS_ONLN 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null || nproc 2>/dev/null || echo 4)"
mvn_threads=$(( cpu_cores * 2 ))

mvn clean verify org.sonarsource.scanner.maven:sonar-maven-plugin:sonar \
  -DskipTests \
  -T $mvn_threads \
  -Dsonar.projectKey=maozi-cloud-${ENVIRONMENT} \
  -Dsonar.projectName="maozi-cloud-${ENVIRONMENT}" \
  -Dsonar.host.url=${APPLICATION_SONAR_SERVER} \
  -Dsonar.token=${SONAR_TOKEN} || { mvn_exit=$?; echo "Maven 构建失败(exit ${mvn_exit}),不查询质量门禁"; exit "${mvn_exit}"; }

# 查询质量门禁扫描结果:通过返回 0,未通过返回 1;无论成败都打印扫描结果
QUALITY_GATE_JSON="$(curl -s -u "${SONAR_TOKEN}:" "${APPLICATION_SONAR_SERVER}/api/qualitygates/project_status?projectKey=maozi-cloud-${ENVIRONMENT}")"
curl_exit=$?
if [ "${curl_exit}" -ne 0 ] || [ -z "${QUALITY_GATE_JSON}" ]; then
  echo "质量门禁结果查询失败(curl exit=${curl_exit})"
  exit 1
fi

if command -v jq >/dev/null 2>&1; then
  GATE_STATUS="$(printf '%s' "${QUALITY_GATE_JSON}" | jq -r '.projectStatus.status // empty' 2>/dev/null)"
  echo "-------- 质量门禁扫描结果 --------"
  printf '%s\n' "${QUALITY_GATE_JSON}" | jq .
else
  GATE_STATUS="$(printf '%s' "${QUALITY_GATE_JSON}" | sed -n 's/.*"projectStatus": *{ *"status": *"\([A-Z]*\)".*/\1/p')"
  echo "-------- 质量门禁扫描结果(原始 JSON) --------"
  printf '%s\n' "${QUALITY_GATE_JSON}"
fi

# 违规问题数与重复行密度(violations / duplicated_lines_density)
MEASURES_JSON="$(curl -s -u "${SONAR_TOKEN}:" "${APPLICATION_SONAR_SERVER}/api/measures/component?component=maozi-cloud-${ENVIRONMENT}&metricKeys=violations,duplicated_lines_density")"
if command -v jq >/dev/null 2>&1; then
  VIOLATIONS="$(printf '%s' "${MEASURES_JSON}" | jq -r '.component.measures[]? | select(.metric == "violations") | (.value // empty)' 2>/dev/null)"
  DUPLICATED_DENSITY="$(printf '%s' "${MEASURES_JSON}" | jq -r '.component.measures[]? | select(.metric == "duplicated_lines_density") | (.value // empty)' 2>/dev/null)"
else
  VIOLATIONS="$(printf '%s' "${MEASURES_JSON}" | sed -n 's/.*"metric": *"violations", *"value": *"\([0-9.]*\)".*/\1/p')"
  DUPLICATED_DENSITY="$(printf '%s' "${MEASURES_JSON}" | sed -n 's/.*"metric": *"duplicated_lines_density", *"value": *"\([0-9.]*\)".*/\1/p')"
fi
echo "违规问题数(violations): ${VIOLATIONS:-无数据}"
if [ -n "${DUPLICATED_DENSITY}" ]; then
  echo "重复行密度(duplicated_lines_density): ${DUPLICATED_DENSITY}%"
else
  echo "重复行密度(duplicated_lines_density): 无数据"
fi

if [ "${GATE_STATUS}" = "OK" ]; then
  echo "质量门禁通过(status=${GATE_STATUS})"
  GATE_EXIT=0
else
  echo "质量门禁未通过(status=${GATE_STATUS:-无,详见上方输出})"
  GATE_EXIT=1
fi

# 扫描完成后是否关闭 SonarQube 容器:APPLICATION_SONAR_FINISH_STOP 获取不到则默认 true
APPLICATION_SONAR_FINISH_STOP="${APPLICATION_SONAR_FINISH_STOP:-true}"
if [ "${APPLICATION_SONAR_FINISH_STOP}" = "true" ]; then
  docker compose -f "${SONAR_COMPOSE_FILE}" down
fi

exit "${GATE_EXIT}"




