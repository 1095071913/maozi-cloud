<template>
  <div class="pc-page">
    <!-- ===== Hero ===== -->
    <div class="pc-hero">
      <div class="pc-deco pc-deco-1"></div>
      <div class="pc-deco pc-deco-2"></div>
      <div class="pc-hero-left">
        <div class="pc-hero-name">🚀 项目控制台</div>
        <div class="pc-hero-sub">maozi-cloud — 让开发者专注业务逻辑，实现高效快速开发</div>
        <div class="pc-hero-chips">
          <span class="pc-chip" :class="binding ? 'ok' : 'idle'">
            {{ binding ? `✅ 已绑定 · ${binding.name}` : projectList.length ? '📁 项目列表' : '⚡ 待绑定' }}
          </span>
          <span v-if="binding?.version" class="pc-chip ver">🏷 v{{ binding.version }}</span>
          <span class="pc-chip">🌿 GitHub 开源仓库</span>
        </div>
      </div>
      <div class="pc-hero-tools">
        <button
          v-if="view === 'bind'"
          class="pc-link"
          title="返回项目列表"
          @click="backToProjects"
        >📁 项目列表</button>
        <button class="pc-link" title="打开 GitHub 仓库" @click="openRepo">🌐 GitHub 仓库</button>
      </div>
    </div>

    <!-- ===== 项目面板 ===== -->
    <div class="pc-panel">
      <!-- 项目简介 -->
      <div class="pc-intro">
        <div class="pc-intro-bar"></div>
        <div>
          <div class="pc-intro-title">项目简介</div>
          <div class="pc-intro-text">
            基于 Spring Cloud Alibaba + Dubbo 的一站式分布式解决方案开源封装，内置分布式应用开发所需全套组件，统一团队代码风格，保障代码质量，让开发者专注业务逻辑，实现高效快速开发。
          </div>
        </div>
      </div>

      <!-- 已绑定（项目控制台） -->
      <div v-if="view === 'console' && binding" class="pc-bound">
        <div class="pc-bound-head">
          <div class="pc-proj-ico">🚀</div>
          <div class="pc-bound-title">
            <div class="pc-proj-name">
              {{ binding.name }}
              <span v-if="binding.version" class="pc-ver-pill">v{{ binding.version }}</span>
            </div>
            <div class="pc-path-row">
              <div v-if="binding.remote" class="pc-remote-badge" :title="`SSH ${binding.remote.user}@${binding.remote.host}:${binding.remote.port}`">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="pc-remote-ico">
                  <rect x="2" y="4" width="20" height="7" rx="2" />
                  <rect x="2" y="13" width="20" height="7" rx="2" />
                </svg>
                <span>{{ binding.remote.configName || binding.remote.host }}</span>
                <em class="mono-text">{{ binding.remote.user }}@{{ binding.remote.host }}</em>
              </div>
              <div class="pc-path" title="点击复制路径" @click="copyPath">
                {{ binding.remote ? '📁' : '📂' }} <span class="mono-text">{{ binding.path }}</span>
                <span class="pc-path-copy">复制</span>
              </div>
            </div>
          </div>

          <!-- git 管理：检测到仓库才显示（拉取代码 / 切换分支） -->
          <div v-if="gitInfo.isRepo" class="pc-git-ops">
            <span class="pc-git-branch" :title="`当前分支：${gitInfo.branch}`">
              <span class="pc-git-bico">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <line x1="6" y1="3" x2="6" y2="15" />
                  <circle cx="18" cy="6" r="3" />
                  <circle cx="6" cy="18" r="3" />
                  <path d="M18 9a9 9 0 0 1-9 9" />
                </svg>
              </span>
              <span class="mono-text">{{ gitInfo.branch || '—' }}</span>
            </span>
            <!-- 本地最后一次提交：短 sha + 时间（随 gitInfo 即时显示） -->
            <span class="pc-git-last" :title="`本地最后一次提交：${gitLastCommit.time || '—'}`">
              <svg class="pc-git-lico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                <circle cx="12" cy="12" r="9" />
                <polyline points="12 7 12 12 15.5 14" />
              </svg>
              <span class="mono-text">{{ gitLastCommit.sha || '—' }}</span>
              <em>·</em>{{ gitLastCommit.time ? fmtGitCommitTime(gitLastCommit.time) : '—' }}
            </span>
            <!-- 分叉提示：本地与远程各有新提交，点击「拉取代码」选择处理策略 -->
            <span
              v-if="gitRemoteBehind > 0 && gitRemoteAhead > 0"
              class="pc-git-diverge"
              title="本地与远程各有新提交（已分叉），点击右侧「拉取代码」选择处理策略"
            >
              <i></i>已分叉 · 本地 {{ gitRemoteAhead }} / 远程 {{ gitRemoteBehind }}
            </span>
            <!-- 远程新提交提示：定时 git fetch 检测到落后时显示，点击拉取代码即更新 -->
            <span
              v-else-if="gitRemoteBehind > 0"
              class="pc-git-behind"
              title="定时检测到远程有新提交，点击右侧「拉取代码」更新"
            >
              <i></i>远程有 {{ gitRemoteBehind }} 个新提交
            </span>
            <button class="pc-git-btn" type="button" @click="openBranchDialog">切换分支</button>
            <button class="pc-git-btn primary" type="button" :disabled="gitPulling" @click="onGitPull">
              <span v-if="gitPulling" class="pc-env-spin"></span>
              {{ gitPulling ? '拉取中…' : '拉取代码' }}
            </button>
          </div>
        </div>

        <div class="pc-stats">
          <div class="pc-stat">
            <div class="pc-stat-ico" style="background: linear-gradient(135deg, #dbeafe, #eff6ff)">📦</div>
            <div>
              <div class="pc-stat-value">{{ binding.name }}</div>
              <div class="pc-stat-label">项目名称</div>
            </div>
          </div>
          <div class="pc-stat">
            <div class="pc-stat-ico" style="background: linear-gradient(135deg, #d1fae5, #ecfdf5)">🏷</div>
            <div>
              <div class="pc-stat-value mono-text">{{ binding.version || '—' }}</div>
              <div class="pc-stat-label">项目版本</div>
            </div>
          </div>
          <div class="pc-stat">
            <div class="pc-stat-ico" style="background: linear-gradient(135deg, #fef3c7, #fffbeb)">🕐</div>
            <div>
              <div class="pc-stat-value mono-text">{{ fmtTime(binding.boundAt) }}</div>
              <div class="pc-stat-label">绑定时间</div>
            </div>
          </div>
        </div>

        <!-- 环境准备卡片：头部进度 + 初始化清单瓦片 + 快捷工具行（执行部署脚本前的前置动作） -->
        <div class="pc-prep">
          <div class="pc-prep-head">
            <div class="pc-prep-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M14.7 6.3a1 1 0 0 0 0 1.4l1.6 1.6a1 1 0 0 0 1.4 0l3.77-3.77a6 6 0 0 1-7.94 7.94l-6.91 6.91a2.12 2.12 0 0 1-3-3l6.91-6.91a6 6 0 0 1 7.94-7.94l-3.76 3.76z" />
              </svg>
            </div>
            <div class="pc-prep-text">
              <div class="pc-prep-title">
                环境准备
                <span class="pc-prep-prog" :class="{ ok: prepReady }" :title="`初始化清单完成度 ${prepProgress.done}/${prepProgress.total}`">
                  <span class="pc-prep-prog-bar"><i :style="{ width: prepProgress.pct + '%' }"></i></span>
                  <span class="pc-prep-prog-text mono-text">{{ prepProgress.done }}/{{ prepProgress.total }}</span>
                </span>
                <span v-if="prepReady" class="pc-prep-ok">✅ 全部就绪</span>
              </div>
              <div class="pc-prep-desc">部署脚本执行前，建议先完成 hosts 初始化、容器网段创建、数据库初始化与镜像构建</div>
            </div>
          </div>

          <!-- 初始化清单：状态瓦片（已完成=绿、待执行=蓝、执行中=转圈点击看日志；镜像瓦片完成后仍可点开清单） -->
          <div class="pci-grid">
            <button
              v-for="t in prepTiles"
              :key="t.key"
              type="button"
              class="pci-tile"
              :class="[t.done ? 'done' : 'todo', { reopen: t.doneClickable }]"
              :disabled="t.done && !t.doneClickable"
              :title="t.tip"
              @click="t.act()"
            >
              <span class="pci-ico">{{ t.icon }}</span>
              <span class="pci-main">
                <span class="pci-name">{{ t.name }}</span>
                <span class="pci-sub">{{ t.sub }}</span>
              </span>
              <span class="pci-state">
                <span v-if="t.running" class="pc-env-spin"></span>
                <svg v-else-if="t.done" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="3" stroke-linecap="round" stroke-linejoin="round">
                  <polyline points="20 6 9 17 4 12" />
                </svg>
                <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round">
                  <line x1="12" y1="5" x2="12" y2="19" />
                  <line x1="5" y1="12" x2="19" y2="12" />
                </svg>
              </span>
            </button>
          </div>

          <!-- 快捷工具 -->
          <div class="pc-prep-tools">
            <span class="pc-prep-tools-label">🧰 快捷工具</span>
            <div class="pc-prep-tools-row">
              <button class="pc-prep-tool" type="button" @click="openGitConfig">🌿 Git配置</button>
              <button class="pc-prep-tool" type="button" @click="openMavenConfig">🪶 Maven配置</button>
              <button class="pc-prep-tool" type="button" @click="openDockerConfig">🐳 Docker配置</button>
              <button class="pc-prep-tool" type="button" @click="openEnvSettings">🔧 环境设置</button>
              <button class="pc-prep-tool" type="button" @click="openJvmTuning">☕ JVM调优</button>
              <button class="pc-prep-tool" type="button" @click="onDockerClear">🧹 容器磁盘清除</button>
            </div>
          </div>
        </div>

        <!-- 基础服务（docker compose）：环形仪表汇总 + 筛选栏 + 品牌光晕服务卡片网格 -->
        <div class="pc-compose">
          <div class="pc-compose-head">
            <div class="pc-compose-title">
              <div class="pc-compose-badge">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <rect x="3" y="3" width="7" height="7" rx="1.8" />
                  <rect x="14" y="3" width="7" height="7" rx="1.8" />
                  <rect x="3" y="14" width="7" height="7" rx="1.8" />
                  <rect x="14" y="14" width="7" height="7" rx="1.8" />
                </svg>
              </div>
              <div class="pc-compose-heading">
                <div class="pc-compose-name">
                  基础服务
                  <span class="pc-compose-sub">docker compose</span>
                  <span class="pc-compose-live mono-text" :class="{ idle: runningServiceCount === 0 }">
                    <i></i>{{ runningServiceCount }}/{{ composeServices.length }} 运行
                  </span>
                </div>
                <div class="pc-compose-desc">中间件容器编排 · 一键启停 · 实时资源监控</div>
              </div>
            </div>
            <div class="pc-compose-head-ops basics-ops-row">
              <button class="pc-compose-refresh" type="button" title="刷新运行状态" @click="loadComposeStatuses">
                <span class="refresh-ico" :class="{ spinning: statusLoading }">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M3 12a9 9 0 0 1 15.3-6.4L21 8" />
                    <path d="M21 3v5h-5" />
                    <path d="M21 12a9 9 0 0 1-15.3 6.4L3 16" />
                    <path d="M3 21v-5h5" />
                  </svg>
                </span>
              </button>
              <button class="svc-all-btn" type="button" @click="onCompose('all', 'start')">
                <svg viewBox="0 0 24 24"><path d="M8 5.6v12.8L19 12z" /></svg>
                全部启动
              </button>
              <button class="svc-all-btn restart" type="button" title="先 docker compose down 再 up -d" @click="onCompose('all', 'restart')">
                <svg viewBox="0 0 24 24"><path d="M17.65 6.35A7.95 7.95 0 0 0 12 4a8 8 0 1 0 7.73 10h-2.08A6 6 0 1 1 12 6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z" /></svg>
                全部重启
              </button>
              <div class="svc-stop-stack">
                <button class="svc-all-btn stop" type="button" @click="onCompose('all', 'stop')">
                  <svg viewBox="0 0 24 24"><rect x="6.5" y="6.5" width="11" height="11" rx="2.2" /></svg>
                  全部关闭
                </button>
              </div>
              <button
                class="pc-compose-refresh pc-collapse-btn"
                type="button"
                :title="basicsCollapsed ? '展开面板' : '收起面板'"
                @click="toggleBasicsCollapsed"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" class="pc-collapse-ico" :class="{ folded: basicsCollapsed }">
                  <polyline points="6 9 12 15 18 9" />
                </svg>
              </button>
              <button
                class="svc-all-btn rebuild"
                type="button"
                title="强制 mvn 重建全部自研中间件镜像（monitor / sentinel 等），仅重启当前运行中的容器"
                @click="onCompose('all', 'rebuild')"
              >
                <svg viewBox="0 0 24 24">
                  <path d="M22.7 19l-9.1-9.1c.9-2.3.4-5-1.5-6.9-2-2-5-2.4-7.4-1.3L9 6 6 9 1.6 4.7C.4 7.1.9 10.1 2.9 12.1c1.9 1.9 4.6 2.4 6.9 1.5l9.1 9.1c.4.4 1 .4 1.4 0l2.3-2.3c.5-.4.5-1.1.1-1.4z" />
                </svg>
                重新构建自研服务
              </button>
            </div>
          </div>

          <div v-show="!basicsCollapsed" class="pc-collapse-body">
          <!-- 汇总仪表卡：分段占比环（整环 = 全部服务占用合计，每段一个服务）+ 关键数值 + 环绕式占比标注（左右两列夹环） -->
          <div v-if="composeServices.length" class="pc-sum">
            <div class="pc-sum-card col cpu">
              <div class="pc-sum-side">
                <span class="pc-sum-label">
                  <span class="pc-sum-ico cpu">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                      <polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2" />
                    </svg>
                  </span>
                  总 CPU
                </span>
                <span class="pc-sum-note">
                  <template v-if="statsLoaded">
                    全部服务合计 {{ fmtCores(cpuCoresUsed) }} 核 / {{ hostCpuCount }} 核 · 占 {{ cpuBarValue.toFixed(0) }}%
                  </template>
                  <template v-else>{{ hostCpuCount }} 核 · 采集占位</template>
                </span>
              </div>
              <div class="pc-share-chart">
                <div class="pc-ring">
                  <svg class="pc-ring-svg" viewBox="0 0 42 42">
                    <circle class="pc-ring-track" cx="21" cy="21" r="18.55" pathLength="100" />
                    <circle
                      v-for="seg in cpuShareSegs"
                      :key="seg.key"
                      class="pc-ring-arc"
                      :class="ringSegCls('cpu', seg.key)"
                      cx="21"
                      cy="21"
                      r="18.55"
                      pathLength="100"
                      :stroke="seg.color"
                      :stroke-dasharray="`${seg.len} ${100 - seg.len}`"
                      :stroke-dashoffset="seg.offset"
                      transform="rotate(-90 21 21)"
                      @mouseenter="ringSegEnter('cpu', seg, $event)"
                      @mousemove="ringSegMove"
                      @mouseleave="ringSegLeave(seg.key, $event)"
                    />
                  </svg>
                  <div class="pc-ring-core">
                    <span class="pc-ring-val mono-text" :class="{ waiting: !statsLoaded }">
                      <template v-if="statsLoaded">{{ fmtCores(cpuCoresUsed) }}<em>核</em></template>
                      <template v-else>—</template>
                    </span>
                    <span class="pc-ring-cap">{{ statsLoaded ? `${cpuShareSegs.length} 个服务` : '采集中' }}</span>
                  </div>
                </div>
                <div v-if="statsLoaded && cpuShareSegs.length" class="pc-share-list">
                  <span
                    v-for="seg in cpuShareSegs"
                    :key="seg.key"
                    class="pc-share-item"
                    :class="ringSegCls('cpu', seg.key)"
                    :title="`${seg.label} · 占合计 ${seg.pct.toFixed(1)}% · ${seg.tip}`"
                    @mouseenter="ringSegLink('cpu', seg)"
                    @mouseleave="ringSegLeave(seg.key, $event)"
                  >
                    <i :style="{ background: seg.color }"></i><em>{{ seg.label }}</em><b class="mono-text">{{ seg.pct.toFixed(1) }}%</b>
                  </span>
                </div>
              </div>
            </div>

            <div class="pc-sum-card col mem">
              <div class="pc-sum-side">
                <span class="pc-sum-label">
                  <span class="pc-sum-ico mem">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                      <rect x="4" y="4" width="16" height="16" rx="2" />
                      <rect x="9" y="9" width="6" height="6" />
                      <path d="M9 2v2M15 2v2M9 20v2M15 20v2M2 9h2M2 15h2M20 9h2M20 15h2" />
                    </svg>
                  </span>
                  总内存
                </span>
                <span class="pc-sum-note">
                  <template v-if="statsLoaded">
                    全部服务合计 {{ fmtBytes(statsTotal.memUsed) }}<em v-if="memTotalDenom > 0"> / {{ fmtBytes(memTotalDenom) }}</em>
                    · {{ memUnlimited ? '未设上限' : '配额合计' }}
                  </template>
                  <template v-else>采集占位</template>
                </span>
              </div>
              <div class="pc-share-chart">
                <div class="pc-ring">
                  <svg class="pc-ring-svg" viewBox="0 0 42 42">
                    <circle class="pc-ring-track" cx="21" cy="21" r="18.55" pathLength="100" />
                    <circle
                      v-for="seg in memShareSegs"
                      :key="seg.key"
                      class="pc-ring-arc"
                      :class="ringSegCls('mem', seg.key)"
                      cx="21"
                      cy="21"
                      r="18.55"
                      pathLength="100"
                      :stroke="seg.color"
                      :stroke-dasharray="`${seg.len} ${100 - seg.len}`"
                      :stroke-dashoffset="seg.offset"
                      transform="rotate(-90 21 21)"
                      @mouseenter="ringSegEnter('mem', seg, $event)"
                      @mousemove="ringSegMove"
                      @mouseleave="ringSegLeave(seg.key, $event)"
                    />
                  </svg>
                  <div class="pc-ring-core">
                    <span class="pc-ring-val mono-text" :class="{ waiting: !statsLoaded }">
                      <template v-if="statsLoaded">{{ memUsedCenter.v }}<em>{{ memUsedCenter.u }}</em></template>
                      <template v-else>—</template>
                    </span>
                    <span class="pc-ring-cap">{{ statsLoaded ? `${memShareSegs.length} 个服务` : '采集中' }}</span>
                  </div>
                </div>
                <div v-if="statsLoaded && memShareSegs.length" class="pc-share-list">
                  <span
                    v-for="seg in memShareSegs"
                    :key="seg.key"
                    class="pc-share-item"
                    :class="ringSegCls('mem', seg.key)"
                    :title="`${seg.label} · 占合计 ${seg.pct.toFixed(1)}% · ${seg.tip}`"
                    @mouseenter="ringSegLink('mem', seg)"
                    @mouseleave="ringSegLeave(seg.key, $event)"
                  >
                    <i :style="{ background: seg.color }"></i><em>{{ seg.label }}</em><b class="mono-text">{{ seg.pct.toFixed(1) }}%</b>
                  </span>
                </div>
              </div>
            </div>
          </div>

          <!-- 服务列表工具栏：搜索 + 状态筛选（全部 / 运行中 / 已停止） -->
          <div v-if="composeServices.length" class="pc-svc-bar">
            <div class="pc-svc-bar-title">
              服务列表<span class="pc-svc-bar-count mono-text">{{ filteredServices.length }}/{{ composeServices.length }}</span>
            </div>
            <div class="pc-svc-search">
              <svg class="pc-svc-search-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <circle cx="11" cy="11" r="7" />
                <path d="m20 20-3.5-3.5" />
              </svg>
              <input v-model="svcSearch" type="text" placeholder="搜索服务…" />
              <button v-if="svcSearch" class="pc-svc-search-clear" type="button" title="清空" @click="svcSearch = ''">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
                  <path d="m6 6 12 12M18 6 6 18" />
                </svg>
              </button>
            </div>
            <div class="pc-filters">
              <button class="pc-filter" :class="{ active: svcFilter === 'all' }" type="button" @click="svcFilter = 'all'">
                全部<em class="mono-text">{{ composeServices.length }}</em>
              </button>
              <button class="pc-filter run" :class="{ active: svcFilter === 'running' }" type="button" @click="svcFilter = 'running'">
                运行中<em class="mono-text">{{ runningServiceCount }}</em>
              </button>
              <button class="pc-filter off" :class="{ active: svcFilter === 'stopped' }" type="button" @click="svcFilter = 'stopped'">
                已停止<em class="mono-text">{{ stoppedServiceCount }}</em>
              </button>
            </div>
          </div>

          <!-- 服务卡片：品牌渐变顶栏（点阵纹理）+ 指标双芯片 + 底部操作 -->
          <div v-if="composeServices.length" class="pc-svc-grid">
            <div
              v-for="(s, i) in filteredServices"
              :key="s"
              class="pc-svc"
              :class="{ on: isRunning(s) }"
              :style="{ animationDelay: `${Math.min(i * 0.04, 0.36)}s` }"
            >
              <div class="pc-svc-top" :style="svcBandStyle(s)">
                <div class="pc-svc-ava" :style="svcAvaStyle(s)">
                  {{ svcVisual(s).icon || svcName(s).charAt(0).toUpperCase() }}
                </div>
                <div class="pc-svc-title">
                  <div class="pc-svc-name-row">
                    <span class="pc-svc-name mono-text" :title="s">{{ svcName(s) }}</span>
                    <!-- 容器 IP 徽标：随资源统计轮询刷新，仅运行中的容器有值（多网络逗号分隔） -->
                    <span
                      v-if="isRunning(s) && composeStats[s]?.ip"
                      class="pc-svc-ip mono-text"
                      :title="`容器 IP：${composeStats[s]!.ip}（随资源统计轮询刷新）`"
                    >
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                        <circle cx="18" cy="5" r="3" />
                        <circle cx="6" cy="12" r="3" />
                        <circle cx="18" cy="19" r="3" />
                        <path d="M8.59 13.51l6.83 3.98" />
                        <path d="M15.41 6.51l-6.82 3.98" />
                      </svg>
                      {{ composeStats[s]!.ip }}
                    </span>
                  </div>
                  <div class="pc-svc-badges">
                    <span class="pc-svc-state" :class="stateClass(s)"><i></i>{{ stateText(s) }}</span>
                    <!-- 监控采集开关：启停对应 exporter 容器（mysql ↔ maozi-cloud-basic-mysql-exporter），仅有 exporter 的服务显示 -->
                    <button
                      v-if="exporterStatuses[s] !== undefined"
                      class="svc-collect-toggle"
                      :class="{ on: exporterRunning(s) }"
                      type="button"
                      :title="(exporterRunning(s)
                        ? `监控采集中：${s}-exporter 容器运行中，Prometheus 正在抓取该服务指标；点击关闭（stop + rm 移除容器，停止采集）`
                        : `监控采集已停止；点击开启：启动 ${s}-exporter 容器供 Prometheus 抓取指标`)"
                      @click="onExporterToggle(s)"
                    >
                      <span class="collect-dot"></span>
                      采集
                    </button>
                    <!-- 监控查看：系统浏览器打开该服务的 Grafana 面板（域名取 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana）；
                         仅当 maozi-cloud-grafana-dashboards-utils 目录下存在服务同名 JSON（面板随文件预置）时显示 -->
                    <button
                      v-if="hasBasicsMonitor(s)"
                      class="svc-monitor-link"
                      type="button"
                      :title="`浏览器打开 Grafana 面板：域名/d/${s}/${s}?orgId=1&refresh=5s（域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana）`"
                      @click="openBasicsMonitor(s)"
                    >
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                        <path d="M3 12h3l2.5-6 4 12 2.5-6h6" />
                      </svg>
                      监控
                    </button>
                  </div>
                </div>
              </div>

              <div class="pc-svc-metrics">
                <div class="pc-svc-metric">
                  <div class="pc-svc-mrow">
                    <span class="pc-svc-mlabel">
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                        <polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2" />
                      </svg>
                      CPU
                    </span>
                    <b
                      class="mono-text"
                      :class="isRunning(s) && composeStats[s] ? svcCpuLevel(composeStats[s]) : 'na'"
                      :title="
                        isRunning(s) && composeStats[s]
                          ? composeStats[s].cpusLimit > 0
                            ? `CPU ${composeStats[s].cpuPercent.toFixed(2)}%（配额 ${composeStats[s].cpusLimit} 核）`
                            : `CPU ${composeStats[s].cpuPercent.toFixed(2)}%（单核语义，可超 100%，未设配额）`
                          : '服务未运行'
                      "
                      >{{
                        isRunning(s) && composeStats[s] ? `${composeStats[s].cpuPercent.toFixed(2)}%` : '—'
                      }}</b
                    >
                  </div>
                  <div class="pc-svc-track">
                    <span
                      v-if="isRunning(s) && composeStats[s] && svcCpuPct(composeStats[s]) >= 1"
                      class="pc-svc-fill cpu"
                      :class="svcCpuLevel(composeStats[s])"
                      :style="{ width: svcCpuBar(composeStats[s]) }"
                    ></span>
                  </div>
                </div>
                <div class="pc-svc-metric">
                  <div class="pc-svc-mrow">
                    <span class="pc-svc-mlabel">
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                        <rect x="4" y="4" width="16" height="16" rx="2" />
                        <rect x="9" y="9" width="6" height="6" />
                        <path d="M9 2v2M15 2v2M9 20v2M15 20v2M2 9h2M2 15h2M20 9h2M20 15h2" />
                      </svg>
                      内存
                    </span>
                    <b
                      class="mono-text"
                      :class="isRunning(s) && composeStats[s] ? svcMemLevel(composeStats[s]) : 'na'"
                      :title="
                        isRunning(s) && composeStats[s]
                          ? composeStats[s].memLimit > 0
                            ? `内存 ${fmtMem(composeStats[s].memUsed)} / 配额 ${fmtMem(composeStats[s].memLimit)}`
                            : `内存 ${fmtMem(composeStats[s].memUsed)} · 未设容器上限`
                          : '服务未运行'
                      "
                      >{{
                        isRunning(s) && composeStats[s] ? fmtMem(composeStats[s].memUsed) : '—'
                      }}</b
                    >
                  </div>
                  <div class="pc-svc-track">
                    <span
                      v-if="isRunning(s) && composeStats[s] && svcMemPct(composeStats[s]) >= 1"
                      class="pc-svc-fill mem"
                      :class="svcMemLevel(composeStats[s])"
                      :style="{ width: svcMemBar(composeStats[s]) }"
                    ></span>
                  </div>
                </div>
              </div>

              <div class="pc-svc-foot">
                <button class="pc-svc-btn log" type="button" @click="openServiceLog(s)">
                  <svg viewBox="0 0 24 24">
                    <path d="M14 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V8l-6-6zm2 16H8v-2h8v2zm0-4H8v-2h8v2zm-3-5V3.5L18.5 9H13z" />
                  </svg>
                  <span>日志</span>
                </button>
                <button v-if="!isRunning(s)" class="pc-svc-btn start" type="button" @click="onCompose(s, 'start')">
                  <svg viewBox="0 0 24 24"><path d="M8 5.6v12.8L19 12z" /></svg>
                  <span>启动</span>
                </button>
                <template v-else>
                  <button class="pc-svc-btn restart" type="button" title="移除容器并重建" @click="onCompose(s, 'restart')">
                    <svg viewBox="0 0 24 24">
                      <path d="M17.65 6.35A7.95 7.95 0 0 0 12 4a8 8 0 1 0 7.73 10h-2.08A6 6 0 1 1 12 6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z" />
                    </svg>
                    <span>重启</span>
                  </button>
                  <button class="pc-svc-btn stop" type="button" @click="onCompose(s, 'stop')">
                    <svg viewBox="0 0 24 24"><rect x="6.5" y="6.5" width="11" height="11" rx="2.2" /></svg>
                    <span>停止</span>
                  </button>
                </template>
              </div>
            </div>

            <div v-if="filteredServices.length === 0" class="pc-svc-none">
              {{ svcNoneText }}
            </div>
          </div>

          <div v-else class="pc-compose-empty">
            <div class="pc-compose-empty-ico">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
                <rect x="3" y="3" width="7" height="7" rx="1.8" />
                <rect x="14" y="3" width="7" height="7" rx="1.8" />
                <rect x="3" y="14" width="7" height="7" rx="1.8" />
                <rect x="14" y="14" width="7" height="7" rx="1.8" />
              </svg>
            </div>
            <div class="pc-compose-empty-title">未找到 docker-compose 服务定义</div>
            <div class="pc-compose-empty-sub">
              {{ composeError || '请确认绑定的项目中包含 docker-compose.yml 编排文件' }}
            </div>
          </div>
          </div>
        </div>

        <!-- 应用服务：单体 / 微服务 Tab 互斥切换（选中状态持久化），服务卡片复用基础服务样式 -->
        <div class="pc-compose">
          <div class="pc-compose-head">
            <div class="pc-compose-title">
              <div class="pc-compose-badge pas-badge">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <rect x="3" y="4" width="18" height="6" rx="2" />
                  <rect x="3" y="14" width="18" height="6" rx="2" />
                  <circle cx="7" cy="7" r="0.8" fill="currentColor" />
                  <circle cx="7" cy="17" r="0.8" fill="currentColor" />
                </svg>
              </div>
              <div class="pc-compose-heading">
                <div class="pc-compose-name">
                  应用服务
                  <span class="pc-compose-sub">monomer · distributeds</span>
                  <span class="pc-compose-live mono-text" :class="{ idle: appSvcRunningCount(appSvcTab) === 0 }">
                    <i></i>{{ appSvcRunningCount(appSvcTab) }}/{{ activeAppSvcServices.length }} 运行
                  </span>
                </div>
                <div class="pc-compose-desc">单体与微服务互斥运行 · 启动一侧将自动关闭另一侧全部服务</div>
              </div>
            </div>
            <div class="pc-compose-head-ops pas-ops">
              <!-- 编排取值（环境/灰度）：置于按钮行上方、贴最右，决定服务与容器的实际命名 -->
              <span
                class="pc-env-pill"
                title="docker compose 编排取值：${ENVIRONMENT:-${APPLICATION_ENVIRONMENT:-dev}} / ${VERSION:-${APPLICATION_VERSION:-main}}（业务 .env 优先，其次系统环境变量）——决定服务与容器的实际命名"
              >
                <span class="pc-env-ico">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M21 16V8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16z" />
                    <path d="M3.27 6.96 12 12.01l8.73-5.05" />
                    <path d="M12 22.08V12" />
                  </svg>
                </span>
                <span class="pc-env-seg">
                  <em class="pc-env-tag env">环境</em>
                  <b class="mono-text" :class="{ none: !appSvcEnv?.ENVIRONMENT }">{{ appSvcEnv?.ENVIRONMENT || '—' }}</b>
                </span>
                <i class="pc-env-div"></i>
                <span class="pc-env-seg">
                  <em class="pc-env-tag gray">灰度</em>
                  <b class="mono-text" :class="{ none: !appSvcEnv?.VERSION }">{{ appSvcEnv?.VERSION || '—' }}</b>
                </span>
              </span>
              <div class="pc-compose-head-btns">
              <button class="pc-compose-refresh" type="button" title="刷新运行状态" @click="loadAppSvcStatuses">
                <span class="refresh-ico">
                  <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                    <path d="M3 12a9 9 0 0 1 15.3-6.4L21 8" />
                    <path d="M21 3v5h-5" />
                    <path d="M21 12a9 9 0 0 1-15.3 6.4L3 16" />
                    <path d="M3 21v-5h5" />
                  </svg>
                </span>
              </button>
              <button class="svc-all-btn" type="button" @click="onAppServiceAll('start')">
                <svg viewBox="0 0 24 24"><path d="M8 5.6v12.8L19 12z" /></svg>
                全部启动
              </button>
              <button class="svc-all-btn restart" type="button" title="先 docker compose down 再 up -d" @click="onAppServiceAll('restart')">
                <svg viewBox="0 0 24 24"><path d="M17.65 6.35A7.95 7.95 0 0 0 12 4a8 8 0 1 0 7.73 10h-2.08A6 6 0 1 1 12 6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z" /></svg>
                全部重启
              </button>
              <button class="svc-all-btn stop" type="button" @click="onAppServiceAll('stop')">
                <svg viewBox="0 0 24 24"><rect x="6.5" y="6.5" width="11" height="11" rx="2.2" /></svg>
                全部关闭
              </button>
              <button
                class="pc-compose-refresh pc-collapse-btn"
                type="button"
                :title="appSvcCollapsed ? '展开面板' : '收起面板'"
                @click="toggleAppSvcCollapsed"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" class="pc-collapse-ico" :class="{ folded: appSvcCollapsed }">
                  <polyline points="6 9 12 15 18 9" />
                </svg>
              </button>
              </div>
            </div>
          </div>

          <div v-show="!appSvcCollapsed" class="pc-collapse-body">

          <!-- Tab：单体 / 微服务（选中持久化） -->
          <div class="pas-tabs">
            <button class="pas-tab" :class="{ active: appSvcTab === 'monomer' }" type="button" @click="switchAppSvcTab('monomer')">
              🧩 单体服务
              <em class="mono-text">{{ appSvcRunningCount('monomer') }}/{{ appServices.monomer.length }}</em>
            </button>
            <button class="pas-tab" :class="{ active: appSvcTab === 'distributeds' }" type="button" @click="switchAppSvcTab('distributeds')">
              ☁️ 微服务
              <em class="mono-text">{{ appSvcRunningCount('distributeds') }}/{{ appServices.distributeds.length }}</em>
            </button>
            <span class="pas-tabs-hint">Tab 选中状态已本地记忆 · 两变体互斥运行</span>
            <!-- 接口不停机更新开关（随当前 Tab 变体）：热备容器 -backup 承接流量 -->
            <button
              class="hotswap-toggle"
              :class="{ on: hotSwapState[appSvcTab] }"
              type="button"
              :title="(hotSwapState[appSvcTab]
                ? `已开启：${APP_SVC_LABELS[appSvcTab]}的 全部重启 / 编译启动 / 单服务重启 前会先启动 -backup 热备容器（健康后）承接流量，完成后再回收；点击关闭（仅删除热备文件，不动容器）`
                : `开启后：生成 container_name 加 -backup 的热备 compose，${APP_SVC_LABELS[appSvcTab]}的 全部重启 / 编译启动 / 单服务重启 前先起热备容器承接流量`)"
              @click="toggleHotSwap(appSvcTab)"
            >
              <span class="hotswap-dot"></span>
              接口不停机更新
            </button>
            <!-- 代码检测开关（单体/微服务共用）：编译启动完成后自动执行 SonarQube 质量门禁扫描 -->
            <button
              class="hotswap-toggle checkcode-toggle"
              :class="{ on: checkCodeState }"
              type="button"
              :title="(checkCodeState
                ? '已开启：微服务按需/全量编译启动、单体服务编译启动 完成后自动执行代码检测（SonarQube 质量门禁）；与接口不停机更新同时开启时在热备回收之后最后执行；点击关闭（移除 .env 的 CHECK_CODE）'
                : '开启后：业务 .env 写入 CHECK_CODE=true，微服务按需/全量编译启动、单体服务编译启动 完成后自动执行代码检测脚本（成功返回 0 / 失败返回 1）')"
              @click="toggleCheckCode"
            >
              <span class="hotswap-dot"></span>
              代码检测
            </button>
            <!-- 接口全流程回归测试开关（单体/微服务共用）：编译启动完成后最后执行 Apifox 全流程回归测试 -->
            <button
              class="hotswap-toggle regression-toggle"
              :class="{ on: regressionTestState }"
              type="button"
              :title="(regressionTestState
                ? '已开启：微服务按需/全量编译启动、单体服务编译启动 完成后自动执行接口全流程回归测试（Apifox）；与接口不停机更新、代码检测同时开启时最后执行；点击关闭（移除 .env 的 REGRESSION_TEST）'
                : '开启后：业务 .env 写入 REGRESSION_TEST=true，微服务按需/全量编译启动、单体服务编译启动 完成后自动执行回归测试脚本（成功返回 0 / 失败返回 1）')"
              @click="toggleRegressionTest"
            >
              <span class="hotswap-dot"></span>
              接口全流程回归测试
            </button>
          </div>

          <!-- 汇总仪表卡：当前 Tab 变体的 总CPU / 总内存 / 服务状态（与基础服务同款分段占比环） -->
          <div v-if="activeAppSvcServices.length" class="pc-sum">
            <div class="pc-sum-card col cpu">
              <div class="pc-sum-side">
                <span class="pc-sum-label">
                  <span class="pc-sum-ico cpu">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                      <polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2" />
                    </svg>
                  </span>
                  总 CPU
                </span>
                <span class="pc-sum-note">
                  <template v-if="appStatsLoaded">
                    全部服务合计 {{ fmtCores(appSvcCoresUsed) }} 核 / {{ hostCpuCount }} 核 · 占 {{ appSvcCpuBarValue.toFixed(0) }}%
                  </template>
                  <template v-else>{{ hostCpuCount }} 核 · 采集占位</template>
                </span>
              </div>
              <div class="pc-share-chart">
                <div class="pc-ring">
                  <svg class="pc-ring-svg" viewBox="0 0 42 42">
                    <circle class="pc-ring-track" cx="21" cy="21" r="18.55" pathLength="100" />
                    <circle
                      v-for="seg in appSvcCpuShareSegs"
                      :key="seg.key"
                      class="pc-ring-arc"
                      :class="ringSegCls('appCpu', seg.key)"
                      cx="21"
                      cy="21"
                      r="18.55"
                      pathLength="100"
                      :stroke="seg.color"
                      :stroke-dasharray="`${seg.len} ${100 - seg.len}`"
                      :stroke-dashoffset="seg.offset"
                      transform="rotate(-90 21 21)"
                      @mouseenter="ringSegEnter('appCpu', seg, $event)"
                      @mousemove="ringSegMove"
                      @mouseleave="ringSegLeave(seg.key, $event)"
                    />
                  </svg>
                  <div class="pc-ring-core">
                    <span class="pc-ring-val mono-text" :class="{ waiting: !appStatsLoaded }">
                      <template v-if="appStatsLoaded">{{ fmtCores(appSvcCoresUsed) }}<em>核</em></template>
                      <template v-else>—</template>
                    </span>
                    <span class="pc-ring-cap">{{ appStatsLoaded ? `${appSvcCpuShareSegs.length} 个服务` : '采集中' }}</span>
                  </div>
                </div>
                <div v-if="appStatsLoaded && appSvcCpuShareSegs.length" class="pc-share-list">
                  <span
                    v-for="seg in appSvcCpuShareSegs"
                    :key="seg.key"
                    class="pc-share-item"
                    :class="ringSegCls('appCpu', seg.key)"
                    :title="`${seg.label} · 占合计 ${seg.pct.toFixed(1)}% · ${seg.tip}`"
                    @mouseenter="ringSegLink('appCpu', seg)"
                    @mouseleave="ringSegLeave(seg.key, $event)"
                  >
                    <i :style="{ background: seg.color }"></i><em>{{ seg.label }}</em><b class="mono-text">{{ seg.pct.toFixed(1) }}%</b>
                  </span>
                </div>
              </div>
            </div>

            <div class="pc-sum-card col mem">
              <div class="pc-sum-side">
                <span class="pc-sum-label">
                  <span class="pc-sum-ico mem">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                      <rect x="4" y="4" width="16" height="16" rx="2" />
                      <rect x="9" y="9" width="6" height="6" />
                      <path d="M9 2v2M15 2v2M9 20v2M15 20v2M2 9h2M2 15h2M20 9h2M20 15h2" />
                    </svg>
                  </span>
                  总内存
                </span>
                <span class="pc-sum-note">
                  <template v-if="appStatsLoaded">
                    全部服务合计 {{ fmtBytes(appSvcTotal.memUsed) }}<em v-if="appSvcMemDenom > 0"> / {{ fmtBytes(appSvcMemDenom) }}</em>
                  </template>
                  <template v-else>采集占位</template>
                </span>
              </div>
              <div class="pc-share-chart">
                <div class="pc-ring">
                  <svg class="pc-ring-svg" viewBox="0 0 42 42">
                    <circle class="pc-ring-track" cx="21" cy="21" r="18.55" pathLength="100" />
                    <circle
                      v-for="seg in appSvcMemShareSegs"
                      :key="seg.key"
                      class="pc-ring-arc"
                      :class="ringSegCls('appMem', seg.key)"
                      cx="21"
                      cy="21"
                      r="18.55"
                      pathLength="100"
                      :stroke="seg.color"
                      :stroke-dasharray="`${seg.len} ${100 - seg.len}`"
                      :stroke-dashoffset="seg.offset"
                      transform="rotate(-90 21 21)"
                      @mouseenter="ringSegEnter('appMem', seg, $event)"
                      @mousemove="ringSegMove"
                      @mouseleave="ringSegLeave(seg.key, $event)"
                    />
                  </svg>
                  <div class="pc-ring-core">
                    <span class="pc-ring-val mono-text" :class="{ waiting: !appStatsLoaded }">
                      <template v-if="appStatsLoaded">{{ appSvcMemUsedCenter.v }}<em>{{ appSvcMemUsedCenter.u }}</em></template>
                      <template v-else>—</template>
                    </span>
                    <span class="pc-ring-cap">{{ appStatsLoaded ? `${appSvcMemShareSegs.length} 个服务` : '采集中' }}</span>
                  </div>
                </div>
                <div v-if="appStatsLoaded && appSvcMemShareSegs.length" class="pc-share-list">
                  <span
                    v-for="seg in appSvcMemShareSegs"
                    :key="seg.key"
                    class="pc-share-item"
                    :class="ringSegCls('appMem', seg.key)"
                    :title="`${seg.label} · 占合计 ${seg.pct.toFixed(1)}% · ${seg.tip}`"
                    @mouseenter="ringSegLink('appMem', seg)"
                    @mouseleave="ringSegLeave(seg.key, $event)"
                  >
                    <i :style="{ background: seg.color }"></i><em>{{ seg.label }}</em><b class="mono-text">{{ seg.pct.toFixed(1) }}%</b>
                  </span>
                </div>
              </div>
            </div>
          </div>

          <!-- 部署栏：编译 + 启动走项目部署脚本，随 Tab 变体切换，对侧容器互斥 -->
          <div class="pas-deploy">
            <span class="pas-deploy-hint">
              maven 编译 + docker compose 启动 · {{ APP_SVC_LABELS[OTHER_APP_VARIANT[appSvcTab]] }}容器运行中时将提示先关闭
            </span>
            <template v-if="appSvcTab === 'distributeds'">
              <button class="pc-btn success" @click="onRunScript('admin')">
                {{ runningOf((a) => a.type === 'script' && a.kind === 'admin') ? '⏳ 查看运行日志' : '🖥️ 后台编译启动' }}
              </button>
              <button class="pc-btn violet" @click="onRunScript('demand')">
                {{ runningOf((a) => a.type === 'script' && a.kind === 'demand') ? '⏳ 查看运行日志' : '⚡ 微服务按需编译启动' }}
              </button>
              <button class="pc-btn primary" @click="onRunScript('all')">
                {{ runningOf((a) => a.type === 'script' && a.kind === 'all') ? '⏳ 查看运行日志' : '🧱 微服务全量编译启动' }}
              </button>
            </template>
            <template v-else>
              <button class="pc-btn success" @click="onRunScript('monomerAdmin')">
                {{ runningOf((a) => a.type === 'script' && a.kind === 'monomerAdmin') ? '⏳ 查看运行日志' : '🖥️ 后台编译启动' }}
              </button>
              <button class="pc-btn primary" @click="onRunScript('monomerServices')">
                {{ runningOf((a) => a.type === 'script' && a.kind === 'monomerServices') ? '⏳ 查看运行日志' : '🧱 单体服务编译启动' }}
              </button>
            </template>
          </div>

          <!-- 当前变体服务卡片 -->
          <div v-if="activeAppSvcServices.length" class="pc-svc-grid">
            <div
              v-for="(s, i) in activeAppSvcServices"
              :key="s.name"
              class="pc-svc"
              :class="{ on: isAppSvcRunning(appSvcTab, s.name) }"
              :style="{ animationDelay: `${Math.min(i * 0.04, 0.36)}s` }"
            >
              <div class="pc-svc-top" :style="svcBandStyle(s.name)">
                <div class="pc-svc-ava" :style="svcAvaStyle(s.name)">
                  {{ svcVisual(s.name).icon || appSvcName(s.base ?? s.name).charAt(0).toUpperCase() }}
                </div>
                <div class="pc-svc-title">
                  <div class="pc-svc-name-row">
                    <span class="pc-svc-name mono-text" :title="s.name">{{ appSvcName(s.base ?? s.name) }}</span>
                    <!-- 容器 IP 徽标：随资源统计轮询刷新，仅运行中的容器有值（多网络逗号分隔） -->
                    <span
                      v-if="isAppSvcRunning(appSvcTab, s.name) && appStat(appSvcTab, s.name)?.ip"
                      class="pc-svc-ip mono-text"
                      :title="`容器 IP：${appStat(appSvcTab, s.name)!.ip}（随资源统计轮询刷新）`"
                    >
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                        <circle cx="18" cy="5" r="3" />
                        <circle cx="6" cy="12" r="3" />
                        <circle cx="18" cy="19" r="3" />
                        <path d="M8.59 13.51l6.83 3.98" />
                        <path d="M15.41 6.51l-6.82 3.98" />
                      </svg>
                      {{ appStat(appSvcTab, s.name)!.ip }}
                    </span>
                  </div>
                  <div class="pc-svc-badges">
                    <span class="pc-svc-state" :class="isAppSvcRunning(appSvcTab, s.name) ? 'on' : 'off'">
                      <i></i>{{ isAppSvcRunning(appSvcTab, s.name) ? '运行中' : '已停止' }}
                    </span>
                    <!-- healthcheck 状态：容器定义了健康检查时展示（健康/异常/启动中），紧跟运行状态右侧 -->
                    <span
                      v-if="isAppSvcRunning(appSvcTab, s.name) && appSvcHealth(appSvcTab, s.name)"
                      class="pc-svc-health"
                      :class="appSvcHealth(appSvcTab, s.name)"
                      title="容器 healthcheck 当前状态"
                    >
                      <i></i>{{ { healthy: '健康', unhealthy: '异常', starting: '启动中' }[appSvcHealth(appSvcTab, s.name)] || appSvcHealth(appSvcTab, s.name) }}
                    </span>
                    <!-- 监控查看：系统浏览器打开该服务的 Grafana 面板（域名取 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana），仅微服务 nginx 入口与后端服务显示 -->
                    <button
                      v-if="hasAppSvcMonitor(s)"
                      class="svc-monitor-link"
                      type="button"
                      :title="appSvcMonitorTip(s)"
                      @click="openServiceMonitor(s)"
                    >
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                        <path d="M3 12h3l2.5-6 4 12 2.5-6h6" />
                      </svg>
                      监控
                    </button>
                  </div>
                </div>
              </div>
              <div class="pc-svc-metrics">
                <div class="pc-svc-metric">
                  <div class="pc-svc-mrow">
                    <span class="pc-svc-mlabel">
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                        <polygon points="13 2 3 14 12 14 11 22 21 10 12 10 13 2" />
                      </svg>
                      CPU
                    </span>
                    <b
                      class="mono-text"
                      :class="isAppSvcRunning(appSvcTab, s.name) && appStat(appSvcTab, s.name) ? svcCpuLevel(appStat(appSvcTab, s.name)!) : 'na'"
                      :title="
                        isAppSvcRunning(appSvcTab, s.name) && appStat(appSvcTab, s.name)
                          ? appStat(appSvcTab, s.name)!.cpusLimit > 0
                            ? `CPU ${appStat(appSvcTab, s.name)!.cpuPercent.toFixed(2)}%（配额 ${appStat(appSvcTab, s.name)!.cpusLimit} 核）`
                            : `CPU ${appStat(appSvcTab, s.name)!.cpuPercent.toFixed(2)}%（单核语义，可超 100%，未设配额）`
                          : '服务未运行'
                      "
                      >{{
                        isAppSvcRunning(appSvcTab, s.name) && appStat(appSvcTab, s.name) ? `${appStat(appSvcTab, s.name)!.cpuPercent.toFixed(2)}%` : '—'
                      }}</b
                    >
                  </div>
                  <div class="pc-svc-track">
                    <span
                      v-if="isAppSvcRunning(appSvcTab, s.name) && appStat(appSvcTab, s.name) && svcCpuPct(appStat(appSvcTab, s.name)!) >= 1"
                      class="pc-svc-fill cpu"
                      :class="svcCpuLevel(appStat(appSvcTab, s.name)!)"
                      :style="{ width: svcCpuBar(appStat(appSvcTab, s.name)!) }"
                    ></span>
                  </div>
                </div>
                <div class="pc-svc-metric">
                  <div class="pc-svc-mrow">
                    <span class="pc-svc-mlabel">
                      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
                        <rect x="4" y="4" width="16" height="16" rx="2" />
                        <rect x="9" y="9" width="6" height="6" />
                        <path d="M9 2v2M15 2v2M9 20v2M15 20v2M2 9h2M2 15h2M20 9h2M20 15h2" />
                      </svg>
                      内存
                    </span>
                    <b
                      class="mono-text"
                      :class="isAppSvcRunning(appSvcTab, s.name) && appStat(appSvcTab, s.name) ? svcMemLevel(appStat(appSvcTab, s.name)!) : 'na'"
                      :title="
                        isAppSvcRunning(appSvcTab, s.name) && appStat(appSvcTab, s.name)
                          ? appStat(appSvcTab, s.name)!.memLimit > 0
                            ? `内存 ${fmtMem(appStat(appSvcTab, s.name)!.memUsed)} / 配额 ${fmtMem(appStat(appSvcTab, s.name)!.memLimit)}`
                            : `内存 ${fmtMem(appStat(appSvcTab, s.name)!.memUsed)} · 未设容器上限`
                          : '服务未运行'
                      "
                      >{{
                        isAppSvcRunning(appSvcTab, s.name) && appStat(appSvcTab, s.name) ? fmtMem(appStat(appSvcTab, s.name)!.memUsed) : '—'
                      }}</b
                    >
                  </div>
                  <div class="pc-svc-track">
                    <span
                      v-if="isAppSvcRunning(appSvcTab, s.name) && appStat(appSvcTab, s.name) && svcMemPct(appStat(appSvcTab, s.name)!) >= 1"
                      class="pc-svc-fill mem"
                      :class="svcMemLevel(appStat(appSvcTab, s.name)!)"
                      :style="{ width: svcMemBar(appStat(appSvcTab, s.name)!) }"
                    ></span>
                  </div>
                </div>
              </div>
              <div class="pc-svc-foot">
                <button class="pc-svc-btn cfg" type="button" title="查看 / 编辑服务配置（docker_variable.json · 业务 .env）" @click="openServiceConfig(s)">
                  <svg viewBox="0 0 24 24">
                    <path d="M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.488.488 0 0 0-.59-.22l-2.39.96c-.5-.38-1.03-.7-1.62-.94l-.36-2.54a.484.484 0 0 0-.48-.41h-3.84c-.24 0-.43.17-.47.41l-.36 2.54c-.59.24-1.13.57-1.62.94l-2.39-.96a.488.488 0 0 0-.59.22L2.74 8.87c-.12.21-.08.47.12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54c.59-.24 1.13-.56 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32c.12-.22.07-.47-.12-.61l-2.01-1.58zM12 15.6c-1.98 0-3.6-1.62-3.6-3.6s1.62-3.6 3.6-3.6 3.6 1.62 3.6 3.6-1.62 3.6-3.6 3.6z" />
                  </svg>
                  <span>配置</span>
                </button>
                <button class="pc-svc-btn log" type="button" @click="openServiceLog(s.name, `${appSvcTab}:${s.file}`)">
                  <svg viewBox="0 0 24 24">
                    <path d="M14 2H6c-1.1 0-2 .9-2 2v16c0 1.1.9 2 2 2h12c1.1 0 2-.9 2-2V8l-6-6zm2 16H8v-2h8v2zm0-4H8v-2h8v2zm-3-5V3.5L18.5 9H13z" />
                  </svg>
                  <span>日志</span>
                </button>
                <button
                  v-if="!isAppSvcRunning(appSvcTab, s.name)"
                  class="pc-svc-btn start"
                  type="button"
                  @click="onAppService(s, 'start')"
                >
                  <svg viewBox="0 0 24 24"><path d="M8 5.6v12.8L19 12z" /></svg>
                  <span>启动</span>
                </button>
                <template v-else>
                  <button class="pc-svc-btn restart" type="button" @click="onAppService(s, 'restart')">
                    <svg viewBox="0 0 24 24">
                      <path d="M17.65 6.35A7.95 7.95 0 0 0 12 4a8 8 0 1 0 7.73 10h-2.08A6 6 0 1 1 12 6c1.66 0 3.14.69 4.22 1.78L13 11h7V4l-2.35 2.35z" />
                    </svg>
                    <span>重启</span>
                  </button>
                  <button class="pc-svc-btn stop" type="button" @click="onAppService(s, 'stop')">
                    <svg viewBox="0 0 24 24"><rect x="6.5" y="6.5" width="11" height="11" rx="2.2" /></svg>
                    <span>停止</span>
                  </button>
                </template>
              </div>
            </div>
          </div>
          <div v-else class="pc-compose-empty">
            <div class="pc-compose-empty-ico">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
                <rect x="3" y="4" width="18" height="6" rx="2" />
                <rect x="3" y="14" width="18" height="6" rx="2" />
              </svg>
            </div>
            <div class="pc-compose-empty-title">未找到{{ APP_SVC_LABELS[appSvcTab] }} compose 定义</div>
            <div class="pc-compose-empty-sub">
              请确认 maozi-cloud-{{ appSvcTab === 'monomer' ? 'monomer' : 'distributeds' }}-docker 目录下的 compose 文件存在
            </div>
          </div>

          <!-- 全链路接口查询：单体 / 微服务 Tab 均可用（按当前 Tab 的变体检索），放在服务列表下方 -->
          <div v-if="activeAppSvcServices.length" class="pas-trace-row">
            <span class="pas-trace-hint">输入链路 ID，跨所有运行中的{{ APP_SVC_LABELS[appSvcTab] }}与 nginx 入口检索日志</span>
            <button class="pc-btn cyan" @click="openTraceQuery">🔍 全链路接口查询</button>
          </div>
          </div>
        </div>

        <div class="pc-ops">
          <button
            v-if="sessions.length"
            class="pc-log-btn"
            :class="logBtnState"
            type="button"
            title="查看脚本执行日志"
            @click="scriptVisible = true"
          >
            <span class="pc-log-btn-core">
              <span class="pc-log-btn-ring"></span>
              <span class="pc-log-btn-ico">{{ logBtnIcon }}</span>
              <span v-if="runningSessionCount" class="pc-log-btn-badge">{{ runningSessionCount }}</span>
            </span>
            <span class="pc-log-btn-text">
              <span class="pc-log-btn-title">执行日志</span>
              <span class="pc-log-btn-sub">{{ logStatusText }}</span>
            </span>
          </button>
          <button class="pc-btn plain" title="返回项目列表（解绑保留，可随时再进入）" @click="backToProjects">← 返回</button>
          <button class="pc-btn danger-ghost" @click="onUnbind">解绑</button>
        </div>
      </div>

      <!-- 创建项目（向导第 1 步）：填写项目信息 -->
      <div v-else-if="view === 'create'" class="pc-wizard">
        <div class="pc-steps">
          <div class="pc-step active">
            <span class="pc-step-dot">1</span>
            <span class="pc-step-label">填写项目信息</span>
          </div>
          <div class="pc-step-line"></div>
          <div class="pc-step">
            <span class="pc-step-dot">2</span>
            <span class="pc-step-label">选择绑定方式</span>
          </div>
        </div>

        <div class="pc-wz-card">
          <div class="pc-wz-head">
            <div class="pc-wz-ico">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
                <polyline points="14 2 14 8 20 8" />
                <line x1="12" y1="18" x2="12" y2="12" />
                <polyline points="9 15 12 18 15 15" />
              </svg>
            </div>
            <div>
              <div class="pc-wz-title">创建项目</div>
              <div class="pc-wz-sub">填写基础信息，下一步选择绑定方式接入本地或远程目录</div>
            </div>
          </div>

          <div class="pc-wz-body">
            <div class="pc-wz-field">
              <div class="pc-wz-label">项目名称 <span class="pc-wz-req">*</span></div>
              <input
                v-model="wzName"
                class="pc-wz-input mono-text"
                placeholder="如 maozi-cloud-develop-admin"
                maxlength="64"
                spellcheck="false"
                :class="{ err: !!wzNameError }"
              />
              <div v-if="wzNameError" class="pc-wz-tip err">⚠ {{ wzNameError }}</div>
              <div v-else class="pc-wz-tip">仅支持字母、数字与 . _ - ，不允许中文</div>
            </div>
            <div class="pc-wz-field">
              <div class="pc-wz-label">别名 <span class="pc-wz-req">*</span></div>
              <input v-model="wzAlias" class="pc-wz-input" placeholder="展示在项目列表中的名称" maxlength="32" />
            </div>
            <div class="pc-wz-field">
              <div class="pc-wz-label">备注</div>
              <textarea
                v-model="wzRemark"
                class="pc-wz-input pc-wz-area"
                placeholder="项目用途、环境、注意事项等（可选）"
                maxlength="120"
                rows="2"
              ></textarea>
            </div>
          </div>

          <div class="pc-wz-foot">
            <button class="pc-wz-btn ghost" type="button" @click="wizardBack">
              <span class="pc-wz-arrow">←</span> 返回上一步
            </button>
            <button class="pc-wz-btn primary" type="button" :disabled="!wizardValid" @click="wizardNext">
              下一步 · 选择绑定方式
              <span class="pc-wz-arrow">→</span>
            </button>
          </div>
        </div>
      </div>

      <!-- 选择绑定方式（向导第 2 步） -->
      <div v-else-if="view === 'bind'" class="pc-wizard">
        <div class="pc-steps">
          <div class="pc-step done">
            <span class="pc-step-dot">✓</span>
            <span class="pc-step-label">填写项目信息</span>
          </div>
          <div class="pc-step-line lit"></div>
          <div class="pc-step active">
            <span class="pc-step-dot">2</span>
            <span class="pc-step-label">选择绑定方式</span>
          </div>
        </div>

        <div class="pc-unbound pc-unbound-wz">
          <div class="pc-wz-banner" v-if="wizardProject || pendingCreate">
            <span class="pc-wz-banner-ico">🚀</span>
            <span class="pc-wz-banner-text">
              正在为 <b>{{ wizardProject ? (wizardProject.alias || wizardProject.name) : (wzAlias.trim() || wzName.trim()) }}</b>
              <span class="mono-text pc-wz-banner-name">{{ wizardProject ? wizardProject.name : wzName.trim() }}</span> 选择绑定方式
            </span>
          </div>
          <div class="pc-options">
          <!-- 步骤一：选择本地 / 远程 -->
          <template v-if="!bindMode">
            <div class="pc-option" @click="bindMode = 'local'">
              <div class="pc-option-no">01</div>
              <div class="pc-option-ico dir">💻</div>
              <div class="pc-option-title">本地项目</div>
              <div class="pc-option-desc">在本地磁盘选择项目目录或拉取代码</div>
              <div class="pc-option-go">选择本地 →</div>
            </div>
            <div class="pc-option" @click="bindMode = 'remote'; loadSshConfigs()">
              <div class="pc-option-no">02</div>
              <div class="pc-option-ico ssh">🖥️</div>
              <div class="pc-option-title">远程服务器</div>
              <div class="pc-option-desc">SSH 登录远程 Linux 服务器绑定或拉取代码</div>
              <div class="pc-option-go">选择远程 →</div>
            </div>
          </template>
          <!-- 步骤二 -->
          <template v-else>
            <div class="pc-bind-back" @click="bindMode = ''; sshConnected = false">← 返回上一步</div>

            <!-- 远程：先连接 SSH -->
            <div v-if="bindMode === 'remote' && !sshConnected" class="pc-ssh-hero">
              <!-- 背景装饰 -->
              <div class="pc-ssh-hero-glow"></div>
              <div class="pc-ssh-hero-grid"></div>

              <!-- 顶部：标题 + 终端状态 -->
              <div class="pc-ssh-hero-top">
                <div class="pc-ssh-hero-left">
                  <div class="pc-ssh-hero-icon">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
                      <rect x="2" y="3" width="20" height="6" rx="2" />
                      <rect x="2" y="11" width="20" height="6" rx="2" />
                      <path d="M6 6h.01M6 14h.01" stroke-width="2.5" stroke-linecap="round" />
                    </svg>
                  </div>
                  <div>
                    <div class="pc-ssh-hero-title">SSH 远程连接</div>
                    <div class="pc-ssh-hero-sub">选择服务器 → 建立连接 → 浏览目录或拉取代码</div>
                  </div>
                </div>
                <div class="pc-ssh-hero-status" :class="{ connecting: sshTesting, error: !!sshError }">
                  <span class="pc-ssh-hero-status-dot"></span>
                  <span>{{ sshTesting ? 'CONNECTING' : sshError ? 'FAILED' : 'READY' }}</span>
                </div>
              </div>

              <!-- 服务器列表 -->
              <div class="pc-ssh-hero-list">
                <div v-if="sshConfigs.length === 0" class="pc-ssh-hero-empty">
                  <div class="pc-ssh-hero-empty-ico">
                    <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" stroke-linejoin="round">
                      <rect x="2" y="3" width="20" height="6" rx="2" />
                      <rect x="2" y="11" width="20" height="6" rx="2" />
                    </svg>
                  </div>
                  <div class="pc-ssh-hero-empty-title">暂无 Linux 服务器密钥</div>
                  <div class="pc-ssh-hero-empty-sub">到「密钥管理」添加 → 类型选 Linux 🐧 → 填写地址与凭据</div>
                </div>
                <div
                  v-for="c in sshConfigs"
                  :key="c.id"
                  class="pc-ssh-srv"
                  :class="{ selected: sshConfigId === c.id, testing: sshTesting && sshConfigId === c.id }"
                  @click="sshConfigId = c.id; sshError = ''"
                  @dblclick="sshConfigId = c.id; testSshFromBind()"
                >
                  <div class="pc-ssh-srv-led"><span></span></div>
                  <div class="pc-ssh-srv-body">
                    <div class="pc-ssh-srv-name">{{ c.name }}</div>
                    <div class="pc-ssh-srv-addr mono-text">{{ c.address || '未设置地址' }}</div>
                  </div>
                  <div class="pc-ssh-srv-right">
                    <span v-if="sshTesting && sshConfigId === c.id" class="pc-ssh-srv-spin"></span>
                    <svg v-else-if="sshConfigId === c.id" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" class="pc-ssh-srv-check">
                      <polyline points="20 6 9 17 4 12" />
                    </svg>
                    <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" class="pc-ssh-srv-arrow">
                      <path d="m9 18 6-6-6-6" />
                    </svg>
                  </div>
                </div>
              </div>

              <!-- 操作 -->
              <div v-if="sshConfigs.length > 0" class="pc-ssh-hero-actions">
                <button
                  class="pc-ssh-connect"
                  :disabled="!sshConfigId || sshTesting"
                  @click="testSshFromBind"
                >
                  <span v-if="sshTesting" class="pc-ssh-connect-spin"></span>
                  <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="pc-ssh-connect-ico">
                    <path d="M10 13a5 5 0 0 0 7.5.5l3-3a5 5 0 0 0-7-7l-1.7 1.7" />
                    <path d="M14 11a5 5 0 0 0-7.5-.5l-3 3a5 5 0 0 0 7 7l1.7-1.7" />
                  </svg>
                  {{ sshTesting ? '正在连接…' : '建立 SSH 连接' }}
                </button>
                <span class="pc-ssh-hero-tip">单击选中 · 双击直接连接</span>
              </div>

              <!-- 错误 -->
              <div v-if="sshError" class="pc-ssh-hero-err">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z" />
                  <line x1="12" y1="9" x2="12" y2="13" />
                  <line x1="12" y1="17" x2="12.01" y2="17" />
                </svg>
                <span>{{ sshError }}</span>
              </div>
            </div>

          
            <template v-if="bindMode === 'local' || sshConnected">
              <div class="pc-option" @click="bindMode === 'local' ? onPickDir() : openSshBrowser()">
                <div class="pc-option-no">01</div>
                <div class="pc-option-ico dir">📂</div>
                <div class="pc-option-title">选择目录</div>
                <div class="pc-option-desc">
                  {{ bindMode === 'local' ? '读取目录下 maozi-cloud-config.json 文件完成绑定' : '浏览远程目录，读取 maozi-cloud-config.json 完成绑定' }}
                </div>
                <div class="pc-option-go">开始绑定 →</div>
              </div>
              <div class="pc-option" @click="bindMode === 'local' ? openCloneDialog() : openSshCloneBrowser()">
                <div class="pc-option-no">02</div>
                <div class="pc-option-ico pull">⬇️</div>
                <div class="pc-option-title">拉取代码</div>
                <div class="pc-option-desc">
                  {{ bindMode === 'local' ? '选择 Git 密钥与目标目录，git clone 后自动绑定' : '选择远程父目录与 Git 密钥，SSH 在远程执行 git clone' }}
                </div>
                <div class="pc-option-go">开始拉取 →</div>
              </div>
            </template>
            </template>
          </div>
        </div>
      </div>

      <!-- 初次加载（state 返回前） -->
      <div v-else-if="!booted" class="pc-prj-empty">
        <span class="pc-env-spin pc-prj-boot-spin"></span>
        <div class="pc-prj-empty-title" style="margin-top: 14px">正在加载项目…</div>
      </div>

      <!-- 项目列表 -->
      <div v-else class="pc-projects">
        <div class="pc-prj-head">
          <div class="pc-prj-head-main">
            <div class="pc-prj-head-ico">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round">
                <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z" />
              </svg>
            </div>
            <div class="pc-prj-head-text">
              <div class="pc-prj-title">项目列表</div>
              <div class="pc-prj-sub">选择一个项目进入控制台，或创建新项目</div>
            </div>
            <span class="pc-prj-count">
              <b>{{ projectList.length }}</b> 个项目<em v-if="unboundCount > 0"> · {{ unboundCount }} 待绑定</em>
            </span>
          </div>
          <button class="pc-prj-create" type="button" @click="openCreateWizard">
            <span class="pc-prj-create-ico">＋</span> 创建项目
          </button>
        </div>

        <div v-if="projectList.length" class="pc-prj-grid">
          <div
            v-for="p in projectList"
            :key="p.id"
            class="pc-prj-card"
            :class="[`hue-${avatarHue(p.name)}`, { current: p.id === activeProjectId && !!p.binding }]"
            @click="openProject(p)"
          >
            <span class="pc-prj-glow" aria-hidden="true"></span>
            <button class="pc-prj-edit" title="编辑项目信息" type="button" @click.stop="openProjectEdit(p)">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M17 3a2.85 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z" />
                <path d="m15 5 4 4" />
              </svg>
            </button>
            <button class="pc-prj-del" title="删除项目" type="button" @click.stop="removeProjectEntry(p)">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <line x1="18" y1="6" x2="6" y2="18" />
                <line x1="6" y1="6" x2="18" y2="18" />
              </svg>
            </button>

            <div class="pc-prj-card-top">
              <div class="pc-prj-avatar">{{ avatarText(p) }}</div>
              <div class="pc-prj-id">
                <div class="pc-prj-alias">{{ p.alias || p.name }}</div>
                <div class="pc-prj-name mono-text">{{ p.name }}</div>
              </div>
              <span v-if="p.binding" class="pc-prj-mode" :class="p.binding.remote ? 'ssh' : 'local'">
                {{ p.binding.remote ? '🖥 SSH' : '💻 本地' }}
              </span>
              <span v-else class="pc-prj-mode none">⏳ 待绑定</span>
            </div>

            <div class="pc-prj-remark" :title="p.remark">{{ p.remark || '暂无备注' }}</div>

            <div v-if="p.binding?.remote" class="pc-prj-ssh mono-text" :title="`SSH ${p.binding.remote.user}@${p.binding.remote.host}:${p.binding.remote.port}`">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
                <rect x="2" y="3" width="20" height="6" rx="2" />
                <rect x="2" y="11" width="20" height="6" rx="2" />
                <path d="M6 6h.01M6 14h.01" stroke-width="2.4" stroke-linecap="round" />
              </svg>
              {{ p.binding.remote.user }}@{{ p.binding.remote.host }}:{{ p.binding.remote.port }}
            </div>

            <div class="pc-prj-path-row">
              <div class="pc-prj-path" :class="{ empty: !p.binding }" :title="p.binding?.path || ''">
                <span class="pc-prj-path-ico">{{ p.binding?.remote ? '🖥️' : '📂' }}</span>
                <span class="pc-prj-path-text mono-text">{{ p.binding?.path || '尚未绑定目录' }}</span>
              </div>
            </div>

            <div class="pc-prj-meta">
              <span>创建于 {{ fmtTime(p.createdAt) }}</span>
              <span class="pc-prj-right">
                <span v-if="p.id === activeProjectId && p.binding" class="pc-prj-current"><i></i>当前项目</span>
                <span class="pc-prj-enter">{{ p.binding ? '进入控制台 →' : '去绑定 →' }}</span>
              </span>
            </div>
          </div>
        </div>

        <div v-else class="pc-prj-empty">
          <span class="pc-prj-empty-blob b1" aria-hidden="true"></span>
          <span class="pc-prj-empty-blob b2" aria-hidden="true"></span>
          <div class="pc-prj-empty-ring">
            <div class="pc-prj-empty-ico">🗂️</div>
          </div>
          <div class="pc-prj-empty-title">还没有项目</div>
          <div class="pc-prj-empty-sub">创建一个项目，绑定本地或远程目录后开始管理</div>
          <button class="pc-prj-create big" type="button" @click="openCreateWizard">
            <span class="pc-prj-create-ico">＋</span> 创建项目
          </button>
        </div>
      </div>
    </div>

    <!-- ===== 拉取代码弹窗 ===== -->
    <el-dialog
      v-model="cloneVisible"
      width="640px"
      draggable
      append-to-body
      modal-class="pc-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">⬇️</div>
            <div>
              <div class="pcd-title">拉取代码并绑定</div>
              <div class="pcd-subtitle">使用 Git 类型密钥克隆 maozi-cloud 到本地，完成后自动读取 maozi-cloud-config.json 绑定</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="cloneVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div class="pcd-sec">
          <span class="pcd-sec-ico">🔑</span>
          <span class="pcd-sec-text">选择密钥</span>
          <span class="pcd-sec-line"></span>
        </div>
        <div class="pcd-field">
          <div class="pcd-label">Git 密钥 <span class="pcd-req">*</span></div>
          <el-select v-model="cloneSecretId" placeholder="选择用于拉取代码的 Git 密钥">
            <el-option
              v-for="s in secrets"
              :key="s.id"
              :label="`${s.name}（${(s.authType ?? 'password') === 'key' ? '密钥/Token' : '账密'}${s.password ? '' : ' · 未填写凭据'}）`"
              :value="s.id"
              :disabled="!s.password"
            />
          </el-select>
          <div v-if="secrets.length === 0" class="pcd-hint warn">
            密钥管理中暂无 Git 类型密钥，请先到「密钥管理」添加（类型选择 Git）并填写账号 / 密码
          </div>
        </div>

        <div class="pcd-sec pcd-sec-dest">
          <span class="pcd-sec-ico">📂</span>
          <span class="pcd-sec-text">目标目录</span>
          <span class="pcd-sec-line"></span>
        </div>
        <div class="pcd-field">
          <div class="pcd-label">系统目录 <span class="pcd-req">*</span></div>
          <div class="pcd-dest">
            <el-input v-model="cloneDest" readonly placeholder="选择代码要存放的系统目录" class="mono-cell" />
            <button class="pcd-pick" type="button" @click="pickCloneDest">选择目录</button>
          </div>
          <div class="pcd-hint">代码将克隆到所选目录下的 maozi-cloud 子目录</div>
        </div>

        <!-- git 实时日志 -->
        <div v-if="cloning || cloneLogs.length" class="pcd-log-box">
          <div class="pcd-log-head">
            <span class="pcd-log-dot" :class="{ running: cloning }"></span>
            git 输出
          </div>
          <div class="pcd-log" ref="logBox">
            <div v-for="(l, i) in cloneLogs" :key="i" class="pcd-log-line">{{ l }}</div>
          </div>
        </div>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn ghost" type="button" @click="cloneVisible = false">取消</button>
          <button class="pcd-btn primary" type="button" :disabled="cloning" @click="startClone">
            <span v-if="cloning" class="pcd-spin"></span>
            {{ cloning ? '拉取中…' : '开始拉取' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 执行日志弹窗：多会话执行历史 + 当前会话日志（各类部署 / compose / git 等操作共用） ===== -->
    <el-dialog
      v-model="scriptVisible"
      width="92%"
      draggable
      append-to-body
      modal-class="pc-dlg pc-slg-dlg"
      :show-close="false"
      :close-on-click-modal="false"
      :before-close="onBeforeScriptClose"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">{{ scriptIcon }}</div>
            <div>
              <div class="pcd-title">{{ scriptTitle }}</div>
              <div class="pcd-subtitle">{{ scriptSub }}</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="onCloseScript">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div class="pcd-sess-wrap">
          <!-- 左：执行历史列表（名字 / 状态 / 耗时 / 开始时间），点击行切换右侧日志详情 -->
          <div class="pcd-sess-list">
            <div class="pcd-sess-head">
              <span class="pcd-sess-head-title">执行历史</span>
              <span class="pcd-sess-head-info">
                <span v-if="runningSessionCount" class="pcd-sess-head-run">{{ runningSessionCount }} 运行中</span>
                <button v-if="hasEndedSessions" class="pcd-sess-clear" type="button" @click="clearEndedSessions">清空</button>
              </span>
            </div>
            <div class="pcd-sess-rows">
              <button
                v-for="s in sessionList"
                :key="s.id"
                type="button"
                class="pcd-sess-row"
                :class="{ active: s.id === activeSid }"
                @click="focusSession(s.id)"
              >
                <span class="pcd-sess-ico">{{ s.icon }}</span>
                <span class="pcd-sess-main">
                  <span class="pcd-sess-name" :title="s.label">{{ s.label }}</span>
                  <span class="pcd-sess-meta">
                    <span class="pcd-sess-st" :class="sessionState(s)"><i class="pcd-sess-st-dot"></i>{{ sessionStateText(s) }}</span>
                    <span class="pcd-sess-start">{{ fmtSessionStart(s.startedAt) }}</span>
                  </span>
                </span>
                <span class="pcd-sess-side">
                  <span class="pcd-sess-dur" :class="{ run: s.running }">{{ sessionDuration(s) }}</span>
                  <span v-if="!s.running" class="pcd-sess-x" title="移除该记录" @click.stop="removeSession(s.id)">✕</span>
                </span>
              </button>
              <div v-if="sessions.length === 0" class="pcd-sess-empty">
                <span class="pcd-sess-empty-ico">🗂️</span>
                <span class="pcd-sess-empty-text">暂无执行记录</span>
                <span class="pcd-sess-empty-tip">操作执行后在此展示历史</span>
              </div>
            </div>
          </div>

          <!-- 右：当前选中会话的日志详情 -->
          <div class="pcd-log-box">
            <div class="pcd-log-head">
              <span class="pcd-log-dot" :class="{ running: scriptRunning }"></span>
              <span>脚本输出</span>
              <span class="pcd-log-status">
                {{
                  scriptRunning
                    ? `运行中 · 已 ${scriptElapsedText}`
                    : scriptStatus === 'ok'
                      ? `已结束 · 成功 · 耗时 ${scriptElapsedText}`
                      : scriptStatus === 'fail'
                        ? `已结束 · 失败 · 耗时 ${scriptElapsedText}`
                        : '待执行'
                }}
              </span>
            </div>
            <div class="pcd-log pcd-log-tall" ref="scriptLogBox">
              <!-- 无分段（未开启接口不停机更新）：平铺渲染 -->
              <template v-if="scriptPhases.length === 0">
                <div v-for="(l, i) in scriptLogs" :key="i" class="pcd-log-line">{{ l }}</div>
                <div v-if="scriptLogs.length === 0" class="pcd-log-empty">等待脚本输出…</div>
              </template>
              <!-- 三段式（接口不停机更新）：准备日志 → 启动备份服务 / 主操作 / 关闭备份服务（可折叠）→ 收尾汇总 -->
              <template v-else>
                <div v-for="(l, i) in scriptPhaseHeadLines" :key="`h${i}`" class="pcd-log-line">{{ l }}</div>
                <div v-for="(ph, pi) in scriptPhases" :key="`p${pi}`" class="pcd-phase">
                  <button class="pcd-phase-head" type="button" @click="ph.collapsed = !ph.collapsed">
                    <span class="pcd-phase-arrow" :class="{ folded: ph.collapsed }">▶</span>
                    <span class="pcd-phase-title">{{ ph.title }}</span>
                    <span class="pcd-phase-meta">
                      <span class="pcd-phase-status">
                        <span v-if="isPhaseLive(pi)" class="pcd-phase-st live"><i class="pcd-phase-dot"></i>运行中</span>
                        <span v-else-if="ph.status === 'ok'" class="pcd-phase-st ok">✓ 完成</span>
                        <span v-else-if="ph.status === 'fail'" class="pcd-phase-st fail">⚠ 失败</span>
                      </span>
                      <span class="pcd-phase-dur">{{ phaseDuration(ph, isPhaseLive(pi)) }}</span>
                      <span class="pcd-phase-count">{{ ph.logs.length }} 行</span>
                    </span>
                  </button>
                  <div v-if="!ph.collapsed" class="pcd-phase-body">
                    <div v-for="(l, i) in ph.logs" :key="i" class="pcd-log-line">{{ l }}</div>
                  </div>
                </div>
                <div v-for="(l, i) in scriptPhaseTailLines" :key="`t${i}`" class="pcd-log-line">{{ l }}</div>
              </template>
            </div>
          </div>
        </div>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <!-- 拉取代码会话不提供后台运行：克隆需关注结果且很快结束 -->
          <button
            v-if="scriptRunning && activeSession?.action.type !== 'sshClone'"
            class="pcd-btn ghost"
            type="button"
            @click="onRunBackground"
          >
            后台运行
          </button>
          <button class="pcd-btn ghost" type="button" @click="onCloseScript">
            {{ scriptRunning ? '中断执行' : '关闭' }}
          </button>
          <button
            v-if="scriptRunning || activeSession?.action.type !== 'sshClone'"
            class="pcd-btn primary"
            type="button"
            :disabled="scriptRunning"
            @click="onRerunLast"
          >
            <span v-if="scriptRunning" class="pcd-spin"></span>
            {{ scriptRunning ? '运行中…' : '重新执行' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 环境设置弹窗：进度总览 + 搜索筛选 + 分组卡片（系统环境分节写入 shell 配置，.env 分节写入业务 .env，均不备份） ===== -->
    <el-dialog
      v-model="envVisible"
      width="780px"
      draggable
      append-to-body
      modal-class="pc-dlg pev-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">🔧</div>
            <div>
              <div class="pcd-title">环境设置</div>
              <div class="pcd-subtitle">取值优先「应用」.env，其次「全局」系统环境变量 · 应用写 .env 文件、全局写 shell 配置</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="envVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div v-if="envLoading" class="pev-state"><span class="pc-env-spin"></span>正在读取环境变量…</div>
        <div v-else-if="envError" class="pev-state error"><span class="pev-state-ico">⚠️</span>{{ envError }}</div>
        <div v-else-if="envTotalCount === 0" class="pev-state">environment_variable.json 中没有定义变量</div>
        <template v-else>
          <!-- 分节 Tab：environment_variable.json 的一级属性；>1 节时展示 -->
          <div v-if="envSections.length > 1" class="pev-tabs">
            <button
              v-for="s in envSections"
              :key="s.name"
              class="pev-tab"
              :class="{ active: activeEnvSection?.name === s.name }"
              type="button"
              @click="switchEnvTab(s.name)"
            >
              {{ s.name }}<em class="mono-text">{{ envSectionCount(s) }}</em>
            </button>
            <span class="pev-tabs-note" :title="activeEnvSection?.source === 'file' ? `读写 ${activeEnvSection.file ?? '.env'}` : '读写系统环境变量 · 写入 shell 配置'">
              {{ activeEnvSection?.source === 'file' ? `读写 ${envFileNameOf(activeEnvSection)}` : '读写系统环境变量' }}
            </span>
          </div>

          <!-- 进度总览：环形就绪度仪表 + 状态徽标 -->
          <div class="pev-hero" :class="{ done: envProgressPct === 100 }">
            <div class="pev-ring" :style="envRingStyle">
              <div class="pev-ring-core">
                <span class="pev-ring-val mono-text">{{ envProgressPct }}<em>%</em></span>
              </div>
            </div>
            <div class="pev-hero-text">
              <div class="pev-hero-title">
                环境变量就绪度
                <span v-if="envProgressPct === 100" class="pev-done-badge">✅ 全部就绪</span>
              </div>
              <div class="pev-hero-sub">
                {{ envSetCount }} / {{ envTotalCount }} 项已配置 ·
                {{
                  activeEnvSection?.source === 'file'
                    ? '修改写入 .env 文件 · 容器重新编排即生效'
                    : envRemote
                      ? 'SSH 写入远程 shell 配置，自动备份'
                      : '修改写入 shell 配置并自动备份'
                }}
              </div>
              <div class="pev-hero-chips">
                <span v-if="envMissingCount" class="pev-stat warn">⚠ {{ envMissingCount }} 未设置</span>
                <span v-if="envDisabledCount" class="pev-stat off">{{ envDisabledCount }} 已禁用</span>
                <span class="pev-stat ok">✓ {{ envSetCount }} 已设置</span>
              </div>
            </div>
          </div>

          <!-- 控制条：搜索 + 状态筛选 -->
          <div class="pev-ctrl">
            <div class="pev-search">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="pev-search-ico">
                <circle cx="11" cy="11" r="7" />
                <path d="m20 20-3.5-3.5" />
              </svg>
              <input v-model="envSearch" type="text" placeholder="搜索变量名 / 中文名 / 值…" />
              <button v-if="envSearch" class="pev-search-clear" type="button" title="清空" @click="envSearch = ''">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="m6 6 12 12M18 6 6 18" /></svg>
              </button>
            </div>
            <div class="pev-filters">
              <button class="pev-filter" :class="{ active: envFilter === 'all' }" type="button" @click="envFilter = 'all'">
                全部<em class="mono-text">{{ envTotalCount }}</em>
              </button>
              <button v-if="envMissingCount" class="pev-filter miss" :class="{ active: envFilter === 'missing' }" type="button" @click="envFilter = 'missing'">
                未设置<em class="mono-text">{{ envMissingCount }}</em>
              </button>
              <button v-if="envDisabledCount" class="pev-filter off" :class="{ active: envFilter === 'off' }" type="button" @click="envFilter = 'off'">
                已禁用<em class="mono-text">{{ envDisabledCount }}</em>
              </button>
            </div>
          </div>

          <!-- 分组列表：渐变徽章标题 + 分层容器 -->
          <div v-for="(g, gi) in envViewGroups" :key="g.name || gi" class="pev-group">
            <div v-if="g.name" class="pev-group-name">
              <span class="pev-group-badge" :style="{ background: groupGrad(gi) }">{{ g.name.slice(0, 1) }}</span>
              <span class="pev-group-title">{{ g.name }}</span>
              <span class="pev-group-count mono-text">{{ g.items.length }} 项</span>
              <span class="pev-group-line"></span>
            </div>
            <div class="pev-group-body">
              <div
              v-for="(it, ii) in g.items"
              :key="it.key"
              class="pev-item"
              :class="{
                editing: envEditing === it.key,
                ok: it.found && it.enabled,
                missing: !it.found,
                off: it.found && !it.enabled
              }"
              :style="{ animationDelay: `${Math.min(ii * 0.04, 0.24)}s` }"
            >
              <!-- 编辑态：整行展开成全宽大编辑区，长值（如 JVM 参数）完整可见 -->
              <div v-if="envEditing === it.key" class="pev-edit">
                <div class="pev-edit-head">
                  <span class="pev-dot"></span>
                  <span class="pev-name">{{ it.label }}</span>
                  <span v-if="isSecretEnv(it)" class="pev-secret" title="敏感变量，默认打码显示">🔒</span>
                  <span class="pev-key mono-text" :title="it.key">{{ it.key }}</span>
                </div>
                <el-input
                  v-if="isSecretEnv(it)"
                  v-model="envDraft"
                  size="default"
                  class="pev-input"
                  show-password
                  :placeholder="`输入 ${it.key} 的值`"
                  :disabled="envSaving"
                  @keyup.enter="saveEnvEdit(it)"
                  @keyup.esc="envEditing = ''"
                />
                <el-input
                  v-else
                  v-model="envDraft"
                  type="textarea"
                  :autosize="{ minRows: 2, maxRows: 8 }"
                  class="pev-input-lg"
                  :placeholder="`输入 ${it.key} 的值（单行）`"
                  :disabled="envSaving"
                  @keydown.enter.exact.prevent="saveEnvEdit(it)"
                  @keydown.esc="envEditing = ''"
                />
                <div class="pev-edit-ops">
                  <button class="pev-save" type="button" :disabled="envSaving" @click="saveEnvEdit(it)">
                    <span v-if="envSaving" class="pc-env-act-spin"></span>
                    <template v-else>✓ 保存</template>
                  </button>
                  <button class="pev-cancel" type="button" :disabled="envSaving" @click="envEditing = ''">取消</button>
                  <span class="pev-edit-hint">Enter 保存 · Esc 取消</span>
                </div>
              </div>

              <template v-else>
              <div class="pev-item-main">
                <div class="pev-item-label">
                  <span class="pev-dot"></span>
                  <span class="pev-name">{{ it.label }}</span>
                  <span v-if="isSecretEnv(it)" class="pev-secret" title="敏感变量，默认打码显示">🔒</span>
                </div>
                <span class="pev-key mono-text" :title="it.key">{{ it.key }}</span>
              </div>

              <div class="pev-item-side">
                <template v-if="it.found">
                  <span v-if="it.source" class="pev-src">{{ it.source }}</span>
                  <span
                    class="pev-value mono-text"
                    :class="{ disabled: !it.enabled }"
                    :title="isSecretEnv(it) && !envRevealed.has(it.key) ? '敏感值已打码' : it.value"
                    >{{ envDisplay(it) }}</span
                  >
                  <span v-if="!it.enabled" class="pev-tag off">已禁用</span>
                  <button
                    v-if="isSecretEnv(it)"
                    class="pev-ghost-btn"
                    type="button"
                    :title="envRevealed.has(it.key) ? '隐藏明文' : '显示明文'"
                    @click="toggleEnvReveal(it.key)"
                  >
                    {{ envRevealed.has(it.key) ? '🙈' : '👁' }}
                  </button>
                  <button class="pev-ghost-btn" type="button" title="修改值" @click="startEnvEdit(it)">✏️</button>
                  <button class="pev-ghost-btn" type="button" title="复制值" @click="copyEnvValue(it)">⧉</button>
                </template>
                <template v-else>
                  <span class="pev-tag missing">未设置</span>
                  <button class="pev-set" type="button" @click="startEnvEdit(it)">＋ 设置值</button>
                </template>
              </div>
              </template>
            </div>
            </div>
          </div>

          <div v-if="envViewGroups.length === 0" class="pev-none">{{ envEmptyText }}</div>
        </template>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn primary" type="button" @click="envVisible = false">关闭</button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 初始化镜像弹窗：init_base_image.json（key=镜像名 value=构建目录）+ docker images 存在状态 + 构建 ===== -->
    <el-dialog
      v-model="initImagesVisible"
      width="640px"
      draggable
      append-to-body
      modal-class="pc-dlg pev-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">📦</div>
            <div>
              <div class="pcd-title">初始化镜像</div>
              <div class="pcd-subtitle">init_base_image.json · key = 镜像名 · value = 构建目录 · docker buildx build 实时输出</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="initImagesVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div v-if="initImagesLoading" class="pev-state"><span class="pc-env-spin"></span>正在读取镜像清单…</div>
        <div v-else-if="initImagesError" class="pev-state error"><span class="pev-state-ico">⚠️</span>{{ initImagesError }}</div>
        <div v-else-if="initImages.length === 0" class="pev-state">init_base_image.json 中没有定义镜像</div>
        <div v-else class="pim-list">
          <div v-for="img in initImages" :key="img.name" class="pim-row" :class="{ ok: img.exists }">
            <div class="pim-main">
              <span class="pim-name mono-text" :title="img.name">{{ img.name }}</span>
              <span class="pim-dir mono-text" :title="img.dir">{{ img.dir }}</span>
            </div>
            <template v-if="img.exists">
              <span class="pim-tag ok">✓ 已存在</span>
              <button
                class="pim-build force"
                type="button"
                title="忽略已存在状态，重新执行 docker buildx build 覆盖镜像"
                :disabled="runningOf((a) => a.type === 'initImage' && a.image === img.name)"
                @click="onInitImageBuild(img.name)"
              >
                {{ runningOf((a) => a.type === 'initImage' && a.image === img.name) ? '⏳ 构建中' : '🔁 强制重新构建' }}
              </button>
            </template>
            <template v-else>
              <span class="pim-tag miss">未构建</span>
              <button
                class="pim-build"
                type="button"
                :disabled="runningOf((a) => a.type === 'initImage' && a.image === img.name)"
                @click="onInitImageBuild(img.name)"
              >
                {{ runningOf((a) => a.type === 'initImage' && a.image === img.name) ? '⏳ 构建中' : '🔨 构建' }}
              </button>
            </template>
          </div>
        </div>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button
            class="pcd-btn plain"
            type="button"
            title="Maven 编译 maozi-cloud-agent-opentelemetry，产物 jar 覆盖到 business-jdk 镜像目录"
            :disabled="runningOf((a) => a.type === 'agentUpdate')"
            @click="onAgentUpdate"
          >
            {{ runningOf((a) => a.type === 'agentUpdate') ? '⏳ 探针更新中' : '🛰 探针更新' }}
          </button>
          <button class="pcd-btn plain" type="button" @click="loadInitImages">⟳ 刷新</button>
          <button class="pcd-btn primary" type="button" @click="initImagesVisible = false">关闭</button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== Maven 配置弹窗：mvn -v 定位安装目录，编辑 conf/settings.xml（保存直接覆盖，不备份） ===== -->
    <el-dialog
      v-model="mavenVisible"
      width="760px"
      draggable
      append-to-body
      modal-class="pc-dlg pev-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">🪶</div>
            <div>
              <div class="pcd-title">Maven 配置</div>
              <div class="pcd-subtitle">mvn -v 解析安装目录 · 编辑 conf/settings.xml · 直接保存</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="mavenVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div v-if="mavenLoading" class="pev-state"><span class="pc-env-spin"></span>正在执行 mvn -v 探测安装目录…</div>
        <div v-else-if="mavenError" class="pev-state error"><span class="pev-state-ico">⚠️</span>{{ mavenError }}</div>
        <template v-else-if="mavenData">
          <!-- 信息横幅：版本 + 安装目录 + 配置文件路径 -->
          <div class="pmc-banner">
            <div class="pmc-banner-row">
              <span class="pmc-ver">🪶 Apache Maven {{ mavenData.version || '?' }}</span>
              <span class="pmc-home mono-text" :title="mavenData.home">📁 {{ mavenData.home }}</span>
            </div>
            <div class="pmc-banner-row">
              <span class="pmc-file mono-text" :title="mavenData.settingsFile">⚙️ {{ mavenData.settingsFile }}</span>
              <span v-if="!mavenData.exists" class="pmc-miss">文件不存在 · 保存时新建</span>
            </div>
          </div>

          <!-- 编辑器卡：文件头（红黄绿点 + 文件名 + XML 校验）+ 行号槽 + 编辑区 + 状态栏 -->
          <div class="pmc-editor-card">
            <div class="pmc-editor-head">
              <span class="pmc-dots"><i></i><i></i><i></i></span>
              <span class="pmc-editor-file mono-text">settings.xml</span>
              <span v-if="xmlCheck" class="pmc-check" :class="xmlCheck.cls">{{ xmlCheck.text }}</span>
            </div>
            <div class="pmc-editor-wrap">
              <div ref="pmcGutter" class="pmc-gutter mono-text"><span v-for="n in mavenLineCount" :key="n">{{ n }}</span></div>
              <textarea
                ref="pmcArea"
                v-model="mavenContent"
                class="pmc-area mono-text"
                spellcheck="false"
                placeholder="<settings xmlns=&quot;http://maven.apache.org/SETTINGS/1.2.0&quot;> … </settings>"
                @scroll="syncPmcGutter"
                @keydown.tab.prevent="onPmcTab"
              ></textarea>
            </div>
            <div class="pmc-status">
              <span>{{ mavenLineCount }} 行 · {{ fmtBytes(mavenBytes) }}{{ mavenData.exists ? '' : ' · 新文件' }}</span>
              <span>💾 直接保存</span>
            </div>
          </div>
        </template>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn plain" type="button" :disabled="mavenLoading || mavenSaving" @click="loadMavenConfig">⟳ 刷新</button>
          <button class="pcd-btn ghost" type="button" @click="mavenVisible = false">取消</button>
          <button
            class="pcd-btn primary"
            type="button"
            :disabled="mavenLoading || mavenSaving || !!mavenError"
            @click="saveMavenConfig"
          >
            {{ mavenSaving ? '保存中…' : '💾 保存' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== Git 配置弹窗：查看/修改绑定项目的 .git/config（保存直接覆盖，不备份） ===== -->
    <el-dialog
      v-model="gitVisible"
      width="760px"
      draggable
      append-to-body
      modal-class="pc-dlg pev-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">🌿</div>
            <div>
              <div class="pcd-title">Git 配置</div>
              <div class="pcd-subtitle">绑定项目 .git/config · 查看与修改 · 直接保存</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="gitVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div v-if="gitLoading" class="pev-state"><span class="pc-env-spin"></span>正在读取 .git/config…</div>
        <div v-else-if="gitError" class="pev-state error"><span class="pev-state-ico">⚠️</span>{{ gitError }}</div>
        <template v-else>
          <!-- 信息横幅：配置文件路径（远端用户、remote 地址等核心配置都在这个文件里） -->
          <div class="pmc-banner">
            <div class="pmc-banner-row">
              <span class="pmc-file mono-text" :title="gitFile">📄 {{ gitFile }}</span>
              <span class="pmc-home">remote / user / credential 等仓库配置</span>
            </div>
          </div>

          <!-- 编辑器卡：文件头（红黄绿点 + 文件名）+ 行号槽 + 编辑区 + 状态栏 -->
          <div class="pmc-editor-card">
            <div class="pmc-editor-head">
              <span class="pmc-dots"><i></i><i></i><i></i></span>
              <span class="pmc-editor-file mono-text">.git/config</span>
            </div>
            <div class="pmc-editor-wrap">
              <div ref="gcxGutter" class="pmc-gutter mono-text"><span v-for="n in gitLineCount" :key="n">{{ n }}</span></div>
              <textarea
                ref="gcxArea"
                v-model="gitContent"
                class="pmc-area mono-text"
                spellcheck="false"
                placeholder="[core]&#10;\trepositoryformatversion = 0&#10; …"
                @scroll="syncGcxGutter"
                @keydown.tab.prevent="onGcxTab"
              ></textarea>
            </div>
            <div class="pmc-status">
              <span>{{ gitLineCount }} 行 · {{ fmtBytes(gitBytes) }}</span>
              <span>💾 直接保存（不备份）· 修改 remote 后下次拉取生效</span>
            </div>
          </div>
        </template>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn plain" type="button" :disabled="gitLoading || gitSaving" @click="loadGitConfig">⟳ 刷新</button>
          <button class="pcd-btn ghost" type="button" @click="gitVisible = false">取消</button>
          <button
            class="pcd-btn primary"
            type="button"
            :disabled="gitLoading || gitSaving || !!gitError"
            @click="saveGitConfig"
          >
            {{ gitSaving ? '保存中…' : '💾 保存' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== Docker 配置弹窗：daemon.json 按平台解析（mac/Win=~/.docker，Linux=/etc/docker 优先），编辑保存（不备份） ===== -->
    <el-dialog
      v-model="dockerVisible"
      width="760px"
      draggable
      append-to-body
      modal-class="pc-dlg pev-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">🐳</div>
            <div>
              <div class="pcd-title">Docker 配置</div>
              <div class="pcd-subtitle">daemon.json 按平台解析 · 编辑保存 · 重启 Docker 后生效</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="dockerVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div v-if="dockerLoading" class="pev-state"><span class="pc-env-spin"></span>正在解析 daemon.json 路径…</div>
        <div v-else-if="dockerError" class="pev-state error"><span class="pev-state-ico">⚠️</span>{{ dockerError }}</div>
        <template v-else-if="dockerData">
          <!-- 信息横幅：版本 + 平台 + 配置文件路径 -->
          <div class="pmc-banner">
            <div class="pmc-banner-row">
              <span class="pmc-ver">🐳 Docker {{ dockerData.version || '?' }}</span>
              <span class="pmc-plat">🖥 {{ dockerData.platform }}</span>
              <span class="pmc-home mono-text" :title="dockerData.configFile">📁 {{ dockerData.configFile }}</span>
            </div>
            <div v-if="!dockerData.exists" class="pmc-banner-row">
              <span class="pmc-miss">daemon.json 不存在 · 保存时新建（Linux 的 /etc/docker 需要 root 权限）</span>
            </div>
          </div>

          <!-- 编辑器卡：文件头（红黄绿点 + 文件名 + JSON 校验）+ 行号槽 + 编辑区 + 状态栏 -->
          <div class="pmc-editor-card">
            <div class="pmc-editor-head">
              <span class="pmc-dots"><i></i><i></i><i></i></span>
              <span class="pmc-editor-file mono-text">daemon.json</span>
              <span v-if="jsonCheck" class="pmc-check" :class="jsonCheck.cls">{{ jsonCheck.text }}</span>
            </div>
            <div class="pmc-editor-wrap">
              <div ref="dcxGutter" class="pmc-gutter mono-text"><span v-for="n in dockerLineCount" :key="n">{{ n }}</span></div>
              <textarea
                ref="dcxArea"
                v-model="dockerContent"
                class="pmc-area mono-text"
                spellcheck="false"
                placeholder='{ "registry-mirrors": ["https://docker.mirrors.example.com"] }'
                @scroll="syncDcxGutter"
                @keydown.tab.prevent="onDcxTab"
              ></textarea>
            </div>
            <div class="pmc-status">
              <span>{{ dockerLineCount }} 行 · {{ fmtBytes(dockerBytes) }}{{ dockerData.exists ? '' : ' · 新文件' }}</span>
              <span>💾 直接保存 · 重启 Docker 后生效</span>
            </div>
          </div>
        </template>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn" type="button" :disabled="dockerLoading || dockerSaving || dockerRestarting" @click="loadDockerConfig">⟳ 刷新</button>
          <button class="pcd-btn ghost" type="button" @click="dockerVisible = false">取消</button>
          <button
            class="pcd-btn"
            type="button"
            :disabled="dockerLoading || dockerSaving || dockerRestarting || !!dockerError"
            @click="restartDocker"
          >
            {{ dockerRestarting ? '🔄 重启中…' : '🔄 重启 Docker' }}
          </button>
          <button
            class="pcd-btn primary"
            type="button"
            :disabled="dockerLoading || dockerSaving || dockerRestarting || !!dockerError"
            @click="saveDockerConfig"
          >
            {{ dockerSaving ? '保存中…' : '💾 保存' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== JVM 参数调优弹窗：小内存容器参数逐项设置，实时生成完整启动参数（一键复制 / 写入业务 .env） ===== -->
    <el-dialog
      v-model="jvmVisible"
      width="820px"
      draggable
      append-to-body
      modal-class="pc-dlg pjvm-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">☕</div>
            <div>
              <div class="pcd-title">JVM 参数调优</div>
              <div class="pcd-subtitle">堆 / 栈 / 元空间 / GC 逐项设置 · 实时生成完整启动参数 · 一键复制</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="jvmVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <!-- 内存构成仪表盘：环形占比图（堆/元空间/代码缓存/直接内存，填线程数时附加线程栈段）+ 图例 + 合计 -->
        <div class="pjvm-hero">
          <div class="pjvm-hero-glow g1"></div>
          <div class="pjvm-hero-glow g2"></div>
          <div
            class="pjvm-donut"
            :style="{ background: jvmSegs.gradient }"
            :title="jvmThreadsTotalMb > 0 ? `固定占用 ${jvmFixedTotalText} + 线程栈 ${Math.round(jvmThreadsTotalMb)}m（${jvmThreadsCount} 线程 × ${jvmUnitText('xss')}）` : `固定占用 ${jvmFixedTotalText}（未填线程数，不含线程栈）`"
          >
            <div class="pjvm-donut-core">
              <span class="pjvm-donut-val mono-text">{{ jvmMemTotalText }}</span>
              <span class="pjvm-donut-cap">总预估</span>
            </div>
          </div>
          <div class="pjvm-hero-main">
            <div class="pjvm-hero-title">
              内存构成预估
              <span class="pjvm-tag" :class="{ bad: jvmHeapWarn }">{{ jvmHeapWarn ? '⚠ Xms 大于 Xmx' : '✓ 参数有效' }}</span>
            </div>
            <div class="pjvm-legend">
              <span v-for="s in jvmSegs.parts" :key="s.key" class="pjvm-legend-item">
                <i class="pjvm-legend-dot" :style="{ background: s.color }"></i>
                {{ s.label }}
                <b class="mono-text">{{ jvmUnitText(s.key) }}</b>
                <em class="mono-text">{{ jvmSegs.total > 0 ? Math.round((s.mb / jvmSegs.total) * 100) + '%' : '' }}</em>
              </span>
              <span class="pjvm-legend-item pjvm-legend-threads">
                <i class="pjvm-legend-dot" style="background: #cbd5e1"></i>
                线程栈
                <b class="mono-text">{{ jvmUnitText('xss') }}</b>
                ×
                <input
                  v-model="jvmThreads"
                  type="number"
                  class="pjvm-threads-input mono-text"
                  min="0"
                  title="填写线程数，按 线程数 × Xss 预估线程栈总占用"
                />
                线程
                <em class="mono-text" :title="jvmThreadsTotalMb > 0 ? `占总预估 ${Math.round((jvmThreadsTotalMb / jvmSegs.total) * 100)}%` : ''">{{ jvmThreadsMbText }}</em>
              </span>
            </div>
            <div class="pjvm-hero-sub">压缩类空间计入元空间 · 直接内存不设置时默认约等于 Xmx · 容器内存配额建议 ≥ 总预估</div>
          </div>
        </div>

        <!-- 推荐方案：一键套用整组模板（内存数值 + GC + bool 开关） -->
        <div class="pjvm-presets">
          <span class="pjvm-presets-label">🎛 推荐方案</span>
          <div class="pjvm-presets-row">
            <button
              v-for="ps in JVM_PRESETS"
              :key="ps.key"
              type="button"
              class="pjvm-preset"
              :class="{ active: jvmActivePreset === ps.key }"
              :title="ps.tip"
              @click="applyJvmPreset(ps)"
            >
              {{ ps.icon }} {{ ps.label }}<em class="mono-text">{{ jvmPresetTotalText(ps) }}</em>
            </button>
          </div>
        </div>

        <!-- 参数清单：紧凑图标卡 = 图标 + 名称 + 数值单位组合框（GC 为选项）+ 开关 + 描述两行 -->
        <div class="pjvm-grid">
          <div
            v-for="(p, pi) in jvmParams"
            :key="p.key"
            class="pjvm-item"
            :class="{ off: !jvmState.on[p.key], warn: p.key === 'xms' && jvmHeapWarn }"
            :style="{ animationDelay: `${Math.min(pi * 0.04, 0.28)}s` }"
          >
            <div class="pjvm-item-top">
              <span class="pjvm-ico" :style="{ background: p.grad }">{{ p.icon }}</span>
              <div class="pjvm-item-name">{{ p.name }}</div>
              <template v-if="p.kind === 'gc'">
                <el-select v-model="jvmState.gc" class="pjvm-sel" :disabled="!jvmState.on[p.key]">
                  <el-option v-for="g in JVM_GC_OPTIONS" :key="g.value" :label="g.label" :value="g.value" />
                </el-select>
              </template>
              <!-- bool 型参数（预触 / 显式 GC 等）无输入控件，仅由右上角滑块开关控制 -->
              <template v-else-if="p.kind === 'bool'"></template>
              <template v-else-if="p.kind === 'pause'">
                <div class="pjvm-inputgrp">
                  <input
                    v-model="jvmState.val[p.key]"
                    type="number"
                    class="pjvm-num mono-text"
                    :min="p.min"
                    :disabled="!jvmState.on[p.key]"
                  />
                  <span class="pjvm-unit-fix mono-text">ms</span>
                </div>
              </template>
              <template v-else>
                <div class="pjvm-inputgrp">
                  <input
                    v-model="jvmState.val[p.key]"
                    type="number"
                    class="pjvm-num mono-text"
                    :min="p.min"
                    :disabled="!jvmState.on[p.key]"
                  />
                  <el-select v-model="jvmState.unit[p.key]" class="pjvm-unit-sel" :disabled="!jvmState.on[p.key]">
                    <el-option v-for="u in p.units" :key="u" :label="u" :value="u" />
                  </el-select>
                </div>
              </template>
              <label
                class="pjvm-item-switch"
                :title="(p.key === 'gcPause' || p.needConcurrentGc) && !jvmGcSupportsPause ? '当前收集器不支持该参数（需 G1 / ZGC / CMS）' : p.needG1 && !jvmGcIsG1 ? '仅 G1 支持该参数' : jvmState.on[p.key] ? '包含该参数' : '未包含'"
              >
                <input
                  v-model="jvmState.on[p.key]"
                  type="checkbox"
                  :disabled="((p.key === 'gcPause' || p.needConcurrentGc) && !jvmGcSupportsPause) || (p.needG1 && !jvmGcIsG1)"
                />
                <span class="pjvm-switch-track"><span class="pjvm-switch-dot"></span></span>
              </label>
            </div>
            <div class="pjvm-item-desc" :title="p.desc">
              <template v-if="(p.key === 'gcPause' || p.needConcurrentGc) && !jvmGcSupportsPause">
                <span class="pjvm-pause-warn">⚠ 当前收集器不支持该参数（需 G1 / ZGC / CMS）· 已自动移除，切换后恢复</span>
              </template>
              <template v-else-if="p.needG1 && !jvmGcIsG1">
                <span class="pjvm-pause-warn">⚠ 仅 G1 支持该参数 · 已自动移除，切换 G1 后恢复</span>
              </template>
              <template v-else>
                <span class="pjvm-item-flag mono-text">{{ p.flag }}</span>{{ p.desc }}
              </template>
            </div>
          </div>
        </div>

        <!-- 生成结果：终端风代码卡 + 一键复制 -->
        <div class="pjvm-result">
          <div class="pjvm-result-head">
            <span class="pjvm-dots"><i></i><i></i><i></i></span>
            <span class="pjvm-result-file mono-text">JAVA_OPTS</span>
            <span class="pjvm-result-note mono-text">{{ jvmArgs.split(' ').filter(Boolean).length }} 项</span>
          </div>
          <div class="pjvm-result-box mono-text" title="双击也可复制" @dblclick="copyJvmArgs">{{ jvmArgs || '尚未勾选任何参数' }}</div>
          <div class="pjvm-result-ops">
            <span class="pjvm-result-hint">复制后粘贴到启动脚本 / JAVA_OPTS / 容器环境变量</span>
            <button class="pcd-btn" type="button" @click="resetJvmDefaults">↺ 恢复默认</button>
            <button class="pcd-btn" type="button" @click="copyJvmArgs">⧉ 复制完整参数</button>
            <button
              class="pcd-btn primary"
              type="button"
              title="写入业务 .env 的 JVM_PARAMS，应用服务下次 docker compose 编排生效"
              :disabled="jvmApplying"
              @click="applyJvmToServices"
            >
              {{ jvmApplying ? '写入中…' : '🚀 设置应用服务参数' }}
            </button>
          </div>
        </div>
      </div>
    </el-dialog>

    <!-- ===== 编辑项目信息弹窗：更新名称 / 别名 / 备注 ===== -->
    <el-dialog
      v-model="editVisible"
      width="560px"
      draggable
      append-to-body
      modal-class="pc-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">✏️</div>
            <div>
              <div class="pcd-title">编辑项目信息</div>
              <div class="pcd-subtitle">更新项目名称、别名与备注（绑定关系不受影响）</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="editVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div class="pc-wz-body" style="padding: 6px 4px 0">
          <div class="pc-wz-field">
            <div class="pc-wz-label">项目名称 <span class="pc-wz-req">*</span></div>
            <input
              v-model="edName"
              class="pc-wz-input mono-text"
              maxlength="64"
              spellcheck="false"
              :class="{ err: !!edNameError }"
            />
            <div v-if="edNameError" class="pc-wz-tip err">⚠ {{ edNameError }}</div>
            <div v-else class="pc-wz-tip">仅支持字母、数字与 . _ - ，不允许中文</div>
          </div>
          <div class="pc-wz-field">
            <div class="pc-wz-label">别名 <span class="pc-wz-req">*</span></div>
            <input v-model="edAlias" class="pc-wz-input" maxlength="32" />
          </div>
          <div class="pc-wz-field">
            <div class="pc-wz-label">备注</div>
            <textarea v-model="edRemark" class="pc-wz-input pc-wz-area" rows="2" maxlength="120"></textarea>
          </div>
        </div>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn ghost" type="button" @click="editVisible = false">取消</button>
          <button class="pcd-btn primary" type="button" :disabled="!editValid || savingEdit" @click="saveProjectEdit">
            {{ savingEdit ? '保存中…' : '💾 保存' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 服务配置弹窗：docker_variable.json 一级属性（服务名）分组条目，取值/修改读写业务 .env ===== -->
    <el-dialog
      v-model="svcCfgVisible"
      width="720px"
      draggable
      append-to-body
      modal-class="pc-dlg pev-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">⚙️</div>
            <div>
              <div class="pcd-title">服务配置 · {{ svcCfgServiceLabel }}</div>
              <div class="pcd-subtitle">
                docker_variable.json{{ svcCfgSection ? `「${svcCfgSection}」` : '' }} · {{ svcCfgSetCount }}/{{
                  svcCfgEditCount
                }} 项已配置 · 取值与修改读写业务 .env 文件
              </div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="svcCfgVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div v-if="svcCfgLoading" class="pev-state"><span class="pc-env-spin"></span>正在读取服务配置…</div>
        <div v-else-if="svcCfgError" class="pev-state error"><span class="pev-state-ico">⚠️</span>{{ svcCfgError }}</div>
        <div v-else-if="svcCfgEditCount === 0" class="pev-state">
          <span class="pev-state-ico">📭</span>该服务在 docker_variable.json 中未定义配置（一级 key 需为容器完整名称，如 maozi-cloud-admin-monomer）
        </div>
        <template v-else>
          <div v-for="(g, gi) in svcCfgGroups" :key="g.name || gi" class="pev-group">
            <div v-if="g.name" class="pev-group-name">
              <span class="pev-group-badge" :style="{ background: groupGrad(gi) }">{{ g.name.slice(0, 1) }}</span>
              <span class="pev-group-title">{{ g.name }}</span>
              <span class="pev-group-count mono-text">{{ g.items.length }} 项</span>
              <span class="pev-group-line"></span>
            </div>
            <div class="pev-group-body">
              <div
                v-for="it in g.items"
                :key="it.key"
                class="pev-item"
                :class="{
                  editing: svcCfgEditing === it.key,
                  ok: it.found && it.enabled,
                  missing: !it.found
                }"
              >
                <!-- 编辑态：整行展开成全宽大编辑区（复用环境设置的展开样式） -->
                <div v-if="svcCfgEditing === it.key" class="pev-edit">
                  <div class="pev-edit-head">
                    <span class="pev-dot"></span>
                    <span class="pev-name">{{ it.label }}</span>
                    <span v-if="isSecretEnv(it)" class="pev-secret" title="敏感变量，默认打码显示">🔒</span>
                    <span class="pev-key mono-text" :title="it.key">{{ it.key }}</span>
                  </div>
                  <el-input
                    v-if="isSecretEnv(it)"
                    v-model="svcCfgDraft"
                    size="default"
                    class="pev-input"
                    show-password
                    :placeholder="`输入 ${it.key} 的值`"
                    :disabled="svcCfgSaving"
                    @keyup.enter="saveSvcCfgEdit(it)"
                    @keyup.esc="svcCfgEditing = ''"
                  />
                  <el-input
                    v-else
                    v-model="svcCfgDraft"
                    type="textarea"
                    :autosize="{ minRows: 2, maxRows: 8 }"
                    class="pev-input-lg"
                    :placeholder="`输入 ${it.key} 的值（单行）`"
                    :disabled="svcCfgSaving"
                    @keydown.enter.exact.prevent="saveSvcCfgEdit(it)"
                    @keydown.esc="svcCfgEditing = ''"
                  />
                  <div class="pev-edit-ops">
                    <button class="pev-save" type="button" :disabled="svcCfgSaving" @click="saveSvcCfgEdit(it)">
                      <span v-if="svcCfgSaving" class="pc-env-act-spin"></span>
                      <template v-else>✓ 保存</template>
                    </button>
                    <button class="pev-cancel" type="button" :disabled="svcCfgSaving" @click="svcCfgEditing = ''">取消</button>
                    <span class="pev-edit-hint">Enter 保存 · Esc 取消 · 空值 = 未设置</span>
                  </div>
                </div>

                <template v-else>
                  <div class="pev-item-main">
                    <div class="pev-item-label">
                      <span class="pev-dot"></span>
                      <span class="pev-name">{{ it.label }}</span>
                      <span v-if="isSecretEnv(it)" class="pev-secret" title="敏感变量，默认打码显示">🔒</span>
                    </div>
                    <span class="pev-key mono-text" :title="it.key">{{ it.key }}</span>
                  </div>
                  <div class="pev-item-side">
                    <template v-if="it.found">
                      <span v-if="it.source" class="pev-src">{{ it.source }}</span>
                      <span
                        class="pev-value mono-text"
                        :title="isSecretEnv(it) && !svcCfgRevealed.has(it.key) ? '敏感值已打码' : it.value"
                        >{{ svcCfgDisplay(it) }}</span
                      >
                      <button
                        v-if="isSecretEnv(it)"
                        class="pev-ghost-btn"
                        type="button"
                        :title="svcCfgRevealed.has(it.key) ? '隐藏明文' : '显示明文'"
                        @click="toggleSvcCfgReveal(it.key)"
                      >
                        {{ svcCfgRevealed.has(it.key) ? '🙈' : '👁' }}
                      </button>
                      <button class="pev-ghost-btn" type="button" title="修改值" @click="startSvcCfgEdit(it)">✏️</button>
                    </template>
                    <template v-else>
                      <span class="pev-tag missing">未设置</span>
                      <button class="pev-set" type="button" @click="startSvcCfgEdit(it)">＋ 设置值</button>
                    </template>
                  </div>
                </template>
              </div>
            </div>
          </div>
        </template>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn plain" type="button" @click="loadServiceConfig">⟳ 刷新</button>
          <button class="pcd-btn primary" type="button" @click="svcCfgVisible = false">关闭</button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 服务日志查询弹窗：品牌化头部 + 等级着色控制台 + 快捷等级过滤 ===== -->
    <el-dialog
      v-model="logVisible"
      width="900px"
      draggable
      append-to-body
      modal-class="pc-dlg plg-dlg"
      :show-close="false"
      :close-on-click-modal="false"
      :before-close="onBeforeLogClose"
    >
      <template #header>
        <div class="pcd-header plg-header" :style="logHeaderStyle">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">{{ logHeaderIcon }}</div>
            <div>
              <div class="pcd-title">日志查询 · {{ svcName(logService) || '服务日志' }}</div>
              <div class="pcd-subtitle">docker compose logs · 等级着色 · 关键字过滤 · 实时跟踪</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="onCloseLog">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <!-- 控制条：数据源（服务/行数）| 过滤 | 操作，浅灰面板 + 白底控件 -->
        <div class="pc-log-toolbar">
          <div class="pc-log-src">
            <el-select v-model="logService" class="pc-log-svc" popper-class="plg-svc-popper" @change="onLogTargetChange">
              <template #prefix>
                <span class="plg-sel-dot" :style="{ background: svcVisual(logService).grad }"></span>
              </template>
              <el-option v-for="opt in logServiceOptions" :key="opt.name" :label="appSvcName(opt.base ?? opt.name)" :value="opt.name">
                <span class="plg-opt">
                  <i class="plg-opt-dot" :style="{ background: svcVisual(opt.name).grad }"></i>
                  <span class="mono-text">{{ appSvcName(opt.base ?? opt.name) }}</span>
                  <em v-if="logCtx === 'basics'" :class="{ run: isRunning(opt.name) }">{{ isRunning(opt.name) ? '运行' : '停止' }}</em>
                  <em v-else :class="{ run: isAppSvcRunning(logCtx.split(':')[0] as AppSvcVariant, opt.name) }">
                    {{ isAppSvcRunning(logCtx.split(':')[0] as AppSvcVariant, opt.name) ? '运行' : '停止' }}
                  </em>
                </span>
              </el-option>
            </el-select>
            <div class="pc-log-lines" title="拉取最近 N 行日志">
              <button
                v-for="n in [100, 500, 1000, 2000]"
                :key="n"
                class="pc-log-line-btn mono-text"
                :class="{ active: logTail === n }"
                type="button"
                @click="onTailPick(n)"
              >
                {{ n >= 1000 ? `${n / 1000}k` : n }}
              </button>
            </div>
          </div>
          <span class="pc-log-sep"></span>
          <el-input v-model="logFilter" class="pc-log-filter" clearable placeholder="关键字过滤，如 error / 异常 / ip">
            <template #prefix>
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="pc-log-filter-ico">
                <circle cx="11" cy="11" r="7" />
                <path d="m20 20-3.5-3.5" />
              </svg>
            </template>
          </el-input>
          <div class="pc-log-toolbar-ops">
            <button class="pc-log-tool follow" :class="{ on: logFollowSid }" type="button" @click="toggleLogFollow">
              {{ logFollowSid ? '⏹ 停止跟踪' : '▶ 实时跟踪' }}
            </button>
            <button class="pc-log-tool" type="button" :disabled="logLoading || !!logFollowSid" @click="fetchLogs">
              ⟳ 刷新
            </button>
            <button class="pc-log-tool" type="button" @click="copyLogs">⧉ 复制</button>
          </div>
        </div>

        <div class="pcd-log-box">
          <div class="pcd-log-head">
            <span class="pcd-log-dot" :class="{ running: !!logFollowSid }"></span>
            <span class="mono-text pc-log-cmd">{{ logCmdText }}</span>
            <span v-if="logFollowSid && !logFollowEnded" class="plg-live"><i></i>LIVE</span>
            <button v-if="logStackCount > 0" class="ptq-act ptq-toggle-all" type="button" @click="toggleLogAllBody">
              {{ logAllCollapsed ? '▸ 全部展开堆栈' : '▾ 全部收起堆栈' }}
            </button>
            <span class="pcd-log-status">{{ logViewStatusText }}</span>
          </div>

          <!-- 等级统计条：一键过滤对应等级 -->
          <div v-if="logLines.length" class="plg-levels">
            <button
              v-if="logLevelCounts.error"
              class="plg-chip err"
              :class="{ active: levelFilterActive('ERROR') }"
              type="button"
              @click="toggleLevelFilter('ERROR')"
            >
              ERROR · {{ logLevelCounts.error }}
            </button>
            <button
              v-if="logLevelCounts.warn"
              class="plg-chip warn"
              :class="{ active: levelFilterActive('WARN') }"
              type="button"
              @click="toggleLevelFilter('WARN')"
            >
              WARN · {{ logLevelCounts.warn }}
            </button>
            <button
              v-if="logLevelCounts.info"
              class="plg-chip info"
              :class="{ active: levelFilterActive('INFO') }"
              type="button"
              @click="toggleLevelFilter('INFO')"
            >
              INFO · {{ logLevelCounts.info }}
            </button>
            <button
              v-if="logLevelCounts.debug"
              class="plg-chip debug"
              :class="{ active: levelFilterActive('DEBUG') }"
              type="button"
              @click="toggleLevelFilter('DEBUG')"
            >
              DEBUG · {{ logLevelCounts.debug }}
            </button>
            <span class="plg-levels-hint">点击等级快捷过滤</span>
          </div>

          <div class="pcd-log pc-log-view" ref="logBoxEl">
            <div v-if="logError" class="plg-error">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z" />
                <line x1="12" y1="9" x2="12" y2="13" />
                <line x1="12" y1="17" x2="12.01" y2="17" />
              </svg>
              <span>{{ logError }}</span>
            </div>
            <template v-else>
              <!-- 每条日志：首行（等级着色）+ 可收起的异常堆栈 / 多行消息正文（默认收起） -->
              <template v-for="(m, i) in logEntryModels" :key="i">
                <div class="plg-row" :class="m.level ? `has-${m.level}` : ''">
                  <span class="plg-no">{{ i + 1 }}</span>
                  <span v-if="m.prefix" class="plg-prefix">{{ m.prefix }}</span>
                  <span class="plg-text" :class="m.level ? `lv-${m.level}` : ''">
                    <template v-for="(seg, si) in m.segments" :key="si">
                      <mark v-if="seg.hit" class="plg-hit">{{ seg.text }}</mark>
                      <template v-else>{{ seg.text }}</template>
                    </template>
                  </span>
                  <div v-if="m.body.length" class="ptq-acts">
                    <button
                      class="ptq-act"
                      :class="{ 'is-open': !m.collapsed }"
                      type="button"
                      :title="m.collapsed ? `展开异常堆栈（${m.body.length} 行）` : '收起异常堆栈'"
                      @click="toggleLogBody(i)"
                    >堆栈</button>
                  </div>
                </div>
                <div v-if="m.body.length && !m.collapsed" class="ptq-stack">
                  <div v-for="(l, li) in m.body" :key="li" class="ptq-l" :class="traceLineClass(l)">{{ l }}</div>
                </div>
              </template>
              <div v-if="logEntryModels.length === 0 && !logLoading" class="plg-empty">
                <svg v-if="logFilter.trim()" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" class="plg-empty-ico">
                  <circle cx="11" cy="11" r="7" />
                  <path d="m20 20-3.5-3.5" />
                  <path d="m8.5 8.5 5 5M13.5 8.5l-5 5" />
                </svg>
                <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" class="plg-empty-ico">
                  <polyline points="22 12 16 12 14 15 10 15 8 12 2 12" />
                  <path d="M5.45 5.11 2 12v6a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2v-6l-3.45-6.89A2 2 0 0 0 16.76 4H7.24a2 2 0 0 0-1.79 1.11z" />
                </svg>
                <span>{{ logFilter.trim() ? '没有匹配关键字的日志条目' : '暂无日志输出 · 服务启动后日志将在这里展示' }}</span>
              </div>
              <div v-if="logLoading" class="plg-empty">
                <span class="pc-env-spin"></span>
                <span>正在读取日志…</span>
              </div>
            </template>
          </div>
        </div>
      </div>

      <template #footer>
        <div class="pcd-footer plg-footer">
          <span class="plg-foot-hint">等级自动着色 · 条号为当前过滤结果序号 · 堆栈默认收起 · LIVE 跟踪自动滚动到底部</span>
          <button class="pcd-btn ghost" type="button" @click="onCloseLog">关闭</button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 远程服务器绑定弹窗：选密钥 → SSH 连接 → 浏览远程目录 → 绑定 ===== -->
    <el-dialog
      v-model="sshBindVisible"
      width="620px"
      draggable
      append-to-body
      modal-class="pc-dlg pssh-dlg"
      :show-close="false"
      :close-on-click-modal="false"
      @open="loadSshConfigs"
    >
      <template #header>
        <div class="pcd-header pssh-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">{{ sshBrowserMode === 'clone' ? '⬇️' : '🖥️' }}</div>
            <div>
              <div class="pcd-title">{{ sshBrowserMode === 'clone' ? '远程拉取代码' : '远程服务器绑定' }}</div>
              <div class="pcd-subtitle">
                {{
                  sshBrowserMode === 'clone'
                    ? '选择远程父目录与 Git 密钥 · SSH 在远程执行 git clone 后自动绑定'
                    : 'SSH 登录远程 Linux 服务器 · 浏览目录 · 读取 maozi-cloud-config.json 完成绑定'
                }}
              </div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="sshBindVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <!-- 密钥选择 + 连接 -->
        <div class="pssh-conn-row">
          <el-select v-model="sshConfigId" placeholder="选择 Linux 密钥" class="pssh-sel" @change="sshConnected = false">
            <el-option v-for="c in sshConfigs" :key="c.id" :label="`${c.name}（${c.address}）`" :value="c.id" />
          </el-select>
          <button class="pcd-btn primary" type="button" :disabled="!sshConfigId || sshTesting" @click="testSsh">
            <span v-if="sshTesting" class="pc-env-spin"></span>
            <template v-else>{{ sshConnected ? '已连接' : '连接' }}</template>
          </button>
        </div>
        <div v-if="sshConfigs.length === 0" class="pssh-hint warn">
          密钥管理中暂无 Linux 类型密钥，请先到「密钥管理」添加（类型选择 Linux 🐧）
        </div>

        <!-- 拉取模式：Git 密钥选择 -->
        <div v-if="sshBrowserMode === 'clone' && sshConnected" class="pssh-conn-row">
          <el-select v-model="cloneSecretId" placeholder="选择用于拉取代码的 Git 密钥" class="pssh-sel">
            <el-option v-for="s in secrets" :key="s.id" :label="s.name" :value="s.id" />
          </el-select>
        </div>
        <div v-if="sshBrowserMode === 'clone' && sshConnected && secrets.length === 0" class="pssh-hint warn">
          密钥管理中暂无 Git 类型密钥，请先到「密钥管理」添加（类型选择 Git）
        </div>

        <!-- 错误 -->
        <div v-if="sshError" class="plg-error">⚠️ {{ sshError }}</div>

        <!-- 目录浏览器 -->
        <template v-if="sshConnected">
          <div class="pssh-browser">
            <div class="pssh-path-bar">
              <button class="pssh-up" type="button" title="上一级" @click="browseSshDir(sshCwd.replace(/\/[^/]+$/, '') || '/')">↑</button>
              <span class="mono-text pssh-path">{{ sshCwd }}</span>
              <button class="pssh-mkdir" type="button" :disabled="sshLoadingDir" title="在当前目录下新建子目录" @click="createSshDir">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                  <path d="M22 19a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h5l2 3h9a2 2 0 0 1 2 2z" />
                  <line x1="12" y1="11" x2="12" y2="17" />
                  <line x1="9" y1="14" x2="15" y2="14" />
                </svg>
                创建目录
              </button>
            </div>
            <div class="pssh-list">
              <div v-if="sshLoadingDir" class="pssh-loading"><span class="pc-env-spin"></span>读取中…</div>
              <div
                v-for="d in sshDirs"
                :key="d"
                class="pssh-dir"
                @click="browseSshDir(sshCwd === '/' ? '/' + d : sshCwd + '/' + d)"
              >
                📁 <span class="mono-text">{{ d }}</span>
              </div>
              <div v-if="!sshLoadingDir && sshDirs.length === 0" class="pssh-empty">无子目录</div>
            </div>
          </div>
        </template>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <span v-if="sshConnected" class="pssh-foot-hint">
            {{ sshBrowserMode === 'clone' ? `拉取到：${sshCwd}/maozi-cloud` : `当前目录：${sshCwd}` }}
          </span>
          <button class="pcd-btn ghost" type="button" @click="sshBindVisible = false">取消</button>
          <button
            class="pcd-btn primary"
            type="button"
            :disabled="!sshConnected || sshLoadingDir || (sshBrowserMode === 'clone' && !cloneSecretId)"
            @click="confirmSshBind"
          >
            {{ sshBrowserMode === 'clone' ? '⬇ 拉取到此目录' : '绑定此目录' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 切换分支弹窗：本地 + 远程分支列表（当前分支置顶） ===== -->
    <el-dialog
      v-model="branchVisible"
      width="440px"
      draggable
      append-to-body
      modal-class="pc-dlg pbr-dlg"
      :show-close="false"
      :close-on-click-modal="false"
      @open="loadGitBranches"
    >
      <template #header>
        <div class="pcd-header pbr-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">🌿</div>
            <div>
              <div class="pcd-title">切换分支</div>
              <div class="pcd-subtitle">本地与远程分支 · 选定后确认切换</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="branchVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div v-if="branchError" class="plg-error">⚠️ {{ branchError }}</div>
        <div v-if="branchLoading" class="pbr-loading"><span class="pc-env-spin"></span>获取分支列表中…</div>
        <div v-else class="pbr-list">
          <div
            v-for="b in branchList"
            :key="b.name"
            class="pbr-item"
            :class="{ current: b.name === gitInfo.branch }"
            @click="onPickBranch(b.name)"
          >
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <line x1="6" y1="3" x2="6" y2="15" />
              <circle cx="18" cy="6" r="3" />
              <circle cx="6" cy="18" r="3" />
              <path d="M18 9a9 9 0 0 1-9 9" />
            </svg>
            <span class="mono-text">{{ b.name }}</span>
            <span class="pbr-tag" :class="b.local ? 'local' : 'remote'">{{ b.local ? '本地' : '远程' }}</span>
            <span v-if="b.name === gitInfo.branch" class="pbr-cur">当前</span>
            <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" class="pbr-arrow">
              <path d="m9 18 6-6-6-6" />
            </svg>
          </div>
          <div v-if="branchList.length === 0" class="pbr-empty">未获取到分支</div>
        </div>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn ghost" type="button" @click="branchVisible = false">取消</button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 确认切换分支弹窗：分支流转 + 执行流程 + 风险提示 ===== -->
    <el-dialog
      v-model="branchConfirmVisible"
      draggable
      append-to-body
      destroy-on-close
      modal-class="pc-dlg pbc-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header pbc-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <line x1="6" x2="6" y1="3" y2="15" />
                <circle cx="18" cy="6" r="3" />
                <circle cx="6" cy="18" r="3" />
                <path d="M18 9a9 9 0 0 1-9 9" />
              </svg>
            </div>
            <div>
              <div class="pcd-title">确认切换分支</div>
              <div class="pcd-subtitle">切换前自动 fetch 目标分支</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="branchConfirmVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body pbc-body">
        <!-- 分支流转：当前 → 目标 -->
        <div class="pbc-flow">
          <div class="pbc-chip from">
            <span class="pbc-tag">当前分支</span>
            <span class="pbc-name mono-text">{{ gitInfo.branch || '—' }}</span>
          </div>
          <svg class="pbc-arrow" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M5 12h14" />
            <path d="m13 6 6 6-6 6" />
          </svg>
          <div class="pbc-chip to">
            <span class="pbc-tag">目标分支</span>
            <span class="pbc-name mono-text">{{ branchConfirmTarget }}</span>
          </div>
        </div>

        <!-- 执行流程：本地分支直接切换，远程分支需先取回（检测代理 + 拉取） -->
        <div class="pbc-steps">
          <template v-if="branchConfirmLocal">
            <div class="pbc-step"><span class="pbc-dot">1</span>切换分支</div>
          </template>
          <template v-else>
            <div class="pbc-step"><span class="pbc-dot">1</span>检测代理</div>
            <span class="pbc-line"></span>
            <div class="pbc-step"><span class="pbc-dot">2</span>拉取分支</div>
            <span class="pbc-line"></span>
            <div class="pbc-step"><span class="pbc-dot">3</span>切换分支</div>
          </template>
        </div>

        <!-- 风险提示 -->
        <div class="pbc-note">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="m21.73 18-8-14a2 2 0 0 0-3.48 0l-8 14A2 2 0 0 0 4 20h16a2 2 0 0 0 1.73-2Z" />
            <path d="M12 9v4" />
            <path d="M12 17h.01" />
          </svg>
          <span>本地未提交的改动可能导致切换失败，已提交内容不受影响。</span>
        </div>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn ghost" type="button" @click="branchConfirmVisible = false">取消</button>
          <button class="pcd-btn primary" type="button" @click="confirmBranchSwitch">
            <svg class="pbc-confirm-ico" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
              <line x1="6" x2="6" y1="3" y2="15" />
              <circle cx="18" cy="6" r="3" />
              <circle cx="6" cy="18" r="3" />
              <path d="M18 9a9 9 0 0 1-9 9" />
            </svg>
            确认切换
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 分叉处理弹窗：本地与远程各有新提交，选择拉取策略（变基 / 合并 / 重置） ===== -->
    <el-dialog
      v-model="pullDivergeVisible"
      width="480px"
      draggable
      append-to-body
      modal-class="pc-dlg pvd-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header pvd-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">🔀</div>
            <div>
              <div class="pcd-title">分支已分叉</div>
              <div class="pcd-subtitle">本地与远程各有新提交 · 选择拉取策略</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="pullDivergeVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <!-- 分叉状态：本地独有 ↔ 远程新增 -->
        <div class="pvd-stat">
          <div class="pvd-side local">
            <span class="pvd-num">{{ gitRemoteAhead }}</span>
            <span class="pvd-label">本地独有提交</span>
          </div>
          <svg class="pvd-vs" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M8 3 4 7l4 4" />
            <path d="M4 7h16" />
            <path d="m16 21 4-4-4-4" />
            <path d="M20 17H4" />
          </svg>
          <div class="pvd-side remote">
            <span class="pvd-num">{{ gitRemoteBehind }}</span>
            <span class="pvd-label">远程新增提交</span>
          </div>
        </div>

        <!-- 策略选择 -->
        <div class="pvd-opts">
          <div class="pvd-opt" :class="{ active: pullDivergeMode === 'rebase' }" @click="pullDivergeMode = 'rebase'">
            <span class="pvd-radio"></span>
            <div class="pvd-opt-main">
              <div class="pvd-opt-title">变基拉取 <em>推荐</em></div>
              <div class="pvd-opt-desc">本地提交移到远程新提交之上，保持历史线性；遇冲突会自动中止，解决后可重试</div>
            </div>
          </div>
          <div class="pvd-opt" :class="{ active: pullDivergeMode === 'merge' }" @click="pullDivergeMode = 'merge'">
            <span class="pvd-radio"></span>
            <div class="pvd-opt-main">
              <div class="pvd-opt-title">合并拉取</div>
              <div class="pvd-opt-desc">生成一个合并提交，同时保留本地与远程双方的提交历史</div>
            </div>
          </div>
          <div class="pvd-opt danger" :class="{ active: pullDivergeMode === 'reset' }" @click="pullDivergeMode = 'reset'">
            <span class="pvd-radio"></span>
            <div class="pvd-opt-main">
              <div class="pvd-opt-title">重置本地 <em>危险</em></div>
              <div class="pvd-opt-desc">丢弃本地 {{ gitRemoteAhead }} 个提交与全部未提交改动，与远程完全一致（不可恢复）</div>
            </div>
          </div>
        </div>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn ghost" type="button" @click="pullDivergeVisible = false">取消</button>
          <button
            class="pcd-btn"
            :class="pullDivergeMode === 'reset' ? 'danger' : 'primary'"
            type="button"
            @click="confirmPullDiverge"
          >
            {{ pullDivergeMode === 'reset' ? '确认重置（不可恢复）' : '开始拉取' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 解绑项目确认弹窗 ===== -->
    <el-dialog
      v-model="unbindVisible"
      width="480px"
      draggable
      append-to-body
      modal-class="pc-dlg pub-dlg"
      :show-close="false"
      :close-on-click-modal="false"
    >
      <template #header>
        <div class="pcd-header pub-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M10 2v6l-7 8a2 2 0 0 0 1.7 3h14a2 2 0 0 0 1.7-3l-7-8V2" />
                <path d="M8.5 2h7" />
                <line x1="10" y1="14" x2="14" y2="14" />
              </svg>
            </div>
            <div>
              <div class="pcd-title">解绑项目</div>
              <div class="pcd-subtitle">清空当前项目的绑定关系（项目保留在列表中）</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="unbindVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <div class="pub-content">
          <div class="pub-icon">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
              <path d="M10 2v6l-7 8a2 2 0 0 0 1.7 3h14a2 2 0 0 0 1.7-3l-7-8V2" />
              <path d="M8.5 2h7" />
            </svg>
          </div>
          <div class="pub-text">
            <div class="pub-title">确定解绑 {{ binding?.name }} 吗？</div>
            <div class="pub-list">
              <div class="pub-item ok">✓ 本地代码目录不受影响</div>
              <div class="pub-item ok">✓ Docker 容器与数据卷保持原状</div>
              <div class="pub-item warn">⚠ 基础服务 / 应用服务面板将隐藏</div>
              <div class="pub-item warn">⚠ 执行日志会话与环境准备状态将清除</div>
            </div>
            <div class="pub-hint">解绑后项目保留在项目列表中，随时可重新绑定</div>
          </div>
        </div>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn ghost" type="button" @click="unbindVisible = false">取消</button>
          <button class="pcd-btn pub-confirm" type="button" @click="confirmUnbind">确定解绑</button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 全链路接口查询弹窗：输入链路 ID，跨服务检索日志 / 跳转 Grafana 链路 ===== -->
    <el-dialog
      v-model="traceVisible"
      width="960px"
      draggable
      append-to-body
      modal-class="pc-dlg ptq-dlg"
      :show-close="false"
      :close-on-click-modal="false"
      @closed="traceEntries = []; traceError = ''; traceSummary = ''; traceCollapsed = {}"
    >
      <template #header>
        <div class="pcd-header ptq-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <circle cx="11" cy="11" r="7" />
                <path d="m20 20-3.5-3.5" />
                <path d="M8.5 8.5l5 5M13.5 8.5l-5 5" />
              </svg>
            </div>
            <div>
              <div class="pcd-title">全链路接口查询</div>
              <div class="pcd-subtitle">输入链路 ID（trace ID），跨所有运行中的{{ APP_SVC_LABELS[appSvcTab] }}与 nginx 入口检索日志（含异常堆栈）</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="traceVisible = false">✕</button>
        </div>
      </template>

      <div class="pcd-body">
        <!-- 搜索栏 -->
        <div class="ptq-search-bar">
          <el-input
            v-model="traceId"
            placeholder="输入链路 ID，如 4bf92f3577b34da6a3ce929d0e0e4736"
            clearable
            class="ptq-input"
            @keyup.enter="runTraceQuery"
          />
          <button class="pcd-btn primary" type="button" :disabled="traceLoading" @click="runTraceQuery">
            <span v-if="traceLoading" class="pc-env-spin"></span>
            <template v-else>🔍 查询</template>
          </button>
          <!-- 链路查询：浏览器打开 Grafana Explore，按链路 ID 检索 Tempo 链路（域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana） -->
          <button
            class="pcd-btn ghost"
            type="button"
            :disabled="!traceId.trim()"
            title="浏览器打开 Grafana Explore，按链路 ID 检索 Tempo 链路（域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana）"
            @click="openTraceExplore"
          >
            🧭 链路查询
          </button>
        </div>

        <!-- 错误 -->
        <div v-if="traceError" class="plg-error">
          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z" />
            <line x1="12" y1="9" x2="12" y2="13" />
            <line x1="12" y1="17" x2="12.01" y2="17" />
          </svg>
          <span>{{ traceError }}</span>
        </div>

        <!-- 结果 -->
        <template v-else>
          <div v-if="traceSummary" class="ptq-summary">{{ traceSummary }}</div>
          <div v-if="traceModels.length" class="pcd-log-box">
            <div class="pcd-log-head">
              <span class="pcd-log-dot"></span>
              <span class="mono-text">全链路日志 · {{ traceId.trim() }}</span>
              <button v-if="traceBodyCount > 0" class="ptq-act ptq-toggle-all" type="button" @click="toggleTraceAll">
                {{ traceAllCollapsed ? '▸ 全部展开堆栈' : '▾ 全部收起堆栈' }}
              </button>
              <span class="pcd-log-status">按时间排序</span>
            </div>
            <div ref="traceLogBox" class="pcd-log ptq-lines">
              <!-- 每条命中日志：首行 + 其异常堆栈 / 多行消息（按日志文件原样） -->
              <div v-for="(m, i) in traceModels" :key="i" class="ptq-entry">
                <div class="plg-row ptq-head-row" :class="m.level ? `has-${m.level}` : ''">
                  <span class="plg-no">{{ i + 1 }}</span>
                  <span class="ptq-svc" :title="m.entry.service">{{ appSvcName(m.entry.service) }}</span>
                  <span class="plg-text" :class="m.level ? `lv-${m.level}` : ''">
                    <template v-for="(seg, si) in m.segments" :key="si">
                      <mark v-if="seg.hit" class="plg-hit">{{ seg.text }}</mark>
                      <template v-else>{{ seg.text }}</template>
                    </template>
                  </span>
                  <!-- 操作按钮纵排：复制在上，堆栈开关在复制按钮下面；两字等宽，尺寸与复制按钮一致，
                       行数与展开/收起状态放 title 提示，展开时按钮加 is-open 高亮指示 -->
                  <div class="ptq-acts">
                    <button class="ptq-act" type="button" title="复制这条日志（含异常堆栈）" @click="copyTraceEntry(m.entry)">复制</button>
                    <button
                      v-if="m.body.length"
                      class="ptq-act"
                      :class="{ 'is-open': !m.collapsed }"
                      type="button"
                      :title="m.collapsed ? `展开异常堆栈（${m.body.length} 行）` : '收起异常堆栈'"
                      @click="toggleTraceBody(i)"
                    >堆栈</button>
                  </div>
                </div>
                <div v-if="m.body.length && !m.collapsed" class="ptq-stack">
                  <div v-for="(l, li) in m.body" :key="li" class="ptq-l" :class="traceLineClass(l)">{{ l }}</div>
                </div>
              </div>
            </div>
          </div>
          <div v-if="!traceLoading && traceModels.length === 0 && traceSummary" class="plg-empty">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" class="plg-empty-ico">
              <circle cx="11" cy="11" r="7" />
              <path d="m20 20-3.5-3.5" />
              <path d="M8.5 8.5l5 5M13.5 8.5l-5 5" />
            </svg>
            <span>{{ traceSummary }}</span>
          </div>
        </template>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <span v-if="traceModels.length > 0" class="ptq-foot-info mono-text">共 {{ traceModels.length }} 条 · {{ traceLineCount }} 行 · 按时间排序</span>
          <button class="pcd-btn ghost" type="button" @click="traceVisible = false">关闭</button>
        </div>
      </template>
    </el-dialog>

    <!-- ===== 互斥切换确认弹窗：左（将被关闭）→ 右（即将启动）可视化 ===== -->
    <el-dialog
      v-model="mutexVisible"
      width="560px"
      draggable
      append-to-body
      modal-class="pc-dlg pmx-dlg"
      :show-close="false"
      :close-on-click-modal="false"
      :before-close="() => closeMutex(false)"
    >
      <template #header>
        <div class="pcd-header pmx-header">
          <div class="pcd-deco pcd-deco-1"></div>
          <div class="pcd-deco pcd-deco-2"></div>
          <div class="pcd-header-main">
            <div class="pcd-header-icon">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
                <path d="M10.3 3.9 1.8 18a2 2 0 0 0 1.7 3h17a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z" />
                <line x1="12" y1="9" x2="12" y2="13" />
                <line x1="12" y1="17" x2="12.01" y2="17" />
              </svg>
            </div>
            <div>
              <div class="pcd-title">互斥切换</div>
              <div class="pcd-subtitle">单体与微服务互斥运行 · 启动一侧需关闭另一侧</div>
            </div>
          </div>
          <button class="pcd-close" type="button" @click="closeMutex(false)">✕</button>
        </div>
      </template>

      <div v-if="mutexPayload" class="pcd-body">
        <div class="pmx-desc">{{ mutexPayload.desc }}</div>

        <div class="pmx-flow">
          <!-- 左：将被关闭 -->
          <div class="pmx-card stop">
            <div class="pmx-card-head">
              <span class="pmx-card-dot stop"><i></i></span>
              <span class="pmx-card-title">将被关闭</span>
              <span class="pmx-card-tag">{{ mutexPayload.stopLabel }} · {{ mutexPayload.stopList.length }} 个运行中</span>
            </div>
            <div class="pmx-list">
              <div v-for="n in mutexPayload.stopList" :key="n" class="pmx-item">
                <span class="pmx-item-dot"></span>
                <span class="mono-text">{{ appSvcName(n) }}</span>
              </div>
            </div>
          </div>

          <!-- 中：流向箭头 -->
          <div class="pmx-arrow">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round">
              <path d="M5 12h14" />
              <path d="m13 6 6 6-6 6" />
            </svg>
          </div>

          <!-- 右：即将启动 -->
          <div class="pmx-card start">
            <div class="pmx-card-head">
              <span class="pmx-card-dot start"><i></i></span>
              <span class="pmx-card-title">即将启动</span>
              <span class="pmx-card-tag">{{ mutexPayload.startSub }}</span>
            </div>
            <div class="pmx-start-name">
              <span class="pmx-item-dot run"></span>
              <span class="mono-text">{{ mutexPayload.startLabel }}</span>
            </div>
          </div>
        </div>

        <div class="pmx-hint">容器停止不会删除数据卷 · 重新启动后数据保留</div>
      </div>

      <template #footer>
        <div class="pcd-footer">
          <button class="pcd-btn ghost" type="button" @click="closeMutex(false)">取消</button>
          <button
            class="pcd-btn pmx-confirm"
            type="button"
            @click="closeMutex(true)"
          >
            关闭并启动（{{ mutexPayload?.stopList.length ?? 0 }} 个）
          </button>
        </div>
      </template>
    </el-dialog>

    <!-- 分段环跟随提示：悬浮段对应服务与占比（fixed 定位跟随鼠标，与占比卡同主题色） -->
    <div
      v-if="ringTipData"
      ref="ringTipEl"
      class="pc-ring-tip"
      :class="ringTipData.kind === 'mem' || ringTipData.kind === 'appMem' ? 'mem' : 'cpu'"
      :style="{ left: `${ringTipXY.x}px`, top: `${ringTipXY.y}px` }"
    >
      <span class="pc-ring-tip-head">
        <i :style="{ background: ringTipData.seg.color }"></i>
        <em>{{ ringTipData.seg.label }}</em>
        <b class="mono-text">占合计 {{ ringTipData.seg.pct.toFixed(1) }}%</b>
      </span>
      <span class="pc-ring-tip-sub">{{ ringTipData.seg.tip }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
// 项目控制台：项目管理/创建绑定向导 + 基础服务与应用服务（单体/微服务）的启停、日志、资源与配置管理
import { computed, nextTick, onActivated, onDeactivated, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { api, type AppServiceEntry, type ComposeServiceStats, type ConfigEntry, type EnvFile, type EnvSettingGroup, type EnvSettingItem, type EnvSettingSection, type ProjectBinding, type ProjectEntry, type TraceLogEntry } from '../api'

// KeepAlive include 按组件名缓存，显式声明避免依赖文件名推断
defineOptions({ name: 'ProjectConsole' })

/** 项目仓库主页（openRepo 打开） */
const REPO_PAGE = 'https://github.com/1095071913/maozi-cloud'

/** 当前激活项目的绑定信息（未绑定为 null） */
const binding = ref<ProjectBinding | null>(null)

/** ===== 视图状态机：projects 项目列表 / create 创建向导（填信息）/ bind 选择绑定方式 / console 控制台 ===== */
type ConsoleView = 'projects' | 'create' | 'bind' | 'console'
const view = ref<ConsoleView>('projects')
/** 首次 state() 读取完成前不渲染列表，避免已绑定项目闪一下空列表 */
const booted = ref(false)
/** 项目列表与当前激活项目 id */
const projectList = ref<ProjectEntry[]>([])
const activeProjectId = ref<string | null>(null)
/** 待绑定项目数（头部计数细分展示） */
const unboundCount = computed(() => projectList.value.filter((p) => !p.binding).length)
/** 向导第 2 步顶部横幅展示的项目（新建或从列表点开的待绑定项目） */
const wizardProject = ref<ProjectEntry | null>(null)

/** 刷新项目列表与激活项 */
async function reloadProjects(): Promise<void> {
  const r = await api.projects.projectsList()
  if (r.ok && r.data) {
    projectList.value = r.data.projects
    activeProjectId.value = r.data.activeId
  }
}

/** 点击项目卡片：已绑定进入控制台，待绑定直接进入向导第 2 步 */
async function openProject(p: ProjectEntry): Promise<void> {
  const r = await api.projects.projectActivate(p.id)
  if (!r.ok) {
    ElMessage.error(r.error ?? '进入项目失败')
    return
  }
  await loadState()
  if (binding.value) return
  wizardProject.value = p
  pendingCreate.value = false
  bindMode.value = ''
  sshConnected.value = false
  view.value = 'bind'
}

/** 创建向导（第 1 步）：名称不允许中文，仅字母数字与 . _ -；别名必填，备注可选 */
const wzName = ref('')
const wzAlias = ref('')
const wzRemark = ref('')
/** 项目名称校验规则（与主进程 store.ts 保持一致） */
const WZ_NAME_CJK = /[\u3400-\u4dbf\u4e00-\u9fff\uf900-\ufaff]/
const WZ_NAME_RE = /^[A-Za-z0-9][A-Za-z0-9._-]*$/

/** 名称即时校验提示（空串表示通过） */
const wzNameError = computed(() => {
  const n = wzName.value.trim()
  if (!n) return ''
  if (WZ_NAME_CJK.test(n)) return '项目名称不允许中文'
  if (!WZ_NAME_RE.test(n)) return '仅支持字母、数字与 . _ -'
  if (projectList.value.some((p) => p.name === n)) return `已存在同名项目：${n}`
  return ''
})

/** 第 1 步是否可进入下一步 */
const wizardValid = computed(
  () => Boolean(wzName.value.trim()) && !wzNameError.value && Boolean(wzAlias.value.trim())
)

function openCreateWizard(): void {
  view.value = 'create'
}

/** 第 1 步返回上一步：回到项目列表（已填内容保留，再次进入不丢失） */
function wizardBack(): void {
  view.value = 'projects'
}

/** 第 1 步下一步：仅暂存项目信息进入第 2 步——选定绑定方式并执行绑定时才真正创建项目（中途放弃不落库） */
function wizardNext(): void {
  if (!wizardValid.value) return
  pendingCreate.value = true
  wizardProject.value = null
  bindMode.value = ''
  sshConnected.value = false
  view.value = 'bind'
}

/** 向导第 2 步待创建标记：项目信息已填但未创建；从列表进入的既有待绑定项目不置位 */
const pendingCreate = ref(false)

/** 执行绑定动作前确保项目已存在：pendingCreate 时此刻创建（projectCreate 后端校验并激活，
 *  saveBinding 会把绑定写到激活项目上）；失败返回 false 中止绑定 */
async function ensureWizardProject(): Promise<boolean> {
  if (wizardProject.value || !pendingCreate.value) return true
  const r = await api.projects.projectCreate(wzName.value.trim(), wzAlias.value.trim(), wzRemark.value.trim())
  if (!r.ok || !r.data) {
    ElMessage.error(r.error ?? '创建项目失败')
    return false
  }
  wizardProject.value = r.data
  pendingCreate.value = false
  ElMessage.success(`项目已创建：${r.data.alias}`)
  // 清空草稿：下次创建项目从空白开始
  wzName.value = ''
  wzAlias.value = ''
  wzRemark.value = ''
  await reloadProjects()
  return true
}

/** 控制台返回项目列表：清空激活项（绑定保留在项目记录里，随时可再进入） */
async function backToProjects(): Promise<void> {
  const r = await api.projects.projectDeactivate()
  if (!r.ok) {
    ElMessage.error(r.error ?? '返回列表失败')
    return
  }
  binding.value = null
  view.value = 'projects'
  await reloadProjects()
}

/** ===== 编辑项目信息：卡片 ✎ 按钮打开，更新名称/别名/备注（重名校验排除自身） ===== */
const editVisible = ref(false)
const editingId = ref('')
const edName = ref('')
const edAlias = ref('')
const edRemark = ref('')
const savingEdit = ref(false)

/** 名称校验提示（重名校验排除自身） */
const edNameError = computed(() => {
  const n = edName.value.trim()
  if (!n) return ''
  if (WZ_NAME_CJK.test(n)) return '项目名称不允许中文'
  if (!WZ_NAME_RE.test(n)) return '仅支持字母、数字与 . _ -'
  if (projectList.value.some((p) => p.name === n && p.id !== editingId.value)) return `已存在同名项目：${n}`
  return ''
})

const editValid = computed(
  () => Boolean(edName.value.trim()) && !edNameError.value && Boolean(edAlias.value.trim())
)

/** 打开编辑弹窗并回填当前信息 */
function openProjectEdit(p: ProjectEntry): void {
  editingId.value = p.id
  edName.value = p.name
  edAlias.value = p.alias
  edRemark.value = p.remark
  editVisible.value = true
}

/** 保存项目信息并刷新列表 */
async function saveProjectEdit(): Promise<void> {
  if (!editValid.value || savingEdit.value) return
  savingEdit.value = true
  try {
    const r = await api.projects.projectUpdate(editingId.value, edName.value.trim(), edAlias.value.trim(), edRemark.value.trim())
    if (!r.ok) {
      ElMessage.error(r.error ?? '保存失败')
      return
    }
    ElMessage.success('项目信息已更新')
    editVisible.value = false
    await reloadProjects()
  } finally {
    savingEdit.value = false
  }
}

/** 删除项目：仅移除本应用中的记录与绑定信息，不动本地/远程文件 */
async function removeProjectEntry(p: ProjectEntry): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确定删除项目「${p.alias || p.name}」吗？仅移除本应用中的记录，不影响本地与远程文件。`,
      '删除项目',
      { type: 'warning', confirmButtonText: '删 除', cancelButtonText: '取 消' }
    )
  } catch {
    return
  }
  const r = await api.projects.projectRemove(p.id)
  if (!r.ok) {
    ElMessage.error(r.error ?? '删除失败')
    return
  }
  ElMessage.success('项目已删除')
  if (p.id === activeProjectId.value) binding.value = null
  await reloadProjects()
}

/** 项目卡片头像：取别名/名称首字母，配色按名称散列到 6 组渐变 */
function avatarText(p: ProjectEntry): string {
  return (p.alias || p.name).trim().slice(0, 1).toUpperCase() || '?'
}

/** 名称散列到 0-5 号渐变色组 */
function avatarHue(name: string): number {
  let h = 0
  for (const ch of name) h = (h * 31 + (ch.codePointAt(0) ?? 0)) % 997
  return h % 6
}

/** 读取当前绑定：已绑定则进入控制台并并行加载各面板数据 */
async function loadState(): Promise<void> {
  const r = await api.projects.state()
  if (r.ok) binding.value = r.data ?? null
  else ElMessage.error(r.error ?? '读取绑定状态失败')
  booted.value = true
  void reloadProjects()
  if (!binding.value) return
  // 绑定就绪即进入控制台（初始化 / 各种绑定成功路径 / 激活项目共用）
  view.value = 'console'
  // 各加载互不依赖：并行发起；资源统计（CPU/内存）带 preferCache —— 命中启动预取的快照则零等待渲染
  void loadComposeStats(true)
  void loadAppSvcStats(true)
  void loadGitInfo()
  await Promise.all([
    loadComposeServices(),
    loadDashboardServices(),
    loadHostsInitStatus(),
    loadNetworkStatus(),
    loadDbInitStatus(),
    loadInitImages(),
    loadUiState(),
    loadAppServices(),
    loadAppSvcStatuses()
  ])
}

function openRepo(): void {
  void api.util.openUrl(REPO_PAGE)
}

/** 时间戳格式化为 YYYY-MM-DD HH:mm */
function fmtTime(ts: number): string {
  const d = new Date(ts)
  const pad = (n: number): string => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`
}

async function copyPath(): Promise<void> {
  if (!binding.value) return
  await api.util.copy(binding.value.path)
  ElMessage.success('路径已复制到剪贴板')
}

/** 选择本地目录绑定：读 maozi-cloud-config.json */
async function onPickDir(): Promise<void> {
  const picked = await api.projects.pickDir()
  if (!picked.ok) {
    ElMessage.error(picked.error ?? '选择目录失败')
    return
  }
  if (!picked.data) return
  // 绑定动作执行时才创建项目（saveBinding 写到激活项目上，须先创建并激活）
  if (!(await ensureWizardProject())) return
  const r = await api.projects.bindDir(picked.data)
  if (!r.ok || !r.data) {
    ElMessage.error(r.error ?? '绑定失败')
    return
  }
  ElMessage.success(`绑定成功：${r.data.name}${r.data.version ? `（v${r.data.version}）` : ''}`)
  await loadState()
}

/** 拉取代码绑定 */
const cloneVisible = ref(false)
const secrets = ref<ConfigEntry[]>([])
const cloneSecretId = ref('')
const cloneDest = ref('')
const cloning = ref(false)

/** git 实时日志：line 追加、update 覆盖上一行(git 的 \r 进度) */
const cloneLogs = ref<string[]>([])
const logBox = ref<HTMLElement>()

const offCloneLog = api.projects.onCloneLog((p) => {
  if (p.kind === 'update' && cloneLogs.value.length > 0) {
    cloneLogs.value.splice(cloneLogs.value.length - 1, 1, p.text)
  } else if (p.kind === 'line') {
    cloneLogs.value.push(p.text)
  }
})

// 新日志到达后滚动到底部
watch(
  () => cloneLogs.value.length,
  async () => {
    await nextTick()
    logBox.value?.scrollTo({ top: 10_000_000 })
  }
)

onUnmounted(() => offCloneLog())

/** 本地绑定的 maozi-cloud-config.json 被外部编辑：主进程监听并推送最新 name/version，页面即时生效 */
const offBindingChanged = api.projects.onBindingChanged((b) => {
  binding.value = b
})

onUnmounted(() => offBindingChanged())

/** ===== 脚本日志：多会话并发模型（每个操作独立日志，弹窗内标签页切换） ===== */
const scriptVisible = ref(false)
const scriptLogBox = ref<HTMLElement>()

/** 会话对应的操作（用于「重新执行」与运行中会话匹配） */
type LastAction =
  | { type: 'script'; kind: 'all' | 'demand' | 'admin' | 'monomerServices' | 'monomerAdmin' }
  | { type: 'sshClone' }
  | { type: 'gitPull' }
  | { type: 'gitCheckout'; branch: string }
  | { type: 'compose'; service: string; action: 'start' | 'stop' | 'restart' | 'rebuild' }
  | { type: 'exporter'; service: string; action: 'start' | 'stop' }
  | { type: 'adminStop' }
  | { type: 'hostsInit' }
  | { type: 'networkCreate' }
  | { type: 'dbInit' }
  | { type: 'appSvc'; variant: 'monomer' | 'distributeds'; file: 'admin' | 'services' | 'nginx'; service: string; action: 'start' | 'stop' | 'restart' }
  | { type: 'appSvcAll'; variant: 'monomer' | 'distributeds'; action: 'start' | 'stop' | 'restart' }
  | { type: 'hotSwap'; variant: 'monomer' | 'distributeds' }
  | { type: 'checkCode' }
  | { type: 'regressionTest' }
  | { type: 'initImage'; image: string }
  | { type: 'agentUpdate' }
  | { type: 'dockerClear' }
  | { type: 'dockerRestart' }

/** 一条执行会话（对应一次操作的完整日志） */
interface LogSession {
  id: string
  action: LastAction
  /** 历史列表中的名称 */
  label: string
  icon: string
  /** 日志窗口标题 / 副标题 */
  title: string
  sub: string
  logs: string[]
  /**
   * 分段日志（「接口不停机更新」三段式输出）：主进程 __LOG_PHASE__ 标记驱动的可折叠分段，
   * 之后的普通日志行写入当前分段而非 logs；无分段时会话与旧版平铺行为完全一致
   */
  phases: LogPhase[]
  /** 首个分段标记到达时 logs 已有的行数：之前的行渲染在分段上方（准备日志），之后的行渲染在分段下方（收尾汇总） */
  phaseHeadLines?: number
  /** 结果：'' 未结束 / ok 成功 / fail 失败 */
  status: '' | 'ok' | 'fail'
  running: boolean
  startedAt: number
  endedAt?: number
}

/** 一个可折叠日志分段（启动备份服务 / 主操作 / 关闭备份服务） */
interface LogPhase {
  title: string
  logs: string[]
  collapsed: boolean
  /** 分段结果：'' 运行中或未上报 / ok 成功 / fail 失败 */
  status: '' | 'ok' | 'fail'
  /** 分段开始时间（标记到达时刻） */
  startedAt: number
  /** 分段结束时间：__LOG_PHASE_END__ 定格；未收到结束标记时由下一段开始 / 会话收尾兜底 */
  endedAt?: number
}

/** 毫秒 → 「X 秒 / X 分 Y 秒 / X 小时 Y 分 Z 秒」 */
function fmtDuration(ms: number): string {
  const sec = Math.max(0, Math.floor(ms / 1000))
  if (sec < 60) return `${sec} 秒`
  const min = Math.floor(sec / 60)
  if (min < 60) return `${min} 分 ${sec % 60} 秒`
  return `${Math.floor(min / 60)} 小时 ${min % 60} 分 ${sec % 60} 秒`
}

/** 会话收尾：记录结束时间并在日志末尾追加耗时行（所有执行入口统一走这里） */
function finishSession(s: LogSession, okFlag: boolean): void {
  s.running = false
  s.status = okFlag ? 'ok' : 'fail'
  s.endedAt = Date.now()
  // 当前分段未收到结束标记（如被中断）时以会话结束时刻定格其耗时
  const last = s.phases[s.phases.length - 1]
  if (last && last.endedAt === undefined) last.endedAt = s.endedAt
  s.logs.push(`── ${okFlag ? '✓ 执行成功' : '✗ 执行失败'} · 耗时 ${fmtDuration(s.endedAt - s.startedAt)} ──`)
}

/** 会话按项目隔离：projectId → 该项目自己的执行历史（切换项目互不可见，后台照常收日志） */
const sessionsByProject = reactive<Record<string, LogSession[]>>({})

/** 日志窗口当前查看的会话 id */
const activeSid = ref('')

/** 当前项目的会话桶（不存在时惰性创建，仅用于写操作）：新增/移除/清空都落在当前项目 */
function projectSessions(): LogSession[] {
  const key = activeProjectId.value ?? '_none'
  return (sessionsByProject[key] ??= [])
}

/** 无会话时共用的空数组（保持引用稳定） */
const EMPTY_SESSIONS: LogSession[] = []

/** 当前项目的会话（只读视图，写操作走 projectSessions） */
const sessions = computed<LogSession[]>(() => sessionsByProject[activeProjectId.value ?? '_none'] ?? EMPTY_SESSIONS)

const activeSession = computed(() => sessions.value.find((s) => s.id === activeSid.value) ?? null)

/** 全项目查找会话：其他项目后台运行的会话也要持续接收日志行与完成标记（只是不在当前视图展示） */
function findSession(sid?: string): LogSession | undefined {
  if (!sid) return undefined
  for (const arr of Object.values(sessionsByProject)) {
    const hit = arr.find((x) => x.id === sid)
    if (hit) return hit
  }
  return undefined
}

// 项目切换：聚焦新项目自己的首条记录并收起日志弹窗（弹窗内容切到新项目的历史）
watch(activeProjectId, () => {
  activeSid.value = projectSessions()[0]?.id ?? ''
  scriptVisible.value = false
})

/** 当前项目运行中的会话数 / 是否有失败会话 */
const runningSessionCount = computed(() => sessions.value.filter((s) => s.running).length)

const hasFailedSession = computed(() => sessions.value.some((s) => s.status === 'fail'))

/** 执行日志按钮状态：运行中 / 有失败 / 全部完成（互斥） */
const logBtnState = computed(() => {
  if (runningSessionCount.value > 0) return 'running'
  return hasFailedSession.value ? 'fail' : 'ok'
})

/** 执行日志按钮的图标与状态文案 */
const logBtnIcon = computed(() => {
  if (logBtnState.value === 'running') return '⏳'
  return logBtnState.value === 'fail' ? '⚠️' : '📄'
})

const logStatusText = computed(() => {
  if (runningSessionCount.value > 0) return `${runningSessionCount.value} 个任务运行中`
  return hasFailedSession.value ? '有任务失败' : '全部完成'
})

/** 会话耗时展示：运行中每秒刷新（nowTick 心跳），结束后用 endedAt 定格 */
const nowTick = ref(Date.now())
const tickTimer = setInterval(() => (nowTick.value = Date.now()), 1000)
onUnmounted(() => clearInterval(tickTimer))

const scriptElapsedText = computed(() => {
  const s = activeSession.value
  if (!s) return ''
  const end = s.running ? nowTick.value : (s.endedAt ?? s.startedAt)
  return fmtDuration(end - s.startedAt)
})

/** ===== 执行历史列表（左栏）：名字 / 状态 / 耗时 / 开始时间，点击行切换右侧日志详情 ===== */
/** 列表按开始时间倒序（最新在上） */
const sessionList = computed(() => [...sessions.value].reverse())

/** 会话耗时：运行中依赖 nowTick 心跳每秒刷新，结束后用 endedAt 定格 */
function sessionDuration(s: LogSession): string {
  const end = s.running ? nowTick.value : (s.endedAt ?? s.startedAt)
  return fmtDuration(end - s.startedAt)
}

/** 状态文案与样式类：运行中 / 成功 / 失败 / 待执行 */
function sessionStateText(s: LogSession): string {
  if (s.running) return '运行中'
  return s.status === 'ok' ? '成功' : s.status === 'fail' ? '失败' : '待执行'
}

function sessionState(s: LogSession): string {
  if (s.running) return 'running'
  return s.status === 'ok' ? 'ok' : s.status === 'fail' ? 'fail' : ''
}

/** 开始时间：同年 MM-dd HH:mm:ss，跨年补年份 */
function fmtSessionStart(ts: number): string {
  const d = new Date(ts)
  const p = (n: number): string => String(n).padStart(2, '0')
  const base = `${p(d.getMonth() + 1)}-${p(d.getDate())} ${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`
  return d.getFullYear() === new Date().getFullYear() ? base : `${d.getFullYear()}-${base}`
}

/** 是否存在已结束的记录（决定「清空」按钮显隐） */
const hasEndedSessions = computed(() => sessions.value.some((s) => !s.running))

/** 清空已结束的执行记录（保留运行中会话）；当前选中被清掉时回退到首条 */
function clearEndedSessions(): void {
  const arr = projectSessions()
  const keep = arr.filter((s) => s.running)
  arr.splice(0, arr.length, ...keep)
  if (!keep.some((s) => s.id === activeSid.value)) activeSid.value = keep[0]?.id ?? ''
}

/* 模板兼容视图（绑定到当前活动会话） */
const scriptRunning = computed(() => activeSession.value?.running ?? false)
const scriptStatus = computed(() => activeSession.value?.status ?? '')
const scriptLogs = computed(() => activeSession.value?.logs ?? [])
const scriptIcon = computed(() => activeSession.value?.icon ?? '🧱')
const scriptTitle = computed(() => activeSession.value?.title ?? '')
const scriptSub = computed(() => activeSession.value?.sub ?? '')

/** 无分段时共用的空分段数组（保持引用稳定，同 EMPTY_SESSIONS） */
const EMPTY_PHASES: LogPhase[] = []

/** 当前会话的日志分段（无分段为空数组 → 模板走平铺渲染） */
const scriptPhases = computed<LogPhase[]>(() => activeSession.value?.phases ?? EMPTY_PHASES)

/** 分段上方的普通行（首段开始前的准备日志：互斥关对侧 / 代理提示等） */
const scriptPhaseHeadLines = computed(() => {
  const s = activeSession.value
  return s && s.phases.length > 0 ? s.logs.slice(0, s.phaseHeadLines ?? 0) : []
})

/** 分段下方的普通行（首段开始后追加到会话层的收尾汇总：✓ 执行成功 · 耗时 等） */
const scriptPhaseTailLines = computed(() => {
  const s = activeSession.value
  return s && s.phases.length > 0 ? s.logs.slice(s.phaseHeadLines ?? 0) : []
})

/** 日志总行数（普通 + 各分段合计）：滚动跟随与空态判断依据 */
const scriptTotalLines = computed(
  () => scriptLogs.value.length + scriptPhases.value.reduce((n, ph) => n + ph.logs.length, 0)
)

/** 该分段是否为运行中的当前段（会话运行中且是最后一段） */
function isPhaseLive(i: number): boolean {
  const s = activeSession.value
  return !!s && s.running && i === s.phases.length - 1
}

/** 分段耗时：运行中依赖 nowTick 心跳每秒刷新，结束后用 endedAt 定格（同 sessionDuration） */
function phaseDuration(ph: LogPhase, live: boolean): string {
  const end = live ? nowTick.value : (ph.endedAt ?? ph.startedAt)
  return fmtDuration(Math.max(0, end - ph.startedAt))
}

/** 是否存在与谓词匹配且正在运行的会话（用于按钮「查看运行日志」态） */
function runningOf(match: (a: LastAction) => boolean): boolean {
  return sessions.value.some((s) => s.running && match(s.action))
}

type DeployKind = 'all' | 'demand' | 'admin' | 'monomerServices' | 'monomerAdmin'

/** 部署脚本元信息：日志窗口图标 / 标题 / 副标题、所属变体与完成提示 */
const DEPLOY_META: Record<DeployKind, { icon: string; title: string; sub: string; variant: AppSvcVariant; done: string }> = {
  demand: {
    icon: '⚡',
    title: '微服务按需编译启动',
    sub: 'maozi-cloud-deploy-services-distributed.sh · 实时输出',
    variant: 'distributeds',
    done: '微服务按需编译启动完成'
  },
  all: {
    icon: '🧱',
    title: '微服务全量编译启动',
    sub: 'maozi-cloud-deploy-services-distributed-force.sh · 实时输出',
    variant: 'distributeds',
    done: '微服务全量编译启动完成'
  },
  admin: {
    icon: '🖥️',
    title: '后台编译启动',
    sub: 'maozi-cloud-deploy-admin-distributed.sh · 实时输出',
    variant: 'distributeds',
    done: '后台编译启动完成'
  },
  monomerServices: {
    icon: '🧱',
    title: '单体服务编译启动',
    sub: 'maozi-cloud-deploy-services-monomer.sh · 实时输出',
    variant: 'monomer',
    done: '单体服务编译启动完成'
  },
  monomerAdmin: {
    icon: '🖥️',
    title: '后台编译启动',
    sub: 'maozi-cloud-deploy-admin-monomer.sh · 实时输出',
    variant: 'monomer',
    done: '后台编译启动完成'
  }
}

/** 会话 id 自增序号 */
let sidSeq = 0

/** 新建会话并打开日志弹窗（返回响应式代理，后续状态变更才能触发视图更新） */
function startSession(
  action: LastAction,
  meta: { label: string; icon: string; title: string; sub: string }
): LogSession {
  const id = `s${Date.now().toString(36)}_${++sidSeq}`
  const session: LogSession = { id, action, ...meta, logs: [], phases: [], status: '', running: true, startedAt: Date.now() }
  const arr = projectSessions()
  arr.push(session)
  activeSid.value = id
  scriptVisible.value = true
  // 必须取数组中的代理对象：直接返回 session 原始对象时，对其属性的写入不会触发响应式更新
  return arr[arr.length - 1]
}

/** 同一操作已在运行：聚焦既有会话（返回 true 表示已处理） */
function focusRunning(match: (a: LastAction) => boolean): boolean {
  const found = sessions.value.find((s) => s.running && match(s.action))
  if (!found) return false
  activeSid.value = found.id
  scriptVisible.value = true
  return true
}

/** 移除会话；移除的是当前查看项时回退到首条 */
function removeSession(id: string): void {
  const idx = sessions.value.findIndex((s) => s.id === id)
  if (idx >= 0) sessions.value.splice(idx, 1)
  if (activeSid.value === id) activeSid.value = sessions.value[0]?.id ?? ''
}

/** 切换查看的会话并滚动到日志底部 */
function focusSession(id: string): void {
  activeSid.value = id
  void nextTick(() => scriptLogBox.value?.scrollTo({ top: 10_000_000 }))
}

/** 重新执行当前活动会话的操作（先移除已结束的旧会话） */
function onRerunLast(): Promise<void> {
  const s = activeSession.value
  if (!s || s.running) return Promise.resolve()
  const a = s.action
  removeSession(s.id)
  if (a.type === 'script') return onRunScript(a.kind)
  if (a.type === 'compose') return onCompose(a.service, a.action, true)
  if (a.type === 'exporter') return onExporterToggle(a.service) // 开关重放=再切一次，回到目标状态
  if (a.type === 'adminStop') return onAdminStop(true)
  if (a.type === 'hostsInit') return onHostsInit()
  if (a.type === 'networkCreate') return onNetworkCreate(true)
  if (a.type === 'appSvc') return onAppService({ name: a.service, file: a.file }, a.action, true)
  if (a.type === 'appSvcAll') return onAppServiceAll(a.action, true)
  if (a.type === 'hotSwap') return toggleHotSwap(a.variant) // 开关重放=再切一次，回到目标状态
  if (a.type === 'checkCode') return toggleCheckCode()
  if (a.type === 'regressionTest') return toggleRegressionTest()
  if (a.type === 'initImage') return onInitImageBuild(a.image)
  if (a.type === 'agentUpdate') return onAgentUpdate()
  if (a.type === 'dockerClear') return onDockerClear(true)
  if (a.type === 'dockerRestart') return restartDocker(true)
  if (a.type === 'gitPull') return onGitPull()
  if (a.type === 'gitCheckout') return runGitCheckout(a.branch)
  if (a.type === 'sshClone') return Promise.resolve() // 克隆不可重放：目录已存在，按钮对此类会话隐藏
  return onDbInit(true)
}

/** ===== 日志窗口关闭语义：执行中点关闭=中断当前会话；后台运行=隐藏窗口，所有会话继续 ===== */
/** 已请求中断的会话（防止重复发送中断） */
const stopRequestedSids = new Set<string>()

/** 中断当前查看的运行中会话 */
async function interruptActive(): Promise<void> {
  const s = activeSession.value
  if (!s || !s.running || stopRequestedSids.has(s.id)) return
  stopRequestedSids.add(s.id)
  await api.projects.stopScript(s.id)
  ElMessage.info('已中断执行')
}

/** 关闭按钮：先中断当前会话再隐藏窗口 */
async function onCloseScript(): Promise<void> {
  await interruptActive()
  scriptVisible.value = false
}

/** 后台运行：仅隐藏窗口，会话继续执行 */
function onRunBackground(): void {
  scriptVisible.value = false
}

/** 弹窗 before-close（遮罩 / Esc 关闭）：与关闭按钮一致，先中断再关闭 */
function onBeforeScriptClose(done: () => void): void {
  void interruptActive().then(() => done())
}

/** 分段日志标记（与主进程 sendLogPhase / sendLogPhaseEnd 的哨兵行约定一致） */
const LOG_PHASE_MARK = '__LOG_PHASE__:'
const LOG_PHASE_END_MARK = '__LOG_PHASE_END__:'

/** 脚本日志推送：按 sid 路由到会话（line 追加，update 覆盖末行；有分段时写入当前分段） */
const offScriptLog = api.projects.onScriptLog((p) => {
  // 跨项目路由：后台运行的其他项目会话同样接收日志与完成标记（视图层只展示当前项目）
  const s = findSession(p.sid)
  if (!s) return

  // 后台任务完成标记：结束会话并刷新状态
  if (p.text === '__APP_SVC_DONE__' || p.text === '__APP_SVC_FAIL__') {
    finishSession(s, p.text === '__APP_SVC_DONE__')
    if (p.text === '__APP_SVC_DONE__') ElMessage.success('操作完成')
    void loadAppSvcStatuses()
    void loadAppSvcStats()
    return
  }
  // 分段开始：自动收起上一段（自动跟随运行段），并记录分段前已有的普通行数
  if (p.text.startsWith(LOG_PHASE_MARK)) {
    const last = s.phases[s.phases.length - 1]
    if (last) {
      last.collapsed = true
      // 上一段未收到结束标记（如被中断）：以本段开始时刻兜底定格其耗时
      if (last.endedAt === undefined) last.endedAt = Date.now()
    }
    if (s.phaseHeadLines === undefined) s.phaseHeadLines = s.logs.length
    s.phases.push({ title: p.text.slice(LOG_PHASE_MARK.length), logs: [], collapsed: false, status: '', startedAt: Date.now() })
    return
  }
  // 分段结束：记录当前段结果（ok / fail）并定格耗时
  if (p.text.startsWith(LOG_PHASE_END_MARK)) {
    const last = s.phases[s.phases.length - 1]
    if (last) {
      last.status = p.text.slice(LOG_PHASE_END_MARK.length) === 'ok' ? 'ok' : 'fail'
      if (last.endedAt === undefined) last.endedAt = Date.now()
    }
    return
  }
  // 普通行：有分段时落入当前分段（update 同样覆盖分段末行），否则落会话平铺日志
  const target = s.phases.length > 0 ? s.phases[s.phases.length - 1].logs : s.logs
  if (p.kind === 'update' && target.length > 0) {
    target.splice(target.length - 1, 1, p.text)
  } else if (p.kind === 'line') {
    target.push(p.text)
  }
})

// 日志增长或切换会话时滚动到底部（普通行 + 分段行合计，折叠状态不参与）
watch(scriptTotalLines, async () => {
  await nextTick()
  scriptLogBox.value?.scrollTo({ top: 10_000_000 })
})

watch(activeSid, () => {
  void nextTick(() => scriptLogBox.value?.scrollTo({ top: 10_000_000 }))
})

onUnmounted(() => offScriptLog())

/** ===== 服务日志查询：一次性拉取最近 N 行 + 可选实时跟踪（-f 流式，stopScript 中断） ===== */
const logVisible = ref(false)
/** 查看日志的服务名 */
const logService = ref('')
/** 日志上下文：'basics'（基础服务）或 '<monomer|distributeds>:<admin|services|nginx>'（应用服务 -f 文件） */
const logCtx = ref('basics')

/** 应用服务上下文对应的 compose 文件名 */
function appSvcYmlName(ctx: string): string {
  const [v, f] = ctx.split(':')
  return APP_SVC_FILE_NAMES[v as AppSvcVariant]?.[f as 'admin' | 'services' | 'nginx'] ?? ''
}

/** 日志窗口展示的等效命令行 */
const logCmdText = computed(() =>
  [
    'docker',
    'compose',
    ...(logCtx.value === 'basics' ? [] : ['-f', appSvcYmlName(logCtx.value)]),
    'logs',
    logFollowSid.value ? '-f' : `--tail ${logTail.value}`,
    logService.value
  ].join(' ')
)

/** 日志弹窗服务下拉选项：随上下文切换（基础服务 / 应用服务当前变体） */
const logServiceOptions = computed(() => {
  if (logCtx.value === 'basics') return composeServices.value.map((s) => ({ name: s, file: '' }))
  const [v] = logCtx.value.split(':')
  return appServices.value[v as AppSvcVariant].map((e) => ({ name: e.name, file: e.file, base: e.base }))
})
/** 一次性查询的行数 */
const logTail = ref(500)
const logLines = ref<string[]>([])
/** 关键字过滤 */
const logFilter = ref('')
const logLoading = ref(false)
const logError = ref('')
/** 跟踪会话：sid 非空表示跟踪中；logFollowEnded 区分「自然结束」与「跟踪中」 */
const logFollowSid = ref('')
const logFollowEnded = ref(false)
const logBoxEl = ref<HTMLElement>()
/** 缓冲上限：超出丢弃最旧行，避免长时间跟踪内存膨胀 */
const LOG_MAX_LINES = 5000

/** 日志首行特征：[ yyyy-MM-dd HH:mm:ss(:SSS) ]（与后端 TRACE_LOG_AWK / parseLogTs 同源，见 logback-spring.xml 的 LOG_PATTERN） */
const LOG_HEAD_RE = /^\[ \d{4}-\d{2}-\d{2} \d{2}:\d{2}:\d{2}/

/** 原始行分组出的日志条目：首行（带 [ 时间 ] [ Level ] …）+ 其异常堆栈 / 多行消息正文（行内保留 compose 容器前缀） */
interface RawLogEntry {
  lines: string[]
}

/** 行 → 条目分组：LOG_HEAD_RE 开头的行为首行，其后连续行归入该条正文；
 *  不带首行特征的散行（基础服务 nginx/redis 等非 maozi 日志格式）各自独立成条、不合并，保持逐行展示 */
const groupedLogEntries = computed<RawLogEntry[]>(() => {
  const entries: RawLogEntry[] = []
  let lastIsMaoziHead = false
  for (const l of logLines.value) {
    const { text } = parseLogLine(l)
    if (LOG_HEAD_RE.test(text)) {
      entries.push({ lines: [l] })
      lastIsMaoziHead = true
    } else if (lastIsMaoziHead) {
      entries[entries.length - 1].lines.push(l)
    } else {
      entries.push({ lines: [l] })
    }
  }
  return entries
})

/** 关键字（大小写不敏感）过滤后的日志条目：任一行命中即保留整条（含异常堆栈），避免堆栈与首行脱节 */
const filteredLogEntries = computed(() => {
  const kw = logFilter.value.trim().toLowerCase()
  if (!kw) return groupedLogEntries.value
  return groupedLogEntries.value.filter((e) => e.lines.some((l) => l.toLowerCase().includes(kw)))
})

/** 日志行解析：拆出容器前缀（隐藏项目前缀）与等级，用于行号 / 着色 / 等级统计 */
interface LogLineModel {
  prefix: string
  text: string
  level: '' | 'error' | 'warn' | 'info' | 'debug'
  segments: Array<{ text: string; hit: boolean }>
}

/** 按关键字（大小写不敏感）拆分文本为命中/未命中分段 */
function highlightSegments(text: string, kw: string): Array<{ text: string; hit: boolean }> {
  if (!kw) return [{ text, hit: false }]
  const lowerText = text.toLowerCase()
  const lowerKw = kw.toLowerCase()
  const segments: Array<{ text: string; hit: boolean }> = []
  let idx = 0
  while (idx <= text.length) {
    const found = lowerText.indexOf(lowerKw, idx)
    if (found === -1) {
      if (idx < text.length) segments.push({ text: text.slice(idx), hit: false })
      break
    }
    if (found > idx) segments.push({ text: text.slice(idx, found), hit: false })
    segments.push({ text: text.slice(found, found + kw.length), hit: true })
    idx = found + kw.length
  }
  return segments.length > 0 ? segments : [{ text, hit: false }]
}

/** 行内日志等级识别（WARNING 归 warn，TRACE 归 debug，FATAL 归 error） */
const LOG_LEVEL_RE = /\b(FATAL|ERROR|WARNING|WARN|INFO|DEBUG|TRACE)\b/
const LOG_LEVEL_MAP: Record<string, LogLineModel['level']> = {
  FATAL: 'error',
  ERROR: 'error',
  WARNING: 'warn',
  WARN: 'warn',
  INFO: 'info',
  DEBUG: 'debug',
  TRACE: 'debug'
}

/** 解析一行 compose 日志：拆出「容器名 |」前缀（去掉 maozi-cloud-basic- 项目前缀）并识别等级 */
function parseLogLine(l: string): LogLineModel {
  const pm = l.match(/^(\S+\s+\|\s?)(.*)$/)
  const prefix = pm ? pm[1].replace(/^maozi-cloud-basic-/, '') : ''
  const text = pm ? pm[2] : l
  const lm = text.toUpperCase().match(LOG_LEVEL_RE)
  return { prefix, text, level: lm ? (LOG_LEVEL_MAP[lm[1]] ?? '') : '' }
}

/** 带堆栈的日志条目展示模型：首行解析等级 + 关键字高亮；正文行（异常堆栈 / 多行消息）剥前缀后按行归类着色 */
interface LogEntryModel {
  prefix: string
  text: string
  level: LogLineModel['level']
  segments: Array<{ text: string; hit: boolean }>
  body: string[]
  collapsed: boolean
}

/** 各条是否收起正文（序号 → false=展开，未写入/true=收起，默认收起；跟踪追加的新条目同样默认收起） */
const logCollapsed = ref<Record<number, boolean>>({})

const logEntryModels = computed<LogEntryModel[]>(() => {
  const kw = logFilter.value.trim()
  return filteredLogEntries.value.map((e, i) => {
    const head = parseLogLine(e.lines[0])
    const body = e.lines.slice(1).map((l) => parseLogLine(l).text)
    return {
      prefix: head.prefix,
      text: head.text,
      level: head.level,
      segments: highlightSegments(head.text, kw),
      body,
      collapsed: logCollapsed.value[i] !== false
    }
  })
})

/** 带正文（异常堆栈 / 多行消息）的条目数（控制「全部展开/收起堆栈」按钮显隐） */
const logStackCount = computed(() => logEntryModels.value.filter((m) => m.body.length > 0).length)

/** 带正文的条目是否都已收起（无正文的不参与） */
const logAllCollapsed = computed(() => logEntryModels.value.every((m) => m.body.length === 0 || m.collapsed))

/** 展开 / 收起单条正文（未写入 = 默认收起：点击即展开） */
function toggleLogBody(i: number): void {
  logCollapsed.value[i] = logCollapsed.value[i] === false
}

/** 全部展开 / 全部收起正文 */
function toggleLogAllBody(): void {
  const collapse = !logAllCollapsed.value
  logEntryModels.value.forEach((m, i) => {
    if (m.body.length > 0) logCollapsed.value[i] = collapse
  })
}

/** 过滤后条目的总行数（跟踪新行到达 / 过滤变化时触发滚动） */
const filteredLogLineCount = computed(() =>
  filteredLogEntries.value.reduce((sum, e) => sum + e.lines.length, 0)
)

/** 各等级行数（统计全部行，不受过滤影响） */
const logLevelCounts = computed(() => {
  const c = { error: 0, warn: 0, info: 0, debug: 0 }
  for (const l of logLines.value) {
    const { level } = parseLogLine(l)
    if (level) c[level]++
  }
  return c
})

/** 等级快捷过滤：与关键字输入框同一数据源，再次点击取消 */
function levelFilterActive(level: string): boolean {
  return logFilter.value.trim().toUpperCase() === level
}

function toggleLevelFilter(level: string): void {
  logFilter.value = levelFilterActive(level) ? '' : level
}

/** 弹窗头部品牌化：使用服务卡片同款品牌渐变与图标 */
const logHeaderStyle = computed(() => ({ background: svcVisual(logService.value).grad }))

const logHeaderIcon = computed(() => {
  if (!logService.value) return '📄'
  return svcVisual(logService.value).icon || svcName(logService.value).charAt(0).toUpperCase()
})

/** 日志窗口状态文案（跟踪中 / 读取中 / 条数与匹配数） */
const logViewStatusText = computed(() => {
  if (logFollowSid.value) {
    if (logFollowEnded.value) return '跟踪已结束'
    const kw = logFilter.value.trim()
    return kw
      ? `匹配 ${filteredLogEntries.value.length} / ${groupedLogEntries.value.length} 条 · 跟踪中`
      : '实时跟踪中 · 自动滚动'
  }
  if (logLoading.value) return '读取中…'
  const total = groupedLogEntries.value.length
  if (!total) return '暂无日志'
  const shown = filteredLogEntries.value.length
  return logFilter.value.trim() ? `匹配 ${shown} / ${total} 条` : `共 ${total} 条`
})

function scrollLogBottom(): void {
  void nextTick(() => logBoxEl.value?.scrollTo({ top: 10_000_000 }))
}

// 可见行数变化后滚动到底部（跟踪时正文行追加到既有条目也会触发）
watch(
  () => filteredLogLineCount.value,
  () => scrollLogBottom()
)

/** 打开服务日志窗口并拉取最近日志 */
function openServiceLog(s: string, ctx = 'basics'): void {
  logService.value = s
  logCtx.value = ctx
  logFilter.value = ''
  logVisible.value = true
  void fetchLogs()
}

/** 切换服务 / 行数：先停跟踪再重新拉取 */
function onLogTargetChange(): void {
  if (logVisible.value) void fetchLogs()
}

/** 行数分段控件选档：切换后立即按新行数拉取 */
function onTailPick(n: number): void {
  if (logTail.value === n) return
  logTail.value = n
  if (logVisible.value) void fetchLogs()
}

/** 一次性拉取最近 logTail 行（先停止实时跟踪） */
async function fetchLogs(): Promise<void> {
  if (!logService.value) return
  stopLogFollow()
  logLoading.value = true
  logError.value = ''
  logLines.value = []
  logCollapsed.value = {}
  try {
    const r = await api.projects.composeLogs(logService.value, logTail.value, logCtx.value)
    if (r.ok) logLines.value = r.data ?? []
    else logError.value = r.error ?? '读取日志失败'
  } finally {
    logLoading.value = false
    scrollLogBottom()
  }
}

/** 开始 / 停止实时跟踪（每次跟踪使用新 sid） */
async function toggleLogFollow(): Promise<void> {
  if (logFollowSid.value) {
    stopLogFollow()
    return
  }
  if (!logService.value) return
  const sid = `log${Date.now().toString(36)}_${++sidSeq}`
  logFollowSid.value = sid
  logFollowEnded.value = false
  logError.value = ''
  logLines.value = []
  logCollapsed.value = {}
  try {
    // 正常返回 = 跟踪结束（服务停止或输出流关闭）；用户主动停止在 finally 按 sid 匹配收尾
    const r = await api.projects.composeLogsFollow(logService.value, logTail.value, sid, logCtx.value)
    if (!r.ok && logFollowSid.value === sid) logError.value = r.error ?? '日志跟踪失败'
  } finally {
    if (logFollowSid.value === sid) {
      logFollowEnded.value = true
      logFollowSid.value = ''
    }
  }
}

/** 停止跟踪：清空跟踪 sid 并请求主进程中断 */
function stopLogFollow(): void {
  const sid = logFollowSid.value
  logFollowSid.value = ''
  logFollowEnded.value = false
  if (sid) void api.projects.stopScript(sid)
}

async function copyLogs(): Promise<void> {
  const entries = filteredLogEntries.value
  if (entries.length === 0) return
  const lines = entries.flatMap((e) => e.lines)
  await api.util.copy(lines.join('\n'))
  ElMessage.success(`已复制 ${entries.length} 条日志（共 ${lines.length} 行）到剪贴板`)
}

/** 关闭日志窗口（同时停止跟踪）；before-close 同理 */
function onCloseLog(): void {
  stopLogFollow()
  logVisible.value = false
}

function onBeforeLogClose(done: () => void): void {
  stopLogFollow()
  done()
}

/** 跟踪输出：同 sid 才追加（update 覆盖上一行，处理 \r 进度） */
const offComposeLog = api.projects.onComposeLog((p) => {
  if (!p.sid || p.sid !== logFollowSid.value) return
  if (p.kind === 'update' && logLines.value.length > 0) {
    logLines.value.splice(logLines.value.length - 1, 1, p.text)
  } else if (p.kind === 'line') {
    logLines.value.push(p.text)
    if (logLines.value.length > LOG_MAX_LINES) {
      logLines.value.splice(0, logLines.value.length - LOG_MAX_LINES)
    }
  }
})

onUnmounted(() => offComposeLog())

/** ===== Maven 配置：mvn -v 定位安装目录，编辑 conf/settings.xml（本地/远程各自在对应机器执行） ===== */
const mavenVisible = ref(false)
const mavenData = ref<{ version: string; home: string; settingsFile: string; exists: boolean } | null>(null)
const mavenContent = ref('')
const mavenLoading = ref(false)
const mavenError = ref('')
const mavenSaving = ref(false)
const pmcGutter = ref<HTMLElement>()
const pmcArea = ref<HTMLTextAreaElement>()

/** 行号槽与编辑区滚动同步（行号 overflow:hidden，靠 scrollTop 对齐） */
function syncPmcGutter(): void {
  if (pmcGutter.value && pmcArea.value) pmcGutter.value.scrollTop = pmcArea.value.scrollTop
}

/** Tab 键插入两空格缩进（XML 编辑手感） */
function onPmcTab(e: KeyboardEvent): void {
  const ta = e.target as HTMLTextAreaElement
  const s = ta.selectionStart
  const ed = ta.selectionEnd
  mavenContent.value = ta.value.slice(0, s) + '  ' + ta.value.slice(ed)
  void nextTick(() => {
    ta.selectionStart = ta.selectionEnd = s + 2
  })
}

/** 编辑区行数 / 字节数 */
const mavenLineCount = computed(() => mavenContent.value.split('\n').length)
const mavenBytes = computed(() => new Blob([mavenContent.value]).size)

/** XML 良构校验（DOMParser）：空内容不校验 */
const xmlCheck = computed<{ cls: string; text: string } | null>(() => {
  const t = mavenContent.value.trim()
  if (!t) return null
  try {
    const doc = new DOMParser().parseFromString(t, 'application/xml')
    return doc.getElementsByTagName('parsererror').length
      ? { cls: 'bad', text: '⚠ XML 格式错误' }
      : { cls: 'ok', text: '✓ XML 格式正确' }
  } catch {
    return null
  }
})

/** 打开 Maven 配置弹窗 */
function openMavenConfig(): void {
  mavenVisible.value = true
  // 已探测过则直接展示缓存（含编辑内容），刷新按钮强制重读
  if (!mavenData.value) void loadMavenConfig()
}

/** 探测 Maven（mvn -v）并读取 settings.xml */
async function loadMavenConfig(): Promise<void> {
  mavenLoading.value = true
  mavenError.value = ''
  try {
    const r = await api.projects.mavenInfo()
    if (!r.ok || !r.data) {
      mavenData.value = null
      mavenError.value = r.error ?? 'mvn -v 执行失败'
      return
    }
    mavenData.value = r.data
    const c = await api.projects.mavenConfigRead()
    if (c.ok && c.data) {
      mavenContent.value = c.data.content
    } else if (r.data.exists) {
      mavenError.value = c.error ?? '读取 settings.xml 失败'
    } else {
      // 文件本就不存在：给空编辑区，保存时新建
      mavenContent.value = ''
    }
  } finally {
    mavenLoading.value = false
  }
}

/** 覆盖保存 settings.xml（文件不存在时新建） */
async function saveMavenConfig(): Promise<void> {
  if (!mavenData.value || mavenSaving.value) return
  mavenSaving.value = true
  try {
    const r = await api.projects.mavenConfigSave(mavenContent.value)
    if (!r.ok) {
      ElMessage.error(r.error ?? '保存失败')
      return
    }
    ElMessage.success('settings.xml 已保存')
    mavenData.value.exists = true
  } finally {
    mavenSaving.value = false
  }
}

/** ===== Git 配置：查看/修改绑定项目的 .git/config（本地/远程各自在对应机器读写，直接保存不备份） ===== */
const gitVisible = ref(false)
const gitFile = ref('')
const gitContent = ref('')
const gitLoading = ref(false)
const gitError = ref('')
const gitSaving = ref(false)
const gcxGutter = ref<HTMLElement>()
const gcxArea = ref<HTMLTextAreaElement>()

/** 行号槽与编辑区滚动同步 */
function syncGcxGutter(): void {
  if (gcxGutter.value && gcxArea.value) gcxGutter.value.scrollTop = gcxArea.value.scrollTop
}

/** Tab 键插入制表符（.git/config 惯用 tab 缩进） */
function onGcxTab(e: KeyboardEvent): void {
  const ta = e.target as HTMLTextAreaElement
  const s = ta.selectionStart
  const ed = ta.selectionEnd
  gitContent.value = ta.value.slice(0, s) + '\t' + ta.value.slice(ed)
  void nextTick(() => {
    ta.selectionStart = ta.selectionEnd = s + 1
  })
}

/** 编辑区行数 / 字节数 */
const gitLineCount = computed(() => gitContent.value.split('\n').length)
const gitBytes = computed(() => new Blob([gitContent.value]).size)

/** 打开 Git 配置弹窗 */
function openGitConfig(): void {
  gitVisible.value = true
  // 读到过内容则直接展示缓存（含未保存编辑），刷新按钮强制重读
  if (!gitFile.value) void loadGitConfig()
}

/** 读取项目 .git/config */
async function loadGitConfig(): Promise<void> {
  gitLoading.value = true
  gitError.value = ''
  try {
    const r = await api.projects.gitConfigRead()
    if (!r.ok || !r.data) {
      gitFile.value = ''
      gitError.value = r.error ?? '读取 .git/config 失败'
      return
    }
    gitFile.value = r.data.file
    gitContent.value = r.data.content
  } finally {
    gitLoading.value = false
  }
}

/** 覆盖保存 .git/config */
async function saveGitConfig(): Promise<void> {
  if (gitSaving.value) return
  gitSaving.value = true
  try {
    const r = await api.projects.gitConfigSave(gitContent.value)
    if (!r.ok) {
      ElMessage.error(r.error ?? '保存失败')
      return
    }
    ElMessage.success('.git/config 已保存')
  } finally {
    gitSaving.value = false
  }
}

/** ===== Docker 配置：daemon.json 按平台解析（mac/Windows=~/.docker，Linux=/etc/docker 优先，远程按 Linux 语义） ===== */
const dockerVisible = ref(false)
const dockerData = ref<{ version: string; platform: string; configFile: string; exists: boolean } | null>(null)
const dockerContent = ref('')
const dockerLoading = ref(false)
const dockerError = ref('')
const dockerSaving = ref(false)
const dockerRestarting = ref(false)
const dcxGutter = ref<HTMLElement>()
const dcxArea = ref<HTMLTextAreaElement>()

/** 行号槽与编辑区滚动同步 */
function syncDcxGutter(): void {
  if (dcxGutter.value && dcxArea.value) dcxGutter.value.scrollTop = dcxArea.value.scrollTop
}

/** Tab 键插入两空格缩进（JSON 编辑手感） */
function onDcxTab(e: KeyboardEvent): void {
  const ta = e.target as HTMLTextAreaElement
  const s = ta.selectionStart
  const ed = ta.selectionEnd
  dockerContent.value = ta.value.slice(0, s) + '  ' + ta.value.slice(ed)
  void nextTick(() => {
    ta.selectionStart = ta.selectionEnd = s + 2
  })
}

/** 编辑区行数 / 字节数 */
const dockerLineCount = computed(() => dockerContent.value.split('\n').length)
const dockerBytes = computed(() => new Blob([dockerContent.value]).size)

/** JSON 良构校验：空内容不校验 */
const jsonCheck = computed<{ cls: string; text: string } | null>(() => {
  const t = dockerContent.value.trim()
  if (!t) return null
  try {
    JSON.parse(t)
    return { cls: 'ok', text: '✓ JSON 格式正确' }
  } catch {
    return { cls: 'bad', text: '⚠ JSON 格式错误' }
  }
})

/** 打开 Docker 配置弹窗（已探测过则展示缓存） */
function openDockerConfig(): void {
  dockerVisible.value = true
  if (!dockerData.value) void loadDockerConfig()
}

/** 探测 Docker 版本与 daemon.json 路径并读取内容 */
async function loadDockerConfig(): Promise<void> {
  dockerLoading.value = true
  dockerError.value = ''
  try {
    const r = await api.projects.dockerInfo()
    if (!r.ok || !r.data) {
      dockerData.value = null
      dockerError.value = r.error ?? 'docker -v 执行失败'
      return
    }
    dockerData.value = r.data
    const c = await api.projects.dockerConfigRead()
    if (c.ok && c.data) {
      dockerContent.value = c.data.content
    } else if (r.data.exists) {
      dockerError.value = c.error ?? '读取 daemon.json 失败'
    } else {
      // 文件本就不存在：给空编辑区，保存时新建
      dockerContent.value = ''
    }
  } finally {
    dockerLoading.value = false
  }
}

/** 覆盖保存 daemon.json（需重启 Docker 生效） */
async function saveDockerConfig(): Promise<void> {
  if (!dockerData.value || dockerSaving.value) return
  dockerSaving.value = true
  try {
    const r = await api.projects.dockerConfigSave(dockerContent.value)
    if (!r.ok) {
      ElMessage.error(r.error ?? '保存失败')
      return
    }
    ElMessage.success('daemon.json 已保存，重启 Docker 后生效')
    dockerData.value.exists = true
  } finally {
    dockerSaving.value = false
  }
}

/** 重启 Docker（会停止当前所有运行中的容器）：确认后执行，执行过程实时输出到执行日志会话 */
async function restartDocker(skipConfirm = false): Promise<void> {
  if (dockerRestarting.value) return
  if (focusRunning((a) => a.type === 'dockerRestart')) return
  if (!skipConfirm) {
    try {
      await ElMessageBox.confirm(
        '重启 Docker 会停止当前所有运行中的容器（带 restart 策略的会自动恢复），Docker Desktop 启动可能需要几分钟。确定重启？',
        '重启 Docker',
        { confirmButtonText: '重启', cancelButtonText: '取消', type: 'warning' }
      )
    } catch {
      return
    }
  }
  const s = startSession(
    { type: 'dockerRestart' },
    {
      label: '重启 Docker',
      icon: '🔄',
      title: '重启 Docker',
      sub: 'Docker Desktop 安装 → docker desktop restart · 服务器直装 → systemctl · 实时输出'
    }
  )
  dockerRestarting.value = true
  try {
    const r = await api.projects.dockerRestart(s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? '重启 Docker 失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) ElMessage.success('Docker 已重启并恢复就绪')
  } catch (err) {
    finishSession(s, false)
    ElMessage.error(`重启发起失败：${(err as Error).message}`)
  } finally {
    dockerRestarting.value = false
    s.running = false
    stopRequestedSids.delete(s.id)
  }
}

/** ===== JVM 参数调优：小内存容器参数逐项设置，实时拼接完整启动参数，可一键复制或写入业务 .env ===== */
const jvmVisible = ref(false)

/** GC 选项：value 为 -XX: 后的写法（如 +UseG1GC 拼成 -XX:+UseG1GC） */
const JVM_GC_OPTIONS = [
  { value: '+UseSerialGC', label: 'Serial 串行（单线程·小内存）' },
  { value: '+UseParallelGC', label: 'Parallel 并行（吞吐优先）' },
  { value: '+UseConcMarkSweepGC', label: 'CMS 并发标记清除（低停顿·JDK8）' },
  { value: '+UseG1GC', label: 'G1（均衡·大堆）' },
  { value: '+UseZGC', label: 'ZGC（低延迟·JDK11+）' }
] as const

/** 各收集器是否支持停顿目标与并发收集（CMS/G1/ZGC 支持，Serial/Parallel 不支持）：停顿目标与并发显式 GC 参数的可用性共用此表 */
const JVM_GC_PAUSE_SUPPORT: Record<string, boolean> = {
  '+UseSerialGC': false,
  '+UseParallelGC': false,
  '+UseConcMarkSweepGC': true,
  '+UseG1GC': true,
  '+UseZGC': true
}

/** JVM 参数卡片定义 */
interface JvmParamDef {
  /** 状态键（jvmState.on / val / unit 的 key） */
  key: string
  /** 参数标志（数值型参数按它拼接） */
  flag: string
  /** 卡片标题 / 说明 */
  name: string
  desc: string
  /** mem = 数值 + 单位；gc = 收集器选项；pause = 毫秒数值（无单位后缀）；bool = 仅开关（勾选输出 arg） */
  kind: 'mem' | 'gc' | 'pause' | 'bool'
  /** bool 类型勾选时输出的完整参数 */
  arg?: string
  /** 仅并发收集器（G1/ZGC/CMS）下有效，Serial/Parallel 时自动移除 */
  needConcurrentGc?: boolean
  /** 仅 G1 下有效（字符串去重 / Region 大小），其他收集器时自动移除 */
  needG1?: boolean
  /** 可选单位 / 最小值（mem、pause 类型） */
  units?: string[]
  min?: number
  /** 卡片图标及其渐变底色 */
  icon: string
  grad: string
}

/** 参数定义顺序即生成顺序 */
const JVM_PARAM_DEFS: JvmParamDef[] = [
  { key: 'gc', flag: '-XX:±UseXXXGC', name: '垃圾收集器', desc: '小内存容器推荐 Serial（单线程、开销最小）；吞吐场景选 Parallel，大堆选 G1', kind: 'gc', icon: '♻️', grad: 'linear-gradient(135deg, #d1fae5, #a7f3d0)' },
  { key: 'gcPause', flag: '-XX:MaxGCPauseMillis', name: 'GC 停顿目标', desc: 'GC 单次停顿时间目标（毫秒），仅 G1/ZGC 等收集器生效；调小降低延迟但牺牲吞吐', kind: 'pause', min: 10, icon: '⏱️', grad: 'linear-gradient(135deg, #ccfbf1, #99f6e4)' },
  { key: 'preTouch', flag: '-XX:+AlwaysPreTouch', name: '内存预触', desc: 'JVM 启动时预触全部内存页，消除运行期缺页抖动、启动即占满配额；代价是启动变慢', kind: 'bool', arg: '-XX:+AlwaysPreTouch', icon: '🖐️', grad: 'linear-gradient(135deg, #e0f2fe, #e0ecfe)' },
  { key: 'explicitGc', flag: '-XX:+ExplicitGCInvokesConcurrent', name: '并发显式 GC', desc: '调用 System.gc() 时触发并发收集而非 Full GC，避免显式回收引发长时间停顿', kind: 'bool', arg: '-XX:+ExplicitGCInvokesConcurrent', needConcurrentGc: true, icon: '📞', grad: 'linear-gradient(135deg, #fefce8, #fef08a)' },
  { key: 'parallelRef', flag: '-XX:+ParallelRefProcEnabled', name: '并行引用处理', desc: 'GC 停顿阶段并行处理 Soft/Weak/Phantom 引用，引用密集的服务可明显缩短停顿', kind: 'bool', arg: '-XX:+ParallelRefProcEnabled', icon: '🔗', grad: 'linear-gradient(135deg, #f0fdfa, #ccfbf1)' },
  { key: 'stringDedup', flag: '-XX:+UseStringDeduplication', name: '字符串去重', desc: 'G1 特性：堆内重复字符串仅存一份，显著降低内存占用；大量重复文本的服务收益最大', kind: 'bool', arg: '-XX:+UseStringDeduplication', needG1: true, icon: '🔤', grad: 'linear-gradient(135deg, #fdf4ff, #fae8ff)' },
  { key: 'g1Region', flag: '-XX:G1HeapRegionSize', name: 'G1 Region 大小', desc: 'G1 分区粒度（1~32m 且为 2 的幂）：小堆选 1m 减少碎片，大堆选更大值降低记忆集开销', kind: 'mem', units: ['m'], min: 1, needG1: true, icon: '🧱', grad: 'linear-gradient(135deg, #f5f3ff, #ede9fe)' },
  { key: 'xms', flag: '-Xms', name: '初始堆内存', desc: 'JVM 启动时向操作系统申请的堆大小；与 Xmx 设成相同可避免运行期扩容抖动', kind: 'mem', units: ['m', 'g'], min: 16, icon: '🌱', grad: 'linear-gradient(135deg, #dcfce7, #bbf7d0)' },
  { key: 'xmx', flag: '-Xmx', name: '最大堆内存', desc: '堆可增长的上限，超过触发 OOM；容器部署建议不超过容器内存配额的一半', kind: 'mem', units: ['m', 'g'], min: 16, icon: '📦', grad: 'linear-gradient(135deg, #fef3c7, #fde68a)' },
  { key: 'xss', flag: '-Xss', name: '线程栈大小', desc: '每个线程私有的栈空间；调小可支撑更多线程，过深递归会 StackOverflow', kind: 'mem', units: ['k', 'm'], min: 128, icon: '🧵', grad: 'linear-gradient(135deg, #ede9fe, #ddd6fe)' },
  { key: 'metaspaceInit', flag: '-XX:MetaspaceSize', name: '初始元空间', desc: '类元数据首次触发 GC 的高水位线；与上限设成相同可避免运行期扩容抖动', kind: 'mem', units: ['m', 'g'], min: 32, icon: '📐', grad: 'linear-gradient(135deg, #eef2ff, #e0e7ff)' },
  { key: 'metaspace', flag: '-XX:MaxMetaspaceSize', name: '元空间上限', desc: '类元数据存放区（取代永久代）；限制上限防止动态加载类把内存吃穿', kind: 'mem', units: ['m', 'g'], min: 32, icon: '🏛️', grad: 'linear-gradient(135deg, #e0e7ff, #c7d2fe)' },
  { key: 'ccs', flag: '-XX:CompressedClassSpaceSize', name: '压缩类空间', desc: '元空间中存放压缩指针类结构的部分，计入元空间总量', kind: 'mem', units: ['m', 'g'], min: 16, icon: '📚', grad: 'linear-gradient(135deg, #ffe4e6, #fecdd3)' },
  { key: 'codeCache', flag: '-XX:ReservedCodeCacheSize', name: '代码缓存上限', desc: 'JIT 编译后的本地代码缓存；缓存写满后会退化为解释执行', kind: 'mem', units: ['m', 'g'], min: 16, icon: '⚡', grad: 'linear-gradient(135deg, #ffedd5, #fed7aa)' },
  { key: 'direct', flag: '-XX:MaxDirectMemorySize', name: '直接内存上限', desc: 'NIO DirectBuffer 使用的堆外内存；不设置时默认约等于 Xmx', kind: 'mem', units: ['m', 'g'], min: 16, icon: '🚀', grad: 'linear-gradient(135deg, #e0f2fe, #bae6fd)' },
  { key: 'perfDisable', flag: '-XX:+PerfDisableSharedMem', name: '禁用 Perf 共享内存', desc: '不写 hsperfdata 共享内存文件，避免 jstat 等工具轮询造成的 IO 开销与进程退出卡顿', kind: 'bool', arg: '-XX:+PerfDisableSharedMem', icon: '📊', grad: 'linear-gradient(135deg, #f8fafc, #eef2f7)' }
]

/** 推荐默认值（= 测试环境方案）：-Xms256m -Xmx256m -Xss256k -XX:MetaspaceSize=256m -XX:MaxMetaspaceSize=256m -XX:+UseSerialGC -XX:CompressedClassSpaceSize=32m -XX:ReservedCodeCacheSize=48m -XX:MaxDirectMemorySize=96m */
const JVM_DEFAULTS = { xms: { v: 256, u: 'm' }, xmx: { v: 256, u: 'm' }, xss: { v: 256, u: 'k' }, metaspace: { v: 256, u: 'm' }, metaspaceInit: { v: 256, u: 'm' }, gcPause: { v: 200, u: '' }, ccs: { v: 32, u: 'm' }, codeCache: { v: 48, u: 'm' }, direct: { v: 96, u: 'm' } } as const
/** 参数键 → 数值与单位 */
type JvmValues = Record<string, { v: number; u: string }>

/** 推荐方案：一键套用整组参数（含 GC 与 bool 开关，见 applyJvmPreset）；total 为方案说明性的固定内存合计（模板未引用），徽标实际用 jvmPresetTotalText 实时计算（含线程栈） */
const JVM_PRESETS: { key: string; icon: string; label: string; total: string; tip: string; gc: string; preTouch: boolean; explicitGc: boolean; parallelRef: boolean; stringDedup: boolean; g1Region: boolean; perfDisable: boolean; values: JvmValues }[] = [
  {
    key: 'test',
    icon: '🧪',
    label: '测试环境',
    total: '656m',
    gc: '+UseSerialGC',
    preTouch: false,
    explicitGc: false,
    parallelRef: false,
    stringDedup: false,
    g1Region: false,
    perfDisable: false,
    tip: '256m 堆 + 256m 元空间 + Serial GC，固定内存合计 656m，适配 768m 内存配额的测试容器',
    values: { ...JVM_DEFAULTS }
  },
  {
    key: 'prod',
    icon: '🏭',
    label: '生产环境',
    total: '3008m',
    gc: '+UseG1GC',
    preTouch: true,
    explicitGc: true,
    parallelRef: true,
    stringDedup: true,
    g1Region: true,
    perfDisable: true,
    tip: '2048m 堆 + 384m 元空间 + 512m 直接内存 + G1 + 内存预触，固定内存合计 3072m，适配 4g 及以上内存配额',
    values: { xms: { v: 2048, u: 'm' }, xmx: { v: 2048, u: 'm' }, xss: { v: 512, u: 'k' }, metaspace: { v: 384, u: 'm' }, metaspaceInit: { v: 256, u: 'm' }, gcPause: { v: 100, u: '' }, g1Region: { v: 1, u: 'm' }, ccs: { v: 128, u: 'm' }, codeCache: { v: 128, u: 'm' }, direct: { v: 512, u: 'm' } }
  }
]

/** 模板渲染用的参数定义（即 JVM_PARAM_DEFS） */
const jvmParams = JVM_PARAM_DEFS

/** 表单状态：on = 参数勾选，val/unit = 数值与单位，gc = 当前收集器 */
const jvmState = reactive({
  on: Object.fromEntries(JVM_PARAM_DEFS.map((p) => [p.key, true])) as Record<string, boolean>,
  val: Object.fromEntries(Object.entries(JVM_DEFAULTS).map(([k, d]) => [k, d.v])) as Record<string, number>,
  unit: Object.fromEntries(Object.entries(JVM_DEFAULTS).map(([k, d]) => [k, d.u])) as Record<string, string>,
  gc: '+UseSerialGC' as string
})

/** 当前 GC 是否可设置停顿目标 */
const jvmGcSupportsPause = computed(() => JVM_GC_PAUSE_SUPPORT[jvmState.gc] ?? true)

/** 当前 GC 是否为 G1（字符串去重 / Region 大小仅 G1 有效） */
const jvmGcIsG1 = computed(() => jvmState.gc === '+UseG1GC')

/** 仅 G1 参数在切走 G1 时的勾选备份：切回 G1 恢复用户/预设意图 */
const jvmG1OnlyBackup = ref<{ stringDedup: boolean; g1Region: boolean } | null>(null)

/** 切换 GC：停顿目标与并发显式 GC 勾选随支持性自动关/开；G1 专属参数切走时备份关闭，切回时恢复 */
watch(
  () => jvmState.gc,
  (g) => {
    const ok = JVM_GC_PAUSE_SUPPORT[g] ?? true
    jvmState.on.gcPause = ok
    jvmState.on.explicitGc = ok
    if (g === '+UseG1GC') {
      // 切回 G1：恢复备份的勾选意图（预设切换已显式设置，此处主要服务手动切回）
      if (jvmG1OnlyBackup.value) {
        jvmState.on.stringDedup = jvmG1OnlyBackup.value.stringDedup
        jvmState.on.g1Region = jvmG1OnlyBackup.value.g1Region
        jvmG1OnlyBackup.value = null
      }
    } else {
      if (!jvmG1OnlyBackup.value) {
        jvmG1OnlyBackup.value = { stringDedup: jvmState.on.stringDedup, g1Region: jvmState.on.g1Region }
      }
      jvmState.on.stringDedup = false
      jvmState.on.g1Region = false
    }
  }
)

function openJvmTuning(): void {
  jvmVisible.value = true
}

/** 套用推荐方案：覆盖内存数值与单位、GC 选择及全部 bool 开关；内存参数的勾选状态不动 */
function applyJvmPreset(ps: (typeof JVM_PRESETS)[number]): void {
  for (const [k, d] of Object.entries(ps.values)) {
    jvmState.val[k] = d.v
    jvmState.unit[k] = d.u
  }
  jvmState.gc = ps.gc
  jvmState.on.preTouch = ps.preTouch
  jvmState.on.gcPause = JVM_GC_PAUSE_SUPPORT[ps.gc] ?? true
  jvmState.on.explicitGc = ps.explicitGc && (JVM_GC_PAUSE_SUPPORT[ps.gc] ?? true)
  jvmState.on.parallelRef = ps.parallelRef
  jvmState.on.perfDisable = ps.perfDisable
  const isG1 = ps.gc === '+UseG1GC'
  jvmState.on.stringDedup = ps.stringDedup && isG1
  jvmState.on.g1Region = ps.g1Region && isG1
  jvmG1OnlyBackup.value = null
}

// 初始状态 = 测试环境方案（内存项保持勾选，bool 开关与停顿目标按方案及 GC 支持性关闭）
applyJvmPreset(JVM_PRESETS[0])

/** 当前取值命中的推荐方案（内存项、GC 与 bool 开关全部一致才算命中，无命中返回空串） */
const jvmActivePreset = computed(() => {
  const hit = JVM_PRESETS.find(
    (ps) =>
      jvmState.gc === ps.gc &&
      jvmState.on.preTouch === ps.preTouch &&
      jvmState.on.explicitGc === ps.explicitGc &&
      jvmState.on.parallelRef === ps.parallelRef &&
      jvmState.on.stringDedup === ps.stringDedup &&
      jvmState.on.g1Region === ps.g1Region &&
      jvmState.on.perfDisable === ps.perfDisable &&
      Object.entries(ps.values).every(([k, d]) => Number(jvmState.val[k]) === d.v && jvmState.unit[k] === d.u)
  )
  return hit?.key ?? ''
})

/** 恢复默认：全部参数重新勾选，再套用测试环境方案 */
function resetJvmDefaults(): void {
  for (const p of JVM_PARAM_DEFS) jvmState.on[p.key] = true
  applyJvmPreset(JVM_PRESETS[0])
}

/** 数值统一换算成 MB（单位丢失/非法输入按 0 处理，仅用于汇总展示） */
function jvmMb(key: string): number {
  const v = Number(jvmState.val[key]) || 0
  return jvmState.unit[key] === 'k' ? v / 1024 : jvmState.unit[key] === 'g' ? v * 1024 : v
}

/** 数值 + 单位文本（非法值显示 ?） */
function jvmUnitText(key: string): string {
  const v = jvmState.val[key]
  return `${Number.isFinite(v) && v > 0 ? v : '?'}${jvmState.unit[key] ?? ''}`
}

/** ===== 线程栈预估：填写线程数，按 线程数 × Xss 估算线程栈合计，并叠加进总预估 ===== */
const jvmThreads = ref<number | string>(400)

/** 线程数取值：非法/空/负数按 0（不参与预估） */
const jvmThreadsCount = computed(() => {
  const n = Number(jvmThreads.value)
  return Number.isFinite(n) && n > 0 ? Math.round(n) : 0
})

/** 线程栈合计（MB）= 线程数 × 每线程栈大小 */
const jvmThreadsTotalMb = computed(() => jvmThreadsCount.value * jvmMb('xss'))

/** 线程栈合计文案（未填线程数时提示另计） */
const jvmThreadsMbText = computed(() =>
  jvmThreadsTotalMb.value > 0 ? `≈ ${Math.round(jvmThreadsTotalMb.value)}m` : '/ 线程另计'
)

/** 内存构成环形图：图例 = 固定四段（堆/元空间/代码缓存/直接内存）；环形图另有线程数时的线程栈第五段，零值段剔除 */
const jvmSegs = computed(() => {
  const parts = [
    { key: 'xmx', label: '堆', color: '#f59e0b', mb: jvmMb('xmx') },
    { key: 'metaspace', label: '元空间', color: '#a78bfa', mb: jvmMb('metaspace') },
    { key: 'codeCache', label: '代码缓存', color: '#34d399', mb: jvmMb('codeCache') },
    { key: 'direct', label: '直接内存', color: '#38bdf8', mb: jvmMb('direct') }
  ].filter((s) => s.mb > 0)
  const ringParts =
    jvmThreadsTotalMb.value > 0
      ? [...parts, { key: 'xss', label: '线程栈', color: '#94a3b8', mb: jvmThreadsTotalMb.value }]
      : parts
  const total = ringParts.reduce((n, s) => n + s.mb, 0)
  let acc = 0
  const stops = total > 0
    ? ringParts.map((s) => {
        const from = (acc / total) * 100
        acc += s.mb
        return `${s.color} ${from.toFixed(2)}% ${((acc / total) * 100).toFixed(2)}%`
      })
    : []
  return {
    parts,
    total,
    gradient: stops.length ? `conic-gradient(from -90deg, ${stops.join(', ')})` : 'conic-gradient(from -90deg, #e8eef6 0% 100%)'
  }
})

/** 总预估（具体 m 数，随线程数联动）：固定占用（堆+元空间+代码缓存+直接内存，压缩类空间计入元空间）+ 线程栈合计 */
const jvmMemTotalText = computed(() => `${Math.round(jvmSegs.value.total)}m`)

/** 固定占用（不含线程栈）：用于中心环悬停明细 */
const jvmFixedTotalText = computed(
  () => `${Math.round(jvmSegs.value.total - jvmThreadsTotalMb.value)}m`
)

/** 推荐方案徽标（随线程数联动）：方案固定内存合计 + 按该方案 Xss 估算的线程栈（即"切到该方案后的总预估"） */
function jvmPresetTotalText(ps: (typeof JVM_PRESETS)[number]): string {
  const toMb = (d: { v: number; u: string }) => (d.u === 'k' ? d.v / 1024 : d.u === 'g' ? d.v * 1024 : d.v)
  const fixed =
    toMb(ps.values.xmx) + toMb(ps.values.metaspace) + toMb(ps.values.codeCache) + toMb(ps.values.direct)
  const threadsMb = jvmThreadsCount.value * toMb(ps.values.xss)
  return `${Math.round(fixed + threadsMb)}m`
}

/** Xms 应不大于 Xmx（允许不同单位书写） */
const jvmHeapWarn = computed(() => jvmMb('xms') > jvmMb('xmx'))

/** 完整参数拼接：按定义顺序，仅含已勾选项；数值非法或当前 GC 不适用（停顿目标 / G1 专属）的项跳过 */
const jvmArgs = computed(() => {
  const parts: string[] = []
  for (const p of JVM_PARAM_DEFS) {
    if (!jvmState.on[p.key]) continue
    if (p.kind === 'gc') {
      if (jvmState.gc) parts.push(`-XX:${jvmState.gc}`)
      continue
    }
    if (p.kind === 'bool') {
      if (p.arg && !(p.needConcurrentGc && !jvmGcSupportsPause.value) && !(p.needG1 && !jvmGcIsG1.value)) parts.push(p.arg)
      continue
    }
    const v = Number(jvmState.val[p.key])
    if (!Number.isFinite(v) || v <= 0) continue
    if (p.kind === 'pause' && !jvmGcSupportsPause.value) continue
    if (p.needG1 && !jvmGcIsG1.value) continue
    // -XX: 形式为 Key=value（-XX:MaxMetaspaceSize=256m）；-X 形式直接连写（-Xms256m）；毫秒参数无单位后缀（-XX:MaxGCPauseMillis=100）
    const eq = p.flag.startsWith('-XX:') ? '=' : ''
    const u = p.kind === 'pause' ? '' : jvmState.unit[p.key]
    parts.push(`${p.flag}${eq}${v}${u}`)
  }
  return parts.join(' ')
})

async function copyJvmArgs(): Promise<void> {
  if (!jvmArgs.value) {
    ElMessage.warning('尚未勾选任何参数')
    return
  }
  await api.util.copy(jvmArgs.value)
  ElMessage.success('完整 JVM 参数已复制到剪贴板')
}

/** 业务 .env 相对路径：应用服务（单体/微服务 compose）共用的 JVM_PARAMS 所在文件 */
const JVM_ENV_FILE = 'maozi-cloud-script/maozi-cloud-deploy/maozi-cloud-deploy-docker/maozi-cloud-business-docker/.env'

/** JVM 参数写入中 */
const jvmApplying = ref(false)

/** 把当前完整参数写入业务 .env 的 JVM_PARAMS=（复用环境设置的 envFileSave：本地直写 / 远程 SSH） */
async function applyJvmToServices(): Promise<void> {
  if (!jvmArgs.value) {
    ElMessage.warning('尚未勾选任何参数')
    return
  }
  if (jvmApplying.value) return
  try {
    await ElMessageBox.confirm(
      `将把以下参数写入业务 .env 的 JVM_PARAMS，应用服务下次 docker compose 编排即生效：\n\n${jvmArgs.value}`,
      '设置应用服务 JVM 参数',
      { confirmButtonText: '写入', cancelButtonText: '取消', type: 'info', customStyle: { whiteSpace: 'pre-wrap', maxWidth: '640px' } }
    )
  } catch {
    return
  }
  jvmApplying.value = true
  try {
    const r = await api.projects.envFileSave({ key: 'JVM_PARAMS', value: jvmArgs.value })
    if (!r.ok) {
      ElMessage.error(r.error ?? '写入失败')
      return
    }
    ElMessage.success(`JVM_PARAMS 已写入 ${JVM_ENV_FILE}，应用服务重新编排即生效`)
  } finally {
    jvmApplying.value = false
  }
}

/** ===== 环境设置：解析项目 environment_variable.json（一级属性 = 分节 Tab），打开时实时读取当前值 ===== */
const envVisible = ref(false)
const envLoading = ref(false)
const envSections = ref<EnvSettingSection[]>([])
/** 当前分节（Tab）名 */
const envTab = ref('')
/** 可写入的 shell 配置文件与默认文件 */
const envFiles = ref<EnvFile[]>([])
const envDefaultFileId = ref('')
const envError = ref('')
/** 已切换为明文显示的敏感变量 key */
const envRevealed = ref(new Set<string>())

/** 当前分节（Tab）：按名称命中，初始/异常时回退第一节 */
const activeEnvSection = computed<EnvSettingSection | null>(
  () => envSections.value.find((s) => s.name === envTab.value) ?? envSections.value[0] ?? null
)

/** 当前分节的分组：统计、搜索与渲染都只作用于当前 Tab */
const envGroups = computed<EnvSettingGroup[]>(() => activeEnvSection.value?.groups ?? [])

/** Tab 徽标计数 */
function envSectionCount(s: EnvSettingSection): number {
  return s.groups.reduce((n, g) => n + g.items.length, 0)
}

/** 分节来源提示只显示文件名（完整相对路径放 title 悬浮提示），避免挤变形 Tab 按钮 */
function envFileNameOf(s: EnvSettingSection): string {
  return s.file?.split('/').pop() ?? '.env'
}

/** 切换分节并退出编辑态 */
function switchEnvTab(name: string): void {
  if (activeEnvSection.value?.name === name) return
  envTab.value = name
  envEditing.value = ''
}

/** 编辑态：同一时间只编辑一条（按 key 标记） */
const envEditing = ref('')
const envDraft = ref('')
const envSaving = ref(false)

/** 是否远程绑定（envSettings 返回 remote） */
const envRemote = ref(false)
/** 汇总统计（汇总条展示）：总数 / 已设置且启用 / 未设置 / 已禁用 */
const envTotalCount = computed(() => envGroups.value.reduce((n, g) => n + g.items.length, 0))
const envSetCount = computed(() => envGroups.value.reduce((n, g) => n + g.items.filter((i) => i.found && i.enabled).length, 0))
const envMissingCount = computed(() => envTotalCount.value - envGroups.value.reduce((n, g) => n + g.items.filter((i) => i.found).length, 0))
const envDisabledCount = computed(() => envGroups.value.reduce((n, g) => n + g.items.filter((i) => i.found && !i.enabled).length, 0))

/** 就绪度：已设置（含禁用行以外的启用值）占总量百分比 */
const envProgressPct = computed(() =>
  envTotalCount.value > 0 ? Math.round((envSetCount.value / envTotalCount.value) * 100) : 0
)

/** 环形仪表配色：常规蓝，全部就绪切换绿 */
const envRingStyle = computed(() => ({
  '--p': String(envProgressPct.value),
  '--c1': envProgressPct.value === 100 ? '#34d399' : '#60a5fa',
  '--c2': envProgressPct.value === 100 ? '#059669' : '#2563eb'
}))

/** ===== 搜索 + 状态筛选（全部 / 未设置 / 已禁用） ===== */
const envSearch = ref('')
const envFilter = ref<'all' | 'missing' | 'off'>('all')

/** 按状态筛选与关键字（名称 / key / 值）过滤后的分组（空组剔除） */
const envViewGroups = computed(() => {
  const kw = envSearch.value.trim().toLowerCase()
  const match = (it: EnvSettingItem): boolean => {
    if (envFilter.value === 'missing' && it.found) return false
    if (envFilter.value === 'off' && !(it.found && !it.enabled)) return false
    if (kw && ![it.label, it.key, it.value].some((x) => x.toLowerCase().includes(kw))) return false
    return true
  }
  return envGroups.value
    .map((g) => ({ ...g, items: g.items.filter(match) }))
    .filter((g) => g.items.length > 0)
})

/** 过滤无结果时的提示文案 */
const envEmptyText = computed(() => {
  const kw = envSearch.value.trim()
  if (kw) return `没有匹配「${kw}」的环境变量`
  if (envFilter.value === 'missing') return '没有未设置的变量 · 全部已配置 ✅'
  return '没有已禁用的变量 ✅'
})

/** 分组徽章渐变：按组序号循环取色 */
const ENV_GROUP_GRADS = [
  'linear-gradient(135deg, #60a5fa, #2563eb)',
  'linear-gradient(135deg, #34d399, #059669)',
  'linear-gradient(135deg, #a78bfa, #7c3aed)',
  'linear-gradient(135deg, #fbbf24, #d97706)',
  'linear-gradient(135deg, #f472b6, #db2777)',
  'linear-gradient(135deg, #22d3ee, #0891b2)'
]

function groupGrad(gi: number): string {
  return ENV_GROUP_GRADS[gi % ENV_GROUP_GRADS.length]
}

/** 名称/变量名含密钥特征的默认打码显示 */
function isSecretEnv(it: EnvSettingItem): boolean {
  return /密|secret|token|key/i.test(it.label) || /(SECRET|TOKEN|KEY)/.test(it.key)
}

/** 展示值：敏感值未切明文时打码，空值显示 (空) */
function envDisplay(it: EnvSettingItem): string {
  if (isSecretEnv(it) && !envRevealed.value.has(it.key)) return '••••••••••'
  return it.value === '' ? '(空)' : it.value
}

/** 切换明文 / 打码显示 */
function toggleEnvReveal(key: string): void {
  const next = new Set(envRevealed.value)
  if (next.has(key)) next.delete(key)
  else next.add(key)
  envRevealed.value = next
}

async function copyEnvValue(it: EnvSettingItem): Promise<void> {
  if (!it.found) return
  await api.util.copy(it.value)
  ElMessage.success(`「${it.label}」的值已复制到剪贴板`)
}

/** 配置文件 id → 展示名 */
function envFileName(fileId?: string): string {
  return envFiles.value.find((f) => f.id === fileId)?.name ?? ''
}

/** 进入编辑态（草稿取当前值） */
function startEnvEdit(it: EnvSettingItem): void {
  envEditing.value = it.key
  envDraft.value = it.value
}

/**
 * 环境设置保存后的联动刷新：ENVIRONMENT / VERSION（及其系统级回退 APPLICATION_*）参与
 * 应用服务与容器的命名（如 maozi-cloud-admin-monomer-dev-main），改完即刷新列表
 * （服务名 + 环境/灰度徽标取值）与运行状态匹配，避免面板显示旧值
 */
async function refreshAppSvcNaming(key: string): Promise<void> {
  if (!/^(ENVIRONMENT|VERSION|APPLICATION_ENVIRONMENT|APPLICATION_VERSION)$/.test(key)) return
  await loadAppServices()
  void loadAppSvcStatuses()
  void loadAppSvcStats()
}

/**
 * 保存修改：.env 分节写入业务 .env 的 KEY= 行；系统环境分节本地统一写入默认配置文件
 * （其它文件中的同名行迁移清理，禁用行顺带启用），远程写回变量原所在文件。
 * buildChildEnv 每次执行脚本都重新读取配置文件，保存后部署脚本下次执行即生效
 */
async function saveEnvEdit(it: EnvSettingItem): Promise<void> {
  // 允许空值且空值 = 未设置：.env 分节写 KEY= 行、系统环境分节写 export KEY=''（清空取值、
  // 保留 key 定义，列表项回到「未设置」态）；如需彻底删除变量，系统环境分节仍到「环境变量」页操作
  const value = envDraft.value.trim()
  const isFile = activeEnvSection.value?.source === 'file'
  envSaving.value = true
  try {
    if (isFile) {
      const r = await api.projects.envFileSave({ key: it.key, value })
      if (!r.ok) {
        ElMessage.error(r.error ?? '保存失败')
        return
      }
      ElMessage.success('已写入 .env 文件，容器重新编排即生效')
      envEditing.value = ''
      // 原位更新该变量即可：整表刷新会闪 loading 且重置已显示的密钥；
      // 空值视为未设置（found=false，显示「未设置」标签）
      for (const g of envGroups.value) {
        const target = g.items.find((x) => x.key === it.key)
        if (target) {
          target.value = value
          target.found = value !== ''
          target.enabled = value !== ''
          target.source = value !== '' ? '.env' : ''
          break
        }
      }
      await refreshAppSvcNaming(it.key)
      return
    }
    // 本地保存目标统一用默认配置文件（~/.zshrc，macOS zsh 交互主配置）而非变量原所在文件：
    // 旧值可能在 .zshenv 等早期加载文件里，写回原文件会让新值再次被其它文件覆盖；
    // update 在目标文件无此行时自动按新增落盘（darwin 层），并迁移清理其它文件的同 key 行
    const fileId = envRemote.value ? (it.fileId ?? envDefaultFileId.value) : envDefaultFileId.value
    const r = envRemote.value
      ? await api.projects.sshEnvSave({ key: it.key, value, fileId })
      : await api.env.save({ mode: 'update', key: it.key, value, fileId })
    if (!r.ok) {
      ElMessage.error(r.error ?? '保存失败')
      return
    }
    if (it.found && !it.enabled) {
      const t = await api.env.save({ mode: 'toggle', key: it.key, value, fileId, enabled: true })
      if (!t.ok) ElMessage.warning(t.error ?? '已保存，但启用该行失败，请到「环境变量」页手动启用')
    }
    ElMessage.success(
        envRemote.value
          ? `已同步远程环境（已打开的终端即将自动生效），部署脚本下次执行即生效`
          : `已写入 ${envFileName(fileId) || '配置文件'}，部署脚本下次执行即生效`
      )
    envEditing.value = ''
    // 原位更新该变量即可：整表刷新会闪 loading 且重置已显示的密钥；需要重读时用「⟳ 刷新」；
    // 空值视为未设置（found=false，显示「未设置」标签）
    for (const g of envGroups.value) {
      const target = g.items.find((x) => x.key === it.key)
      if (target) {
        target.value = value
        target.found = value !== ''
        target.enabled = value !== ''
        target.source = value !== '' ? target.source : ''
        target.fileId = fileId
        break
      }
    }
    await refreshAppSvcNaming(it.key)
  } finally {
    envSaving.value = false
  }
}

/** 拉取环境设置（分节、可写配置文件、默认文件），并重置明文显示 */
async function loadEnvSettings(): Promise<void> {
  envLoading.value = true
  envError.value = ''
  try {
    const r = await api.projects.envSettings()
    if (r.ok && r.data) {
      envSections.value = r.data.sections
      envTab.value = r.data.sections[0]?.name ?? ''
      envFiles.value = r.data.files
      envDefaultFileId.value = r.data.defaultFileId
      envRemote.value = !!(r.data as { remote?: boolean }).remote
      envRevealed.value = new Set()
    } else {
      envSections.value = []
      envError.value = r.error ?? '读取 environment_variable.json 失败'
    }
  } finally {
    envLoading.value = false
  }
}

/** 打开环境设置弹窗（每次打开都实时读取） */
function openEnvSettings(): void {
  envVisible.value = true
  envEditing.value = ''
  void loadEnvSettings()
}

/** ===== 服务配置：docker_variable.json 一级属性（key = 服务名）→ 配置描述 → 变量 key，值读写业务 .env ===== */
const svcCfgVisible = ref(false)
const svcCfgLoading = ref(false)
const svcCfgError = ref('')
/** 命中的 docker_variable.json 一级属性名 */
const svcCfgSection = ref('')
/** 当前查看的服务（真实名 + 静态前缀，供后端匹配一级属性） */
const svcCfgTarget = ref<{ name: string; base?: string } | null>(null)
/** 弹窗标题中的服务展示名 */
const svcCfgServiceLabel = ref('')
const svcCfgGroups = ref<EnvSettingGroup[]>([])
/** 编辑中的变量 key 与草稿值 */
const svcCfgEditing = ref('')
const svcCfgDraft = ref('')
const svcCfgSaving = ref(false)
/** 已切换为明文显示的敏感变量 key */
const svcCfgRevealed = ref(new Set<string>())

/** 条目总数 / 已设置且启用的条目数（头部统计） */
const svcCfgEditCount = computed(() => svcCfgGroups.value.reduce((n, g) => n + g.items.length, 0))
const svcCfgSetCount = computed(() => svcCfgGroups.value.reduce((n, g) => n + g.items.filter((i) => i.found && i.enabled).length, 0))

/** 展示值（规则同 envDisplay，明文状态独立维护） */
function svcCfgDisplay(it: EnvSettingItem): string {
  if (isSecretEnv(it) && !svcCfgRevealed.value.has(it.key)) return '••••••••••'
  return it.value === '' ? '(空)' : it.value
}

/** 切换明文 / 打码显示 */
function toggleSvcCfgReveal(key: string): void {
  const next = new Set(svcCfgRevealed.value)
  if (next.has(key)) next.delete(key)
  else next.add(key)
  svcCfgRevealed.value = next
}

/** 打开服务配置弹窗并加载 */
function openServiceConfig(s: AppServiceEntry): void {
  svcCfgTarget.value = { name: s.name, base: s.base }
  svcCfgServiceLabel.value = appSvcName(s.base ?? s.name)
  svcCfgVisible.value = true
  svcCfgEditing.value = ''
  void loadServiceConfig()
}

/** 监控查看仅面向微服务的 nginx 入口与后端服务（Grafana 按服务名预置面板；admin 前端与单体暂无） */
function hasAppSvcMonitor(s: AppServiceEntry): boolean {
  return appSvcTab.value === 'distributeds' && (s.file === 'nginx' || s.file === 'services')
}

/** 监控按钮悬浮提示：按面板类型给出完整跳转地址样式（域名/环境由主进程点击时解析） */
function appSvcMonitorTip(s: AppServiceEntry): string {
  const name = s.base ?? s.name
  return s.file === 'nginx'
    ? `浏览器打开 Grafana 面板：域名/d/${name}/${name}?orgId=1&refresh=5s（域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana）`
    : `浏览器打开 Grafana 面板：域名/d/maozi-cloud-business-service/maozi-cloud-business-service?orgId=1&refresh=auto&var-application=${name}&var-environment=环境&var-instances=容器IP（域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana；环境与编排取值一致，实例取当前容器 IP）`
}

/** 监控查看：取服务的 Grafana 面板地址（域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana）并交系统浏览器打开；
 *  nginx 入口用独立面板，后端服务用 maozi-cloud-business-service 面板按 application + 环境 + 容器实例过滤 */
async function openServiceMonitor(s: AppServiceEntry): Promise<void> {
  // 容器 IP 取资源统计（多网络逗号分隔取首个；未运行 / 尚未采集到时无 IP，面板省略实例过滤）
  const ip = appStat(appSvcTab.value, s.name)?.ip?.split(',')[0]?.trim() ?? ''
  const r = await api.projects.appServiceMonitorUrl(s.base ?? s.name, s.file === 'nginx' ? 'nginx' : 'service', ip)
  if (r.ok && r.data) {
    await api.util.openUrl(r.data)
    return
  }
  ElMessage.error(r.error ?? '获取监控面板地址失败')
}

/** 读取服务配置（未匹配到一级属性时为空列表） */
async function loadServiceConfig(): Promise<void> {
  const t = svcCfgTarget.value
  if (!t) return
  svcCfgLoading.value = true
  svcCfgError.value = ''
  try {
    const r = await api.projects.serviceConfig(t.name, t.base)
    if (r.ok && r.data) {
      svcCfgSection.value = r.data.section
      svcCfgGroups.value = r.data.groups
    } else if (r.ok) {
      svcCfgGroups.value = []
      svcCfgSection.value = ''
    } else {
      svcCfgGroups.value = []
      svcCfgError.value = r.error ?? '读取服务配置失败'
    }
    svcCfgRevealed.value = new Set()
    svcCfgEditing.value = ''
  } finally {
    svcCfgLoading.value = false
  }
}

/** 进入编辑态（草稿取当前值） */
function startSvcCfgEdit(it: EnvSettingItem): void {
  svcCfgEditing.value = it.key
  svcCfgDraft.value = it.value
}

/** 保存写业务 .env（空值 = 未设置）；ENVIRONMENT/VERSION 等参与命名时联动刷新应用服务 */
async function saveSvcCfgEdit(it: EnvSettingItem): Promise<void> {
  const value = svcCfgDraft.value.trim()
  svcCfgSaving.value = true
  try {
    const r = await api.projects.envFileSave({ key: it.key, value })
    if (!r.ok) {
      ElMessage.error(r.error ?? '保存失败')
      return
    }
    ElMessage.success('已写入 .env 文件，容器重新编排即生效')
    svcCfgEditing.value = ''
    for (const g of svcCfgGroups.value) {
      const target = g.items.find((x) => x.key === it.key)
      if (target) {
        target.value = value
        target.found = value !== ''
        target.enabled = value !== ''
        target.source = value !== '' ? '.env' : ''
        break
      }
    }
    await refreshAppSvcNaming(it.key)
  } finally {
    svcCfgSaving.value = false
  }
}

/** ===== 基础服务（docker compose） ===== */
/** 展示名去掉项目前缀；docker 命令仍使用原始服务名 */
function svcName(s: string): string {
  return s.replace(/^maozi-cloud-basic-/, '')
}

/** 服务卡片视觉：按关键字匹配图标 + 品牌渐变 + 同色光晕（白底下低透明度；icon 为空串时回退显示名称首字母） */
const SVC_VISUALS: Array<{ match: RegExp; icon: string; grad: string; glow: string }> = [
  { match: /mysql/, icon: '🐬', grad: 'linear-gradient(135deg, #4ab3ff, #0b5cad)', glow: 'rgba(11, 92, 173, 0.32)' },
  { match: /redis/, icon: '', grad: 'linear-gradient(135deg, #fb7185, #be123c)', glow: 'rgba(190, 18, 60, 0.3)' },
  { match: /nacos/, icon: '🧭', grad: 'linear-gradient(135deg, #2dd4bf, #0f766e)', glow: 'rgba(15, 118, 110, 0.3)' },
  { match: /seata/, icon: '🔗', grad: 'linear-gradient(135deg, #38bdf8, #1d4ed8)', glow: 'rgba(29, 78, 216, 0.3)' },
  { match: /xxljob/, icon: '⏰', grad: 'linear-gradient(135deg, #fbbf24, #b45309)', glow: 'rgba(180, 83, 9, 0.3)' },
  { match: /snailjob/, icon: '🐌', grad: 'linear-gradient(135deg, #a3e635, #4d7c0f)', glow: 'rgba(77, 124, 15, 0.3)' },
  { match: /grafana/, icon: '📊', grad: 'linear-gradient(135deg, #fb923c, #c2410c)', glow: 'rgba(194, 65, 12, 0.3)' },
  { match: /prometheus/, icon: '🔥', grad: 'linear-gradient(135deg, #f97316, #b91c1c)', glow: 'rgba(185, 28, 28, 0.3)' },
  { match: /tempo/, icon: '⏱', grad: 'linear-gradient(135deg, #818cf8, #4338ca)', glow: 'rgba(67, 56, 202, 0.3)' },
  { match: /loki/, icon: '🗃', grad: 'linear-gradient(135deg, #facc15, #a16207)', glow: 'rgba(161, 98, 7, 0.3)' },
  { match: /promtail/, icon: '📨', grad: 'linear-gradient(135deg, #2dd4bf, #155e75)', glow: 'rgba(21, 94, 117, 0.3)' },
  { match: /rocketmq/, icon: '🚀', grad: 'linear-gradient(135deg, #f472b6, #be185d)', glow: 'rgba(190, 24, 93, 0.3)' },
  { match: /rabbitmq/, icon: '🐰', grad: 'linear-gradient(135deg, #fda4af, #e11d48)', glow: 'rgba(225, 29, 72, 0.3)' },
  { match: /gateway/, icon: '🛡', grad: 'linear-gradient(135deg, #38bdf8, #0369a1)', glow: 'rgba(3, 105, 161, 0.3)' },
  { match: /monitor/, icon: '📈', grad: 'linear-gradient(135deg, #2dd4bf, #0f766e)', glow: 'rgba(15, 118, 110, 0.3)' },
  { match: /oauth/, icon: '🔐', grad: 'linear-gradient(135deg, #a78bfa, #6d28d9)', glow: 'rgba(109, 40, 217, 0.3)' },
  { match: /system/, icon: '⚙', grad: 'linear-gradient(135deg, #94a3b8, #334155)', glow: 'rgba(51, 65, 85, 0.3)' },
  { match: /-ai-/, icon: '🤖', grad: 'linear-gradient(135deg, #f472b6, #be185d)', glow: 'rgba(190, 24, 93, 0.3)' },
  { match: /admin/, icon: '🖥', grad: 'linear-gradient(135deg, #818cf8, #4338ca)', glow: 'rgba(67, 56, 202, 0.3)' },
  { match: /monomer/, icon: '🧩', grad: 'linear-gradient(135deg, #fb923c, #c2410c)', glow: 'rgba(194, 65, 12, 0.3)' },
  { match: /elasticsearch|es/, icon: '🔍', grad: 'linear-gradient(135deg, #fcd34d, #d97706)', glow: 'rgba(217, 119, 6, 0.3)' }
]

/** 按名称匹配服务视觉，未命中时用默认灰色 */
function svcVisual(s: string): { icon: string; grad: string; glow: string } {
  return (
    SVC_VISUALS.find((v) => v.match.test(s)) ?? {
      icon: '📦',
      grad: 'linear-gradient(135deg, #94a3b8, #475569)',
      glow: 'rgba(71, 85, 105, 0.6)'
    }
  )
}

/** 头像样式：品牌渐变；运行中附加同色光晕，停止时保留浅色内高光 */
function svcAvaStyle(s: string): Record<string, string> {
  const v = svcVisual(s)
  const inset = 'inset 0 1px 0 rgba(255, 255, 255, 0.3)'
  return {
    background: v.grad,
    boxShadow: isRunning(s) ? `0 6px 16px ${v.glow}, ${inset}` : inset
  }
}

/** 基础服务名列表与读取错误 */
const composeServices = ref<string[]>([])
const composeError = ref('')
/** 服务名 → 运行状态（State）与状态查询错误 */
const composeStatuses = ref<Record<string, string>>({})
const composeStatusError = ref('')

function isRunning(s: string): boolean {
  return (composeStatuses.value[s] ?? '') === 'running'
}

/** 状态文案（状态查询失败时显示未知） */
function stateText(s: string): string {
  if (isRunning(s)) return '运行中'
  return composeStatusError.value ? '未知' : '已停止'
}

function stateClass(s: string): string {
  return isRunning(s) ? 'on' : 'off'
}

/** ===== 监控采集 exporter（独立 compose，服务名 = 基础服务名 + '-exporter'） ===== */
/** 基础服务名 → exporter 容器 State（running / exited / none），仅有对应 exporter 的服务有键 */
const exporterStatuses = ref<Record<string, string>>({})

/** 该服务是否正在采集（exporter 容器 running） */
function exporterRunning(s: string): boolean {
  return (exporterStatuses.value[s] ?? '') === 'running'
}

/** 查询监控采集 exporter 状态（无 exporter 编排时返回空，卡片不显示开关；失败静默清空） */
async function loadExporterStatuses(): Promise<void> {
  if (!binding.value) {
    exporterStatuses.value = {}
    return
  }
  const r = await api.projects.exporterStatus()
  exporterStatuses.value = r.ok && r.data ? r.data : {}
}

/** ===== 监控面板显隐（Grafana 预置面板目录 maozi-cloud-grafana-dashboards-utils） ===== */
/** 已有预置面板的服务名集合（目录下存在服务同名 JSON，文件名 = 面板 uid = compose 服务名） */
const dashboardServices = ref<Set<string>>(new Set())

/** 该服务是否有 Grafana 预置面板（目录下存在服务同名 JSON）：监控按钮按此显隐 */
function hasBasicsMonitor(s: string): boolean {
  return dashboardServices.value.has(s)
}

/** 读取 Grafana 预置面板清单（目录缺失或读取失败视为无面板，监控按钮全部隐藏；失败静默不打扰） */
async function loadDashboardServices(): Promise<void> {
  if (!binding.value) {
    dashboardServices.value = new Set()
    return
  }
  const r = await api.projects.dashboardServices()
  dashboardServices.value = new Set(r.ok && r.data ? r.data : [])
}

/** 监控查看（基础服务）：取该服务的 Grafana 面板地址（域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana）并交系统浏览器打开 */
async function openBasicsMonitor(s: string): Promise<void> {
  const r = await api.projects.appServiceMonitorUrl(s, 'basic')
  if (r.ok && r.data) {
    await api.util.openUrl(r.data)
    return
  }
  ElMessage.error(r.error ?? '获取监控面板地址失败')
}

/** 读取基础服务列表，随后刷新运行状态 */
async function loadComposeServices(): Promise<void> {
  if (!binding.value) {
    composeServices.value = []
    return
  }
  const r = await api.projects.composeServices()
  if (r.ok && r.data) {
    composeServices.value = r.data
    composeError.value = ''
  } else {
    composeServices.value = []
    composeError.value = r.error ?? '读取 docker-compose.yml 失败'
  }
  await loadComposeStatuses()
}

/** 状态刷新中 */
const statusLoading = ref(false)

/** 刷新基础服务、监控采集 exporter 与后台前端容器的运行状态 */
async function loadComposeStatuses(): Promise<void> {
  if (!binding.value) {
    composeStatuses.value = {}
    exporterStatuses.value = {}
    adminState.value = 'unknown'
    return
  }
  statusLoading.value = true
  try {
    await doLoadComposeStatuses()
  } finally {
    statusLoading.value = false
  }
  await loadAdminStatus()
  await loadExporterStatuses()
}

/** ===== 后台前端容器（maozi-cloud-admin-distributeds）状态与启停 ===== */
const adminState = ref('unknown')

const adminRunning = computed(() => adminState.value === 'running')

/** ===== 初始化 Hosts（项目 maozi-cloud-utils/init_hosts.json -> 系统 /etc/hosts） ===== */
const hostsInit = ref<{ total: number; missing: number; initialized: boolean } | null>(null)

const hostsInitState = computed(() => hostsInit.value ?? { total: 0, missing: 0, initialized: false })

/** ===== 容器网段（compose networks.default.external.name -> docker network create） ===== */
const networkState = ref<{ name: string; exists: boolean } | null>(null)

/** 查询容器网段是否已创建 */
async function loadNetworkStatus(): Promise<void> {
  if (!binding.value) {
    networkState.value = null
    return
  }
  const r = await api.projects.networkStatus()
  networkState.value = r.ok && r.data ? r.data : null
}

/** ===== 初始化数据库（init_mysql_db.json：SQL 脚本数组，按需启动 mysql 逐个导入；完成状态以 .db-init.json 标记为准） ===== */
const dbInitState = ref<{ count: number; initialized: boolean; missing: number }>({ count: 0, initialized: false, missing: 0 })

/** 查询数据库初始化状态 */
async function loadDbInitStatus(): Promise<void> {
  if (!binding.value) {
    dbInitState.value = { count: 0, initialized: false, missing: 0 }
    return
  }
  const r = await api.projects.dbInitStatus()
  dbInitState.value = r.ok && r.data ? r.data : { count: 0, initialized: false, missing: 0 }
}

/** 初始化数据库：按需启动 mysql、逐个导入 SQL 脚本；日志走执行日志会话 */
async function onDbInit(skipConfirm = false): Promise<void> {
  if (focusRunning((a) => a.type === 'dbInit')) return
  const s = startSession(
    { type: 'dbInit' },
    {
      label: '初始化数据库',
      icon: '🗄',
      title: '数据库初始化 · init_mysql_db.json',
      sub: 'MySQL 按需启动 · SQL 脚本逐个导入'
    }
  )
  try {
    const r = await api.projects.dbInit(s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? '数据库初始化失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) ElMessage.success('数据库初始化完成')
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
    // 无论成功/失败/中断都刷新一次：标记由主进程写入，状态以最新查询为准
    await loadDbInitStatus()
  }
}

/** ===== 应用服务（单体 / 微服务）：Tab 互斥切换，选中状态持久化 .ui-state.json ===== */
type AppSvcVariant = 'monomer' | 'distributeds'

/** 变体展示名 / 图标 / compose 文件名（文件名与主进程 APP_SVC_DEFS 一致） */
const APP_SVC_LABELS: Record<AppSvcVariant, string> = { monomer: '单体服务', distributeds: '微服务' }
const APP_SVC_ICONS: Record<AppSvcVariant, string> = { monomer: '🧩', distributeds: '☁️' }
const APP_SVC_FILE_NAMES: Record<AppSvcVariant, Record<'admin' | 'services' | 'nginx', string>> = {
  monomer: {
    admin: 'maozi-cloud-admin-monomer-docker.yml',
    services: 'maozi-cloud-services-monomer-docker.yml',
    nginx: 'maozi-cloud-nginx-monomer-docker.yml'
  },
  distributeds: {
    admin: 'maozi-cloud-admin-distributeds-docker.yml',
    services: 'maozi-cloud-services-distributeds-docker.yml',
    nginx: 'maozi-cloud-nginx-distributeds-docker.yml'
  }
}
/** 对侧变体（互斥关闭用） */
const OTHER_APP_VARIANT: Record<AppSvcVariant, AppSvcVariant> = { monomer: 'distributeds', distributeds: 'monomer' }

/** 当前选中的变体 Tab */
const appSvcTab = ref<AppSvcVariant>('distributeds')
/** 各变体的服务清单 */
const appServices = ref<Record<AppSvcVariant, AppServiceEntry[]>>({ monomer: [], distributeds: [] })
/** 当前 docker compose 编排取值（环境/灰度）：业务 .env 优先、其次系统环境变量，参与服务与容器命名 */
const appSvcEnv = ref<{ ENVIRONMENT: string; VERSION: string } | null>(null)
/** 各变体 服务名 → 运行状态 */
const appSvcStatuses = ref<Record<AppSvcVariant, Record<string, string>>>({ monomer: {}, distributeds: {} })
/** 容器 healthcheck 状态（healthy/unhealthy/starting；无 healthcheck 或未运行为空串） */
const appSvcHealths = ref<Record<AppSvcVariant, Record<string, string>>>({ monomer: {}, distributeds: {} })

/** 展示名去掉 maozi-cloud- 前缀与最后一个 - 后缀段（gateway-service → gateway） */
function appSvcName(s: string): string {
  return s.replace(/^maozi-cloud-/, '').replace(/-[^-]+$/, '')
}

function isAppSvcRunning(v: AppSvcVariant, s: string): boolean {
  return (appSvcStatuses.value[v][s] ?? '') === 'running'
}

/** 健康检查状态（仅运行中且定义了 healthcheck 的容器有值） */
function appSvcHealth(v: AppSvcVariant, s: string): string {
  return appSvcHealths.value[v][s] ?? ''
}

/** 变体中运行中的服务数 */
function appSvcRunningCount(v: AppSvcVariant): number {
  return appServices.value[v].filter((x) => isAppSvcRunning(v, x.name)).length
}

/** 当前 Tab 的服务清单 */
const activeAppSvcServices = computed(() => appServices.value[appSvcTab.value])

/** Tab 切换：记忆到 .ui-state.json（git 忽略） */
async function switchAppSvcTab(v: AppSvcVariant): Promise<void> {
  if (appSvcTab.value === v) return
  appSvcTab.value = v
  void api.projects.uiStateSave({ appSvcTab: v })
}

/** ===== 远程服务器（SSH）绑定 ===== */
/** 绑定两步选择：'' 未选 / 'local' 本地 / 'remote' 远程 */
const bindMode = ref<'' | 'local' | 'remote'>('')
/** 远程目录浏览器弹窗 */
const sshBindVisible = ref(false)
/** 可选的 Linux 密钥与当前选中项 */
const sshConfigs = ref<Array<{ id: string; name: string; address: string }>>([])
const sshConfigId = ref('')
/** 当前密钥是否已连接成功 */
const sshConnected = ref(false)
const sshTesting = ref(false)
/** 当前浏览目录及其子目录 */
const sshCwd = ref('/')
const sshDirs = ref<string[]>([])
const sshLoadingDir = ref(false)
const sshError = ref('')

/** 加载 Linux 类型密钥列表 */
async function loadSshConfigs(): Promise<void> {
  const r = await api.projects.sshConfigs()
  sshConfigs.value = r.ok && r.data ? r.data : []
}

/** 打开远程目录浏览器（已连接时补加载根目录列表） */
function openSshBrowser(): void {
  sshBrowserMode.value = 'bind'
  sshBindVisible.value = true
  if (sshConnected.value && sshDirs.value.length === 0) {
    void browseSshDir('/')
  }
}

/** 目录浏览器模式：bind=读取 maozi-cloud-config.json 绑定当前目录；clone=选父目录 + Git 密钥远程拉取代码 */
const sshBrowserMode = ref<'bind' | 'clone'>('bind')

/** 拉取代码（远程）：进入目录浏览器的拉取模式 */
function openSshCloneBrowser(): void {
  sshBrowserMode.value = 'clone'
  sshBindVisible.value = true
  if (sshConnected.value && sshDirs.value.length === 0) {
    void browseSshDir('/')
  }
  void loadGitSecrets()
}

/** 加载 Git 类型密钥（本地/远程拉取代码共用） */
async function loadGitSecrets(): Promise<void> {
  const r = await api.configs.list()
  secrets.value = r.ok && r.data ? r.data.configs.filter((s) => s.type === 'Git') : []
  cloneSecretId.value = ''
}

/** 绑定页内嵌的 SSH 连接测试：成功后加载根目录并显示操作选项 */
async function testSshFromBind(): Promise<void> {
  if (!sshConfigId.value) return
  sshTesting.value = true
  sshError.value = ''
  sshConnected.value = false
  try {
    const r = await api.projects.sshTest(sshConfigId.value)
    if (r.ok) {
      sshConnected.value = true
      sshCwd.value = '/'
      await browseSshDir('/')
    } else {
      sshError.value = r.error ?? '连接失败'
    }
  } finally {
    sshTesting.value = false
  }
}

/** 目录浏览器内的连接测试（逻辑同 testSshFromBind） */
async function testSsh(): Promise<void> {
  if (!sshConfigId.value) return
  sshTesting.value = true
  sshError.value = ''
  sshConnected.value = false
  try {
    const r = await api.projects.sshTest(sshConfigId.value)
    if (r.ok) {
      sshConnected.value = true
      sshCwd.value = '/'
      await browseSshDir('/')
    } else {
      sshError.value = r.error ?? '连接失败'
    }
  } finally {
    sshTesting.value = false
  }
}

/** 列出远程目录下的子目录 */
async function browseSshDir(dir: string): Promise<void> {
  sshLoadingDir.value = true
  sshError.value = ''
  try {
    const r = await api.projects.sshListDir(sshConfigId.value, dir)
    if (r.ok && r.data) {
      sshCwd.value = r.data.path
      sshDirs.value = r.data.items.filter((i) => i.isDir).map((i) => i.name)
    } else {
      sshError.value = r.error ?? '目录读取失败'
    }
  } finally {
    sshLoadingDir.value = false
  }
}

/** 目录名校验（与主进程 sshMkdir 规则一致） */
const SSH_DIR_NAME_RE = /^[A-Za-z0-9._\u4e00-\u9fa5-]{1,64}$/
/** 选择目录页：在当前浏览目录下新建子目录，创建成功后刷新列表 */
async function createSshDir(): Promise<void> {
  let name = ''
  try {
    const r = await ElMessageBox.prompt(`将在 ${sshCwd.value} 下创建子目录`, '创建目录', {
      confirmButtonText: '创建',
      cancelButtonText: '取消',
      inputPlaceholder: '目录名（中文 / 字母 / 数字 / . _ -）',
      inputValidator: (v: string): string | boolean => {
        const n = (v ?? '').trim()
        return SSH_DIR_NAME_RE.test(n) && n !== '.' && n !== '..' ? true : '目录名仅支持中文、字母、数字、点、下划线、连字符（1-64 字符）'
      }
    })
    name = (r.value ?? '').trim()
  } catch {
    return /* 用户取消 */
  }
  const res = await api.projects.sshMkdir(sshConfigId.value, sshCwd.value, name)
  if (res.ok) {
    ElMessage.success(`已创建目录：${name}`)
    await browseSshDir(sshCwd.value)
  } else {
    sshError.value = res.error ?? '创建目录失败'
  }
}

/** 浏览器确认：bind 模式读取当前目录配置完成远程绑定，clone 模式转 confirmSshClone */
async function confirmSshBind(): Promise<void> {
  if (sshBrowserMode.value === 'clone') {
    await confirmSshClone()
    return
  }
  sshError.value = ''
  try {
    // 绑定动作执行时才创建项目（远程绑定/远程 clone 的 saveBinding 写到激活项目上，须先创建并激活）
    if (!(await ensureWizardProject())) return
    const r = await api.projects.sshBindDir(sshConfigId.value, sshCwd.value)
    if (r.ok && r.data) {
      ElMessage.success(`远程绑定成功：${r.data.name}`)
      sshBindVisible.value = false
      await loadState()
    } else {
      sshError.value = r.error ?? '绑定失败'
    }
  } catch (err) {
    sshError.value = (err as Error).message
  }
}

/** 拉取模式确认：选 Git 密钥 → SSH 在远程 git clone 到 <当前目录>/maozi-cloud → 自动绑定；日志走脚本日志会话 */
async function confirmSshClone(): Promise<void> {
  if (!cloneSecretId.value) {
    ElMessage.warning('请选择用于拉取代码的 Git 密钥')
    return
  }
  // 绑定动作执行时才创建项目（clone 完成的 saveBinding 写到激活项目上，须先创建并激活）
  if (!(await ensureWizardProject())) return
  if (focusRunning((a) => a.type === 'sshClone')) return
  const s = startSession({ type: 'sshClone' }, {
    label: `远程拉取 → ${sshCwd.value}/maozi-cloud`,
    icon: '⬇️',
    title: '远程拉取代码',
    sub: `SSH git clone → ${sshCwd.value}/maozi-cloud`
  })
  sshError.value = ''
  try {
    const r = await api.projects.sshClone(sshConfigId.value, cloneSecretId.value, sshCwd.value, s.id)
    finishSession(s, r.ok)
    if (r.ok && r.data) {
      ElMessage.success(`拉取完成并绑定：${r.data.name}${r.data.version ? `（v${r.data.version}）` : ''}`)
      sshBindVisible.value = false
      await loadState()
    } else if (!stopRequestedSids.has(s.id)) {
      ElMessage.error(r.error ?? '远程拉取失败')
    }
  } catch (err) {
    finishSession(s, false)
    if (!stopRequestedSids.has(s.id)) ElMessage.error((err as Error).message)
  }
}

/** ===== 全链路接口查询：按链路 ID 检索当前变体（单体/微服务）所有运行中容器的日志（每条含异常堆栈），并可跳转 Grafana Explore 链路 ===== */
const traceVisible = ref(false)
const traceId = ref('')
const traceLoading = ref(false)
const traceError = ref('')
const traceEntries = ref<TraceLogEntry[]>([])
const traceSummary = ref('')
/** 各条日志是否收起异常堆栈（序号 → true）；默认收起，点「堆栈」或「全部展开堆栈」查看 */
const traceCollapsed = ref<Record<number, boolean>>({})
/** 结果日志框：查询完成后滚动到底部（最新日志在最下面） */
const traceLogBox = ref<HTMLElement>()

/** 滚动令牌：重复查询时递增，使上一次查询遗留的滚动循环立即失效 */
let traceScrollSeq = 0

/** 滚动结果框到真实底端。两类时序陷阱都要兜住：
 *  1. 屏外条目走 content-visibility 估算高度（34px），真实首行折行后更高 —— 每帧渲染出一批真实高度、
 *     底端不断下移，须逐帧重滚追赶；
 *  2. 循环启动时弹窗布局可能尚未完成、内容还没撑出溢出（gap 恒 0），溢出稍后才出现 ——
 *     故须连续多帧 gap≤2 才算稳定，且查询后再延迟兜底重滚一次，避免停在顶部 */
function scrollTraceBottom(seq: number): void {
  let frames = 0
  let settled = 0
  const step = (): void => {
    if (seq !== traceScrollSeq) return
    const el = traceLogBox.value
    if (!el || !el.isConnected) return
    // 先量上一帧滚动后重新裂开的缺口（内容增长发生在两帧之间，赋值后立即量恒为 0）
    const gap = el.scrollHeight - el.scrollTop - el.clientHeight
    el.scrollTop = el.scrollHeight
    // 连续 5 帧 gap≤2 视为稳定；上限 120 帧（约 2s）防御性退出
    if (gap > 2) settled = 0
    else settled++
    if (settled < 5 && ++frames < 120) requestAnimationFrame(step)
  }
  requestAnimationFrame(step)
}

function openTraceQuery(): void {
  traceVisible.value = true
}

/** 链路查询：取 Grafana Explore 的 Tempo TraceQL 跳转地址（域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana）并交系统浏览器打开 */
async function openTraceExplore(): Promise<void> {
  const kw = traceId.value.trim()
  if (!kw) {
    ElMessage.warning('请先输入链路 ID')
    return
  }
  const r = await api.projects.traceExploreUrl(kw)
  if (r.ok && r.data) {
    await api.util.openUrl(r.data)
    return
  }
  ElMessage.error(r.error ?? '获取链路查询地址失败')
}

/** 展示模型：首行识别等级并按关键字高亮，其余行（异常堆栈 / 多行消息）作为正文 */
interface TraceEntryModel {
  entry: TraceLogEntry
  level: LogLineModel['level']
  segments: Array<{ text: string; hit: boolean }>
  body: string[]
  collapsed: boolean
}

const traceModels = computed<TraceEntryModel[]>(() => {
  const kw = traceId.value.trim()
  return traceEntries.value.map((entry, i) => {
    const [head, ...body] = entry.lines
    const lm = (head ?? '').toUpperCase().match(LOG_LEVEL_RE)
    return {
      entry,
      level: lm ? (LOG_LEVEL_MAP[lm[1]] ?? '') : '',
      segments: highlightSegments(head ?? '', kw),
      body,
      collapsed: traceCollapsed.value[i] === true
    }
  })
})

/** 带异常堆栈 / 多行正文的日志条数、日志总行数 */
const traceBodyCount = computed(() => traceModels.value.filter((m) => m.body.length > 0).length)
const traceLineCount = computed(() => traceModels.value.reduce((sum, m) => sum + m.entry.lines.length, 0))
/** 带正文的日志是否都已收起（无正文的日志不参与） */
const traceAllCollapsed = computed(() => traceModels.value.every((m) => m.body.length === 0 || m.collapsed))

function toggleTraceBody(i: number): void {
  traceCollapsed.value[i] = !traceCollapsed.value[i]
}

/** 全部展开 / 全部收起堆栈 */
function toggleTraceAll(): void {
  const collapse = !traceAllCollapsed.value
  for (let i = 0; i < traceModels.value.length; i++) traceCollapsed.value[i] = collapse
}

/** 复制单条日志（首行 + 异常堆栈）到剪贴板 */
async function copyTraceEntry(e: TraceLogEntry): Promise<void> {
  await api.util.copy(e.lines.join('\n'))
  ElMessage.success(`已复制 ${e.lines.length} 行日志到剪贴板`)
}

/** 项目自身代码的包前缀：堆栈中属于它的帧高亮，便于在一长串框架帧里定位业务代码 */
const TRACE_OWN_PKG = 'com.maozi.'

/** 异常堆栈 / 多行消息正文的行归类（着色）：cause = Caused by / Suppressed 根因行；ex = 异常首行；
 *  frame = 堆栈帧（own = 项目自身代码）；more = 省略帧提示；note = 单条日志超长被截断的标注；空串 = 普通文本 */
function traceLineClass(l: string): string {
  if (/^[ \t]*(Caused by|Suppressed):/.test(l)) return 'is-cause'
  // 堆栈帧必带缩进（\tat …）；零缩进的「at …」是多行消息里的普通行
  if (/^[ \t]+at /.test(l)) return l.includes(TRACE_OWN_PKG) ? 'is-frame is-own' : 'is-frame'
  if (/^[ \t]*\.\.\. \d+ (common frames omitted|more)$/.test(l)) return 'is-more'
  if (/^\.\.\. \[单条日志超过 \d+ 行，已省略后 \d+ 行\]$/.test(l)) return 'is-note'
  if (/^[\w$.]+(Exception|Error|Throwable)(:|$)/.test(l)) return 'is-ex'
  return ''
}

/** 按链路 ID 查询全链路日志 */
async function runTraceQuery(): Promise<void> {
  const kw = traceId.value.trim()
  if (!kw) {
    ElMessage.warning('请输入链路 ID')
    return
  }
  traceLoading.value = true
  traceError.value = ''
  traceEntries.value = []
  traceCollapsed.value = {}
  traceSummary.value = ''
  try {
    const r = await api.projects.traceLogQuery(kw, undefined, appSvcTab.value)
    if (r.ok && r.data) {
      traceEntries.value = r.data.entries
      traceSummary.value = r.data.message
      // 结果默认全部收起堆栈（traceCollapsed[i] === true），逐条点「堆栈」或「全部展开堆栈」查看
      const collapsed: Record<number, boolean> = {}
      r.data.entries.forEach((_, i) => (collapsed[i] = true))
      traceCollapsed.value = collapsed
      // 渲染完成后滚动到底部，直接定位到最新的日志；再延迟 400ms 兜底重滚一次，
      // 覆盖弹窗布局/字体加载晚于逐帧循环完成、内容随后才撑出溢出的情况
      const seq = ++traceScrollSeq
      void nextTick(() => scrollTraceBottom(seq))
      setTimeout(() => scrollTraceBottom(seq), 400)
    } else {
      traceError.value = r.error ?? '查询失败'
    }
  } finally {
    traceLoading.value = false
  }
}

/** 面板收起/展开：状态持久化 .ui-state.json */
const basicsCollapsed = ref(false)
const appSvcCollapsed = ref(false)

function toggleBasicsCollapsed(): void {
  basicsCollapsed.value = !basicsCollapsed.value
  void api.projects.uiStateSave({ basicsCollapsed: basicsCollapsed.value })
}

function toggleAppSvcCollapsed(): void {
  appSvcCollapsed.value = !appSvcCollapsed.value
  void api.projects.uiStateSave({ appSvcCollapsed: appSvcCollapsed.value })
}

/** 恢复 UI 状态：应用服务 Tab、面板收起状态与热备开关 */
async function loadUiState(): Promise<void> {
  const r = await api.projects.uiStateGet()
  if (r.ok && r.data) {
    const t = r.data.appSvcTab
    if (t === 'monomer' || t === 'distributeds') appSvcTab.value = t
    if (typeof r.data.basicsCollapsed === 'boolean') basicsCollapsed.value = r.data.basicsCollapsed
    if (typeof r.data.appSvcCollapsed === 'boolean') appSvcCollapsed.value = r.data.appSvcCollapsed
    hotSwapState.value = {
      monomer: r.data.monomerHotSwap === true,
      distributeds: r.data.distributedsHotSwap === true
    }
    if (typeof r.data.checkCode === 'boolean') checkCodeState.value = r.data.checkCode
    if (typeof r.data.regressionTest === 'boolean') regressionTestState.value = r.data.regressionTest
  }
}

/** ===== 应用服务「接口不停机更新」（单体/微服务各一个开关）：开启后 全部重启/编译启动/单服务重启 前先起 -backup 热备容器承接流量 ===== */
const hotSwapState = ref<{ monomer: boolean; distributeds: boolean }>({ monomer: false, distributeds: false })

/** 切换接口不停机更新开关（过程日志走执行会话） */
async function toggleHotSwap(variant: AppSvcVariant): Promise<void> {
  if (focusRunning((a) => a.type === 'hotSwap' && a.variant === variant)) return
  const target = !hotSwapState.value[variant]
  const s = startSession(
    { type: 'hotSwap', variant },
    {
      label: `${APP_SVC_LABELS[variant]} · ${target ? '开启' : '关闭'}接口不停机更新`,
      icon: '🔁',
      title: `${APP_SVC_LABELS[variant]} · 接口不停机更新`,
      sub: target
        ? '生成热备 compose（container_name 加 -backup）· 重启/编译启动时热备容器先承接流量'
        : '删除热备 compose 文件（不动容器）'
    }
  )
  try {
    const r = await api.projects.hotSwap(variant, target, s.id)
    finishSession(s, r.ok)
    if (!r.ok) {
      ElMessage.error(r.error ?? '操作失败')
      return
    }
    hotSwapState.value[variant] = r.data === true
    ElMessage.success(
      target
        ? `已开启：${APP_SVC_LABELS[variant]}的 全部重启 / 编译启动 / 单服务重启 会先启动 -backup 热备容器（健康后）承接流量，完成后再回收`
        : `已关闭：${APP_SVC_LABELS[variant]}热备文件已删除`
    )
  } finally {
    s.running = false
  }
}

/** ===== 应用服务「代码检测」开关（单体/微服务共用一个）：开启后编译启动完成（开了接口不停机更新则在热备回收之后）自动执行 SonarQube 质量门禁扫描 ===== */
const checkCodeState = ref(false)

/** 切换代码检测开关（过程日志走执行会话） */
async function toggleCheckCode(): Promise<void> {
  if (focusRunning((a) => a.type === 'checkCode')) return
  const target = !checkCodeState.value
  const s = startSession(
    { type: 'checkCode' },
    {
      label: `${target ? '开启' : '关闭'}代码检测`,
      icon: '🔍',
      title: '代码检测',
      sub: target
        ? '业务 .env 写入 CHECK_CODE=true · 编译启动完成后自动执行 SonarQube 质量门禁'
        : '业务 .env 移除 CHECK_CODE'
    }
  )
  try {
    const r = await api.projects.checkCode(target, s.id)
    finishSession(s, r.ok)
    if (!r.ok) {
      ElMessage.error(r.error ?? '操作失败')
      return
    }
    checkCodeState.value = r.data === true
    ElMessage.success(
      target
        ? '已开启：编译启动完成后自动执行代码检测（SonarQube 质量门禁），与接口不停机更新同时开启时最后执行'
        : '已关闭：编译启动后不再执行代码检测'
    )
  } finally {
    s.running = false
  }
}

/** ===== 应用服务「接口全流程回归测试」开关（单体/微服务共用一个）：开启后编译启动完成（热备回收、代码检测之后）最后执行 Apifox 全流程回归测试 ===== */
const regressionTestState = ref(false)

/** 切换接口全流程回归测试开关（过程日志走执行会话） */
async function toggleRegressionTest(): Promise<void> {
  if (focusRunning((a) => a.type === 'regressionTest')) return
  const target = !regressionTestState.value
  const s = startSession(
    { type: 'regressionTest' },
    {
      label: `${target ? '开启' : '关闭'}接口全流程回归测试`,
      icon: '🧪',
      title: '接口全流程回归测试',
      sub: target
        ? '业务 .env 写入 REGRESSION_TEST=true · 编译启动完成后最后执行 Apifox 回归测试'
        : '业务 .env 移除 REGRESSION_TEST'
    }
  )
  try {
    const r = await api.projects.regressionTest(target, s.id)
    finishSession(s, r.ok)
    if (!r.ok) {
      ElMessage.error(r.error ?? '操作失败')
      return
    }
    regressionTestState.value = r.data === true
    ElMessage.success(
      target
        ? '已开启：编译启动完成后自动执行接口全流程回归测试（Apifox），与接口不停机更新、代码检测同时开启时最后执行'
        : '已关闭：编译启动后不再执行接口全流程回归测试'
    )
  } finally {
    s.running = false
  }
}

/** 加载两个变体的服务清单与编排取值（环境 / 灰度） */
async function loadAppServices(): Promise<void> {
  if (!binding.value) return
  await Promise.all(
    (['monomer', 'distributeds'] as AppSvcVariant[]).map(async (v) => {
      const r = await api.projects.appServices(v)
      appServices.value[v] = r.ok && r.data ? r.data.services : []
      // 两个变体的编排取值相同，取任一响应
      if (r.ok && r.data?.env) appSvcEnv.value = r.data.env
    })
  )
}

/** 加载两个变体的运行状态与健康状态 */
async function loadAppSvcStatuses(): Promise<void> {
  if (!binding.value) return
  await Promise.all(
    (['monomer', 'distributeds'] as AppSvcVariant[]).map(async (v) => {
      const r = await api.projects.appServicesStatus(v)
      const d = r.ok && r.data ? r.data : { states: {}, healths: {} }
      appSvcStatuses.value[v] = d.states ?? {}
      appSvcHealths.value[v] = d.healths ?? {}
    })
  )
}

/** 各变体 服务名 → 资源占用 */
const appSvcStats = ref<Record<AppSvcVariant, Record<string, ComposeServiceStats>>>({ monomer: {}, distributeds: {} })

/** 首次统计是否已返回（未返回前环形卡数值做呼吸占位） */
const appStatsLoaded = ref(false)
/** 请求进行中标记（防止并发重复拉取） */
let appStatsInFlight = false

/** 拉取应用服务资源统计（preferCache 时可命中启动预取快照） */
async function loadAppSvcStats(preferCache = false): Promise<void> {
  if (!binding.value || appStatsInFlight) return
  appStatsInFlight = true
  try {
    const r = await api.projects.appServicesStats(preferCache)
    if (r.ok && r.data) {
      appSvcStats.value = r.data.stats
      hostCpuCount.value = r.data.cpuCount || 1
      hostMemTotal.value = r.data.hostMemTotal || 0
    } else {
      appSvcStats.value = { monomer: {}, distributeds: {} }
    }
  } catch {
    appSvcStats.value = { monomer: {}, distributeds: {} }
  } finally {
    appStatsInFlight = false
    appStatsLoaded.value = true
  }
}

/** 当前 Tab 某服务的资源占用 */
function appStat(v: AppSvcVariant, name: string): ComposeServiceStats | undefined {
  return appSvcStats.value[v]?.[name]
}

/** 当前 Tab 变体的汇总（CPU/内存合计，仅运行中的服务有统计） */
const appSvcTotal = computed(() => {
  let cpu = 0
  let memUsed = 0
  let memLimit = 0
  for (const x of appServices.value[appSvcTab.value]) {
    const st = appSvcStats.value[appSvcTab.value]?.[x.name]
    if (!st) continue
    cpu += st.cpuPercent
    memUsed += st.memUsed
    memLimit += st.memLimit
  }
  return { cpu, memUsed, memLimit }
})

/** CPU 合计占主机总算力（核数 × 100%）的百分比 */
const appSvcCpuBarValue = computed(() => {
  const cap = Math.max(hostCpuCount.value, 1) * 100
  return Math.min((appSvcTotal.value.cpu / cap) * 100, 100)
})

/** 当前 Tab 变体 CPU 合计折算占用核数 */
const appSvcCoresUsed = computed(() => appSvcTotal.value.cpu / 100)

/** 内存百分比分母：全部服务都设置了内存配额时取配额合计，否则取主机物理内存 */
const appSvcMemDenom = computed(() => {
  const entries = Object.values(appSvcStats.value[appSvcTab.value] ?? {})
  const allLimited = entries.length > 0 && entries.every((st) => st.memLimit > 0)
  return allLimited ? appSvcTotal.value.memLimit : hostMemTotal.value
})

/** 应用服务 CPU 分段环（与基础服务同款：整环 = 全部服务 CPU 合计） */
const appSvcCpuShareSegs = computed<RingShareSeg[]>(() =>
  buildRingSegs(
    activeAppSvcServices.value.map((x) => {
      const st = appStat(appSvcTab.value, x.name)
      return { key: x.name, label: appSvcName(x.base ?? x.name), color: svcBrandColor(x.name), value: st?.cpuPercent ?? 0, tip: `CPU ${(st?.cpuPercent ?? 0).toFixed(2)}%` }
    })
  )
)

/** 应用服务内存分段环（与基础服务同款：整环 = 全部服务已用内存合计） */
const appSvcMemShareSegs = computed<RingShareSeg[]>(() =>
  buildRingSegs(
    activeAppSvcServices.value.map((x) => {
      const st = appStat(appSvcTab.value, x.name)
      return { key: x.name, label: appSvcName(x.base ?? x.name), color: svcBrandColor(x.name), value: st?.memUsed ?? 0, tip: `内存 ${fmtMem(st?.memUsed ?? 0)}` }
    })
  )
)

/** 应用服务内存合计的中心排版（数值 + 单位拆分） */
const appSvcMemUsedCenter = computed(() => splitBytes(appSvcTotal.value.memUsed))

/** ===== 互斥切换确认弹窗：左（将被关闭）→ 右（即将启动）的可视化确认 ===== */
interface MutexPayload {
  /** 说明文案 */
  desc: string
  /** 将被关闭的一侧：变体名与其运行中的服务 */
  stopLabel: string
  stopList: string[]
  /** 即将启动的一侧：操作名与所属变体 */
  startLabel: string
  startSub: string
}

const mutexVisible = ref(false)
const mutexPayload = ref<MutexPayload | null>(null)
/** 等待用户选择的 Promise resolve */
let mutexResolve: ((v: boolean) => void) | null = null

/** 弹出互斥确认，返回用户是否确认 */
function confirmMutex(payload: MutexPayload): Promise<boolean> {
  mutexPayload.value = payload
  mutexVisible.value = true
  return new Promise((resolve) => {
    mutexResolve = resolve
  })
}

/** 关闭互斥确认并回传结果 */
function closeMutex(result: boolean): void {
  mutexVisible.value = false
  mutexResolve?.(result)
  mutexResolve = null
}

/** 互斥确认：启动/重启前另一变体有运行服务时弹可视化确认（skipConfirm 用于重新执行） */
async function confirmAppSvcMutex(v: AppSvcVariant, what: string, skipConfirm: boolean): Promise<boolean> {
  if (skipConfirm) return true
  const other = OTHER_APP_VARIANT[v]
  const otherRunning = appServices.value[other].filter((x) => isAppSvcRunning(other, x.name))
  if (otherRunning.length === 0) return true
  return await confirmMutex({
    desc: `启动「${APP_SVC_LABELS[v]} · ${what}」前，需先关闭${APP_SVC_LABELS[other]}的全部运行容器`,
    stopLabel: APP_SVC_LABELS[other],
    stopList: otherRunning.map((x) => x.base ?? x.name),
    startLabel: what,
    startSub: APP_SVC_LABELS[v]
  })
}

/** 单服务操作：start/stop/restart；主进程在 start/restart 前自动 down 掉另一变体 */
async function onAppService(svc: AppServiceEntry, action: 'start' | 'stop' | 'restart', skipConfirm = false): Promise<void> {
  const v = appSvcTab.value
  const verb = action === 'start' ? '启动' : action === 'stop' ? '关闭' : '重启'
  if (focusRunning((a) => a.type === 'appSvc' && a.service === svc.name && a.action === action)) return
  if (action !== 'stop' && !(await confirmAppSvcMutex(v, `${verb} ${appSvcName(svc.base ?? svc.name)}`, skipConfirm))) return
  const yml = APP_SVC_FILE_NAMES[v][svc.file]
  const s = startSession(
    { type: 'appSvc', variant: v, file: svc.file, service: svc.name, action },
    {
      label: `${appSvcName(svc.base ?? svc.name)} ${verb}`,
      icon: APP_SVC_ICONS[v],
      title: `${APP_SVC_LABELS[v]} · ${verb} ${appSvcName(svc.base ?? svc.name)}`,
      sub:
        action === 'restart'
          ? `docker compose -p <项目名> -f ${yml} stop + rm -f ${svc.name} && up -d · 实时输出`
          : `docker compose -p <项目名> -f ${yml} ${action === 'start' ? `up -d ${svc.name}` : `down ${svc.name}`} · 实时输出`
    }
  )
  try {
    const r = await api.projects.appServiceAction(v, svc.file, svc.name, action, s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? 'docker 操作失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) ElMessage.success(`服务 ${appSvcName(svc.base ?? svc.name)} 已${verb}`)
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
    await loadAppSvcStatuses()
    void loadAppSvcStats()
  }
}

/** 全量启动/关闭/重启当前 Tab 变体；重启 = 先 down 本变体再 up（先 docker-compose down 再 up）；
 *  启动/重启前主进程自动 down 掉另一变体 */
async function onAppServiceAll(action: 'start' | 'stop' | 'restart', skipConfirm = false): Promise<void> {
  const v = appSvcTab.value
  if (focusRunning((a) => a.type === 'appSvcAll' && a.variant === v && a.action === action)) return
  if (action !== 'stop' && !(await confirmAppSvcMutex(v, '全部服务', skipConfirm))) return
  const verb = action === 'start' ? '启动' : action === 'stop' ? '关闭' : '重启'
  const s = startSession(
    { type: 'appSvcAll', variant: v, action },
    {
      label: `${APP_SVC_LABELS[v]}全部${verb}`,
      icon: APP_SVC_ICONS[v],
      title: `${APP_SVC_LABELS[v]} · 全部${verb}`,
      sub: `${APP_SVC_FILE_NAMES[v].services} + ${APP_SVC_FILE_NAMES[v].admin} + ${APP_SVC_FILE_NAMES[v].nginx}${action === 'restart' ? ' · 先 down 再 up' : ' · 实时输出'}`
    }
  )
  try {
    const r = await api.projects.appServiceAll(v, action, s.id)
    if (!r.ok) {
      finishSession(s, false)
      ElMessage.error(r.error ?? 'docker 操作失败')
      return
    }
    // 后台任务：不立即完成会话，等完成标记 __APP_SVC_DONE__/__APP_SVC_FAIL__ 触发
  } catch {
    finishSession(s, false)
  }
}

/** 环境准备就绪：hosts 全部写入、容器网络（若定义）已存在、数据库（若定义）已初始化、镜像（若定义）均已构建 */
const prepReady = computed(
  () =>
    hostsInitState.value.initialized &&
    (!networkState.value?.name || networkState.value.exists) &&
    (dbInitState.value.count === 0 || dbInitState.value.initialized) &&
    initImagesReady.value
)

/** 环境准备清单瓦片：done=已完成（默认不可点，doneClickable 例外：完成后仍可点开，如镜像清单）/ running=执行中（点击看日志）/ todo=待执行 */
const prepTiles = computed(() => {
  const tiles: Array<{
    key: string
    icon: string
    name: string
    done: boolean
    doneClickable: boolean
    running: boolean
    sub: string
    tip: string
    act: () => void
  }> = []
  const hosts = hostsInitState.value
  const hostsRun = runningOf((a) => a.type === 'hostsInit')
  tiles.push({
    key: 'hosts',
    icon: '🌐',
    name: 'Hosts 映射',
    done: hosts.initialized,
    doneClickable: false,
    running: hostsRun,
    sub: hosts.initialized
      ? '已写入系统 /etc/hosts'
      : hostsRun
        ? '执行中 · 点击查看日志'
        : hosts.total
          ? `${hosts.total - hosts.missing}/${hosts.total} 已写入`
          : '待初始化',
    tip: hosts.initialized ? '项目 hosts 映射已全部写入系统 /etc/hosts' : '将 init_hosts.json 的域名映射写入系统 /etc/hosts',
    act: onHostsInit
  })
  if (networkState.value?.name) {
    const n = networkState.value
    const run = runningOf((a) => a.type === 'networkCreate')
    tiles.push({
      key: 'network',
      icon: '🔗',
      name: '容器网段',
      done: n.exists,
      doneClickable: false,
      running: run,
      sub: n.exists ? `网络 ${n.name} 已存在` : run ? '执行中 · 点击查看日志' : '待创建 docker 网络',
      tip: n.exists ? `容器网络 ${n.name} 已存在于 docker` : `创建 compose 引用的外部网络 ${n.name}`,
      act: onNetworkCreate
    })
  }
  if (dbInitState.value.count > 0) {
    const d = dbInitState.value
    const run = runningOf((a) => a.type === 'dbInit')
    tiles.push({
      key: 'db',
      icon: '🗄️',
      name: '数据库初始化',
      done: d.initialized,
      doneClickable: false,
      running: run,
      sub: d.initialized ? `已导入 ${d.count} 个脚本` : run ? '执行中 · 点击查看日志' : `待导入 ${d.count} 个脚本`,
      tip: d.initialized
        ? '已完成初始化（标记：maozi-cloud-develop-admin/.db-init.json，已被 git 忽略）'
        : '启动 MySQL 容器并导入 init_mysql_db.json 定义的数据库脚本',
      act: onDbInit
    })
  }
  const imgs = initImages.value
  tiles.push({
    key: 'images',
    icon: '📦',
    name: '初始化镜像',
    done: initImagesReady.value,
    doneClickable: true,
    running: false,
    sub: initImagesReady.value
      ? `${imgs.length} 个镜像均已构建`
      : imgs.length
        ? `${imgs.filter((i) => i.exists).length}/${imgs.length} 已构建`
        : '待查看镜像清单',
    tip: initImagesReady.value
      ? 'init_base_image.json 定义的镜像均已构建 · 点击查看清单 / 强制重新构建'
      : '打开镜像清单，按需 docker buildx build',
    act: openInitImages
  })
  return tiles
})

/** 环境准备进度：可见瓦片的完成比 */
const prepProgress = computed(() => {
  const total = prepTiles.value.length
  const done = prepTiles.value.filter((t) => t.done).length
  return { done, total, pct: total ? Math.round((done / total) * 100) : 0 }
})

/** ===== 初始化镜像：init_base_image.json（key=镜像名 value=构建目录），对照 docker images 展示与构建 ===== */
const initImagesVisible = ref(false)
const initImagesLoading = ref(false)
const initImagesError = ref('')
const initImages = ref<Array<{ name: string; dir: string; exists: boolean }>>([])

/** 初始化镜像就绪：定义的镜像全部已构建（外层按钮随之切换为完成态） */
const initImagesReady = computed(
  () => initImages.value.length > 0 && initImages.value.every((i) => i.exists)
)

/** 打开镜像清单并刷新构建状态 */
function openInitImages(): void {
  initImagesVisible.value = true
  void loadInitImages()
}

/** 读取初始化镜像清单（对照 docker images 的存在状态） */
async function loadInitImages(): Promise<void> {
  initImagesLoading.value = true
  initImagesError.value = ''
  try {
    const r = await api.projects.initImages()
    if (r.ok && r.data) {
      initImages.value = r.data.images
    } else {
      initImages.value = []
      initImagesError.value = r.error ?? '读取 init_base_image.json 失败'
    }
  } catch (err) {
    // invoke 被 reject（如主进程未注册处理器：应用未重启 dev 加载新 IPC）时给出可见提示
    initImages.value = []
    initImagesError.value = `读取镜像清单失败：${(err as Error).message}`
  } finally {
    initImagesLoading.value = false
  }
}

/** 构建镜像：进入定义目录 docker buildx build -f Dockerfile -t <name> .，日志走会话 */
async function onInitImageBuild(name: string): Promise<void> {
  if (focusRunning((a) => a.type === 'initImage' && a.image === name)) return
  const s = startSession(
    { type: 'initImage', image: name },
    {
      label: `构建镜像 ${name}`,
      icon: '📦',
      title: '初始化镜像 · docker buildx build',
      sub: `${name} · 进入定义目录执行 build（实时输出）`
    }
  )
  try {
    const r = await api.projects.initImageBuild(name, s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? '镜像构建失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) ElMessage.success(`镜像 ${name} 构建完成`)
    void loadInitImages()
  } catch (err) {
    // invoke 被 reject（如主进程未注册处理器）：会话收尾并给出可见错误，不再无感失败
    finishSession(s, false)
    ElMessage.error(`镜像构建发起失败：${(err as Error).message}`)
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
  }
}

/** 探针更新：mvn clean package 编译 maozi-cloud-agent-opentelemetry，产物 jar 覆盖到 business-jdk 镜像目录，日志走会话 */
async function onAgentUpdate(): Promise<void> {
  if (focusRunning((a) => a.type === 'agentUpdate')) return
  const s = startSession(
    { type: 'agentUpdate' },
    {
      label: '探针更新',
      icon: '🛰️',
      title: '探针更新 · Maven 构建',
      sub: 'maozi-cloud-agent-opentelemetry · mvn clean package 后覆盖 business-jdk 镜像目录 jar'
    }
  )
  try {
    const r = await api.projects.agentUpdate(s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? '探针更新失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) ElMessage.success('探针 jar 已更新，强制重新构建 business-jdk 镜像后生效')
  } catch (err) {
    // invoke 被 reject（如主进程未注册处理器）：会话收尾并给出可见错误，不再无感失败
    finishSession(s, false)
    ElMessage.error(`探针更新发起失败：${(err as Error).message}`)
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
  }
}

/** 容器磁盘清除：执行 maozi-cloud-utils/docker-clear.sh（truncate 容器 json 日志、清理悬空镜像等） */
async function onDockerClear(skipConfirm = false): Promise<void> {
  if (focusRunning((a) => a.type === 'dockerClear')) return
  if (!skipConfirm) {
    try {
      await ElMessageBox.confirm(
        '将执行 docker-clear.sh：truncate 容器 json 日志、清理无用镜像/构建缓存等，释放磁盘空间。确认执行？',
        '容器磁盘清除',
        { confirmButtonText: '执行', cancelButtonText: '取消', type: 'warning' }
      )
    } catch {
      return
    }
  }
  const s = startSession(
    { type: 'dockerClear' },
    {
      label: '容器磁盘清除',
      icon: '🧹',
      title: '容器磁盘清除 · docker-clear.sh',
      sub: 'maozi-cloud-utils/docker-clear.sh · 清理容器日志与无用镜像（实时输出）'
    }
  )
  try {
    const r = await api.projects.runScript('dockerClear', s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? '执行失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) ElMessage.success('容器磁盘清除完成')
    // 磁盘/镜像变化后刷新资源快照
    void loadComposeStats()
    void loadAppSvcStats()
  } catch (err) {
    finishSession(s, false)
    ElMessage.error(`执行发起失败：${(err as Error).message}`)
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
  }
}

/** 创建容器网络：docker network create（幂等），日志走执行日志会话 */
async function onNetworkCreate(skipConfirm = false): Promise<void> {
  if (focusRunning((a) => a.type === 'networkCreate')) return
  const name = networkState.value?.name ?? ''
  const s = startSession(
    { type: 'networkCreate' },
    {
      label: '添加容器网段',
      icon: '🔗',
      title: '容器网段 · docker network create',
      sub: `${name || 'docker-compose.yml networks.default.external.name'} · 解析自 docker-compose.yml`
    }
  )
  try {
    const r = await api.projects.networkCreate(s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? '容器网段创建失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) {
      ElMessage.success(`容器网段 ${name} 已就绪`)
      await loadNetworkStatus()
    }
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
  }
}

/** 查询 Hosts 初始化状态 */
async function loadHostsInitStatus(): Promise<void> {
  if (!binding.value) {
    hostsInit.value = null
    return
  }
  const r = await api.projects.hostsInitStatus()
  hostsInit.value = r.ok && r.data ? r.data : null
}

/** 初始化 Hosts：只写入缺失映射、幂等可重复执行，无需弹框确认 */
async function onHostsInit(): Promise<void> {
  if (focusRunning((a) => a.type === 'hostsInit')) return
  const s = startSession(
    { type: 'hostsInit' },
    {
      label: '初始化Hosts',
      icon: '🌐',
      title: '初始化 Hosts · /etc/hosts',
      sub: 'maozi-cloud-utils/init_hosts.json · 实时输出'
    }
  )
  try {
    const r = await api.projects.hostsInit(s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? '初始化失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) {
      ElMessage.success('Hosts 初始化完成')
      await loadHostsInitStatus()
    }
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
  }
}

/** 查询后台前端容器状态 */
async function loadAdminStatus(): Promise<void> {
  if (!binding.value) {
    adminState.value = 'unknown'
    return
  }
  const r = await api.projects.adminContainerStatus()
  adminState.value = r.ok && r.data ? r.data : 'unknown'
}

/** 关闭后台前端容器：docker compose down（镜像保留，重新启动自动重建容器） */
async function onAdminStop(skipConfirm = false): Promise<void> {
  if (!skipConfirm) {
    try {
      await ElMessageBox.confirm(
        '将停止并移除后台前端容器 maozi-cloud-admin-distributeds（docker compose down，镜像保留，重新启动会自动重建）。确定继续吗？',
        '后台关闭',
        { type: 'warning', confirmButtonText: '关闭', cancelButtonText: '取消' }
      )
    } catch {
      return
    }
  }
  if (focusRunning((a) => a.type === 'adminStop')) return
  const s = startSession(
    { type: 'adminStop' },
    {
      label: '后台关闭',
      icon: '🖥️',
      title: '后台前端容器 · 后台关闭',
      sub: 'docker compose down · maozi-cloud-admin-distributeds-docker.yml · 实时输出'
    }
  )
  try {
    const r = await api.projects.adminContainerAction('stop', s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? 'docker 操作失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) {
      ElMessage.success('后台前端容器已关闭')
      await loadAdminStatus()
    }
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
  }
}

/** 查询基础服务运行状态（失败时记录错误，卡片状态显示未知） */
async function doLoadComposeStatuses(): Promise<void> {
  const r = await api.projects.composeStatus()
  if (r.ok && r.data) {
    composeStatuses.value = r.data
    composeStatusError.value = ''
  } else {
    composeStatuses.value = {}
    composeStatusError.value = r.error ?? 'docker 状态查询失败'
  }
}

/** ===== 实时资源占用：docker stats 一次性快照，前端定时轮询（本地 3s / 远程 10s） ===== */
const composeStats = ref<Record<string, ComposeServiceStats>>({})
/** 主机 CPU 核数与物理内存（字节），随统计接口返回 */
const hostCpuCount = ref(1)
const hostMemTotal = ref(0)
/** 请求进行中标记 / 轮询定时器 */
let statsInFlight = false
let statsTimer: ReturnType<typeof setInterval> | undefined

/** 首次统计是否已返回（未返回前大数字做呼吸占位，与服务全停的 0% 区分） */
const statsLoaded = ref(false)

/** 拉取基础服务资源统计（preferCache 时可命中启动预取快照） */
async function loadComposeStats(preferCache = false): Promise<void> {
  if (!binding.value || statsInFlight) return
  statsInFlight = true
  try {
    const r = await api.projects.composeStats(preferCache)
    if (r.ok && r.data) {
      composeStats.value = r.data.stats
      hostCpuCount.value = r.data.cpuCount || 1
      hostMemTotal.value = r.data.hostMemTotal || 0
    } else {
      composeStats.value = {}
    }
  } catch {
    composeStats.value = {}
  } finally {
    statsInFlight = false
    statsLoaded.value = true
  }
}

/** 基础服务资源合计（仅统计有数据的服务） */
const statsTotal = computed(() => {
  let cpu = 0
  let memUsed = 0
  let memLimit = 0
  for (const s of composeServices.value) {
    const st = composeStats.value[s]
    if (!st) continue
    cpu += st.cpuPercent
    memUsed += st.memUsed
    memLimit += st.memLimit
  }
  return { cpu, memUsed, memLimit }
})

const runningServiceCount = computed(() => composeServices.value.filter((s) => isRunning(s)).length)

/** CPU 合计折算占用核数（docker stats 为单核语义百分比，求和后 /100 = 核） */
const cpuCoresUsed = computed(() => statsTotal.value.cpu / 100)

/** CPU 条按全部核心归一化（docker 百分比为单核语义，总和可超 100） */
const cpuBarValue = computed(() => {
  const cap = Math.max(hostCpuCount.value, 1) * 100
  return Math.min((statsTotal.value.cpu / cap) * 100, 100)
})

/** ===== 服务占比分段环（CPU / 内存共用）：整环 = 全部服务占用合计，每段一个服务 ===== */
/** 分段环数据：弧长与起点均按 pathLength=100 归一 */
interface RingShareSeg {
  /** 服务原始名（作 key） */
  key: string
  /** 展示名 */
  label: string
  /** 品牌主色（与服务卡片头像同色系） */
  color: string
  /** 占合计百分比（0-100） */
  pct: number
  /** 弧长（归一 100） */
  len: number
  /** 起点偏移（归一 100，正值） */
  offset: number
  /** 悬浮提示：该服务的具体占用 */
  tip: string
}

/** 服务品牌主色：取品牌渐变首个色值，未匹配到色值时用默认灰 */
function svcBrandColor(s: string): string {
  return svcVisual(s).grad.match(/#[0-9a-f]{6}/i)?.[0] ?? '#94a3b8'
}

/** 段间缝隙（pathLength=100 归一）：段与段之间留缝更显精致；过小的段保留原值避免被缝吃光 */
const RING_SEG_GAP = 0.8

/** 品牌色撞色时的补位色板：同一环内颜色保持可区分（如 rocketmq 两个组件同为粉色） */
const RING_FALLBACK_COLORS = [
  '#2563eb', '#dc2626', '#059669', '#d97706', '#7c3aed', '#0891b2', '#be185d', '#4d7c0f', '#b45309', '#4338ca',
  '#0f766e', '#c2410c', '#9d174d', '#166534', '#1d4ed8', '#a16207', '#6d28d9', '#155e75', '#86198f', '#3f6212'
]

/** 构造分段环：仅保留占用 > 0 的服务，按占比降序自 12 点方向顺时针排布；品牌色撞色时从色板补位；合计 ≤ 0 返回空 */
function buildRingSegs(items: Array<{ key: string; label: string; color: string; value: number; tip: string }>): RingShareSeg[] {
  const total = items.reduce((acc, it) => acc + it.value, 0)
  if (total <= 0) return []
  let start = 0
  let poolIdx = 0
  const used = new Set<string>()
  return items
    .filter((it) => it.value > 0)
    .sort((a, b) => b.value - a.value)
    .map((it) => {
      const pct = (it.value / total) * 100
      const len = pct > RING_SEG_GAP * 2 ? pct - RING_SEG_GAP : Math.max(pct, 0.3)
      let color = it.color
      if (used.has(color)) {
        while (poolIdx < RING_FALLBACK_COLORS.length && used.has(RING_FALLBACK_COLORS[poolIdx])) poolIdx++
        if (poolIdx < RING_FALLBACK_COLORS.length) color = RING_FALLBACK_COLORS[poolIdx]
        // 色板耗尽时保留原色（服务极多的极端场景）
      }
      used.add(color)
      const seg: RingShareSeg = { key: it.key, label: it.label, color, tip: it.tip, pct, len, offset: 100 - start }
      start += pct
      return seg
    })
}

/** 核数显示：≥10 核保留 1 位小数，否则 2 位 */
function fmtCores(c: number): string {
  return c >= 10 ? c.toFixed(1) : c.toFixed(2)
}

/** 基础服务 CPU 分段环（值取单核语义百分比，占比按合计归一） */
const cpuShareSegs = computed<RingShareSeg[]>(() =>
  buildRingSegs(
    composeServices.value.map((s) => {
      const st = composeStats.value[s]
      return { key: s, label: svcName(s), color: svcBrandColor(s), value: st?.cpuPercent ?? 0, tip: `CPU ${(st?.cpuPercent ?? 0).toFixed(2)}%` }
    })
  )
)

/** 基础服务内存分段环（值取已用字节，占比按合计归一） */
const memShareSegs = computed<RingShareSeg[]>(() =>
  buildRingSegs(
    composeServices.value.map((s) => ({
      key: s,
      label: svcName(s),
      color: svcBrandColor(s),
      value: composeStats.value[s]?.memUsed ?? 0,
      tip: `内存 ${fmtMem(composeStats.value[s]?.memUsed ?? 0)}`
    }))
  )
)

/** ===== 分段环悬浮联动：悬浮段高亮 + 跟随鼠标提示（基础服务 / 应用服务四张环卡共用） ===== */
/** 悬浮态所在环卡：基础服务与应用服务（当前 Tab 变体）的 CPU / 内存环分别标记 */
type RingKind = 'cpu' | 'mem' | 'appCpu' | 'appMem'

/** 当前悬浮段：kind 标记所在环卡，seg 为悬浮段数据，tip 标记是否显示跟随提示（占比列表联动只高亮不弹提示） */
const ringHover = ref<{ kind: RingKind; seg: RingShareSeg; tip: boolean } | null>(null)

/** 跟随提示的窗口坐标（fixed 定位） */
const ringTipXY = ref({ x: 0, y: 0 })

/** 跟随提示元素：定位时量取实际尺寸用于窗口边缘翻转 */
const ringTipEl = ref<HTMLElement | null>(null)

/** 提示内容：仅悬浮环段时开启（悬浮占比列表项不弹提示） */
const ringTipData = computed(() => {
  const h = ringHover.value
  return h?.tip ? h : null
})

/** 环段样式类：悬浮段高亮，同环其余段弱化（环与占比列表双向联动共用） */
function ringSegCls(kind: RingKind, key: string): { hover: boolean; dim: boolean } {
  const h = ringHover.value
  if (!h || h.kind !== kind) return { hover: false, dim: false }
  return { hover: h.seg.key === key, dim: h.seg.key !== key }
}

/** 环段进入悬浮：记录悬浮段并定位跟随提示 */
function ringSegEnter(kind: RingKind, seg: RingShareSeg, e: MouseEvent) {
  ringHover.value = { kind, seg, tip: true }
  placeRingTip(e)
}

/** 环段上移动：提示跟随鼠标 */
function ringSegMove(e: MouseEvent) {
  if (ringHover.value?.tip) placeRingTip(e)
}

/** 环段离开悬浮：段间穿越时新段进入先于旧段离开触发（悬浮态已易主），仅真正离开环时清空 */
function ringSegLeave(key: string, e: MouseEvent) {
  if (ringHover.value?.seg.key !== key) return
  if ((e.relatedTarget as Element | null)?.classList?.contains('pc-ring-arc')) return
  ringHover.value = null
}

/** 占比列表项悬浮：仅联动高亮环上对应段（列表项自身已含全部信息，不弹跟随提示） */
function ringSegLink(kind: RingKind, seg: RingShareSeg) {
  ringHover.value = { kind, seg, tip: false }
}

/** 跟随提示定位：默认鼠标右下角，临近窗口边缘翻转到鼠标左上（元素量取失败按预估值兜底） */
function placeRingTip(e: MouseEvent) {
  const gap = 12
  const w = ringTipEl.value?.offsetWidth ?? 176
  const h = ringTipEl.value?.offsetHeight ?? 58
  let x = e.clientX + gap
  let y = e.clientY + gap
  if (x + w > window.innerWidth) x = e.clientX - w - gap
  if (y + h > window.innerHeight) y = e.clientY - h - gap
  ringTipXY.value = { x, y }
}

/** 数据刷新或 Tab 切换后悬浮段可能已消失：不在环内时清空联动，防止提示滞留 */
watch([cpuShareSegs, memShareSegs, appSvcCpuShareSegs, appSvcMemShareSegs], ([cpu, mem, appCpu, appMem]) => {
  const h = ringHover.value
  if (!h) return
  const segs = h.kind === 'cpu' ? cpu : h.kind === 'mem' ? mem : h.kind === 'appCpu' ? appCpu : appMem
  if (!segs.some((s) => s.key === h.seg.key)) ringHover.value = null
})

/** 基础服务内存合计的中心排版（数值 + 单位拆分） */
const memUsedCenter = computed(() => splitBytes(statsTotal.value.memUsed))

/** 内存分母：全部运行容器都设了配额才按配额合计；有任一未设（含混合场景）用宿主机物理内存 */
const memAllLimited = computed(() => {
  const entries = Object.values(composeStats.value)
  return entries.length > 0 && entries.every((st) => st.memLimit > 0)
})

const memTotalDenom = computed(() => (memAllLimited.value ? statsTotal.value.memLimit : hostMemTotal.value))

/** 服务卡片顶部品牌栏：品牌色柔和斜向渐变（配合点阵纹理层） */
function svcBandStyle(s: string): Record<string, string> {
  const soft = svcVisual(s).glow.replace(/,\s*[\d.]+\)$/, ', 0.1)')
  return { background: `linear-gradient(135deg, ${soft}, rgba(255, 255, 255, 0) 68%)` }
}

/** ===== 服务列表筛选：关键字搜索 + 状态（全部 / 运行中 / 已停止） ===== */
const svcFilter = ref<'all' | 'running' | 'stopped'>('all')
const svcSearch = ref('')

const stoppedServiceCount = computed(() => composeServices.value.length - runningServiceCount.value)

/** 按状态与关键字（原名 / 展示名）过滤后的服务 */
const filteredServices = computed(() => {
  const kw = svcSearch.value.trim().toLowerCase()
  return composeServices.value.filter((s) => {
    if (svcFilter.value === 'running' && !isRunning(s)) return false
    if (svcFilter.value === 'stopped' && isRunning(s)) return false
    if (kw && !s.toLowerCase().includes(kw) && !svcName(s).toLowerCase().includes(kw)) return false
    return true
  })
})

/** 过滤无结果时的提示文案 */
const svcNoneText = computed(() => {
  const kw = svcSearch.value.trim()
  if (kw) return `没有名称包含「${kw}」的服务`
  return svcFilter.value === 'stopped' ? '没有已停止的服务 · 全部运行中 ✅' : '没有运行中的服务'
})

/** 是否存在未设内存配额的运行容器（展示「未设上限」标注） */
const memUnlimited = computed(() => !memAllLimited.value)

/** CPU 占比（相对 CPU 配额）；未设配额返回 0，不显示比例条 */
function svcCpuPct(st: ComposeServiceStats): number {
  if (st.cpusLimit <= 0) return 0
  return Math.min((st.cpuPercent / (st.cpusLimit * 100)) * 100, 100)
}

function svcCpuBar(st: ComposeServiceStats): string {
  return `${svcCpuPct(st)}%`
}

/** 内存占比（相对容器配额）；未设配额返回 0，不显示比例条 */
function svcMemPct(st: ComposeServiceStats): number {
  if (st.memLimit <= 0) return 0
  return Math.min((st.memUsed / st.memLimit) * 100, 100)
}

function svcMemBar(st: ComposeServiceStats): string {
  return `${svcMemPct(st)}%`
}

/** 负载等级（仅设了配额时才有"超配额"语义）：CPU 阈值 60% / 90% */
function svcCpuLevel(st: ComposeServiceStats): string {
  if (st.cpusLimit <= 0) return ''
  const pct = svcCpuPct(st)
  if (pct >= 90) return 'high'
  return pct >= 60 ? 'warn' : ''
}

/** 内存负载等级：阈值 70% / 90% */
function svcMemLevel(st: ComposeServiceStats): string {
  if (st.memLimit <= 0) return ''
  const pct = svcMemPct(st)
  if (pct >= 90) return 'high'
  return pct >= 70 ? 'warn' : ''
}

/** 字节数格式化（1024 进制，KiB / MiB / GiB） */
function fmtBytes(n: number): string {
  if (!n || n <= 0) return '0 B'
  const units = ['B', 'KiB', 'MiB', 'GiB', 'TiB']
  let v = n
  let i = 0
  while (v >= 1024 && i < units.length - 1) {
    v /= 1024
    i++
  }
  return `${v >= 100 ? v.toFixed(0) : v.toFixed(1)} ${units[i]}`
}

/** 服务内存格式化：始终以 MiB 显示具体数值（如 1028 MiB），避免 1.0 GiB 这类粗略读数 */
function fmtMem(n: number): string {
  if (!n || n <= 0) return '0 MiB'
  const mib = n / 1024 ** 2
  if (mib < 1) return fmtBytes(n)
  return `${mib >= 100 ? mib.toFixed(0) : mib.toFixed(1)} MiB`
}

/** 字节数拆成数值 + 单位（环形中心大数字排版用：数值加粗、单位小号灰） */
function splitBytes(n: number): { v: string; u: string } {
  const m = fmtBytes(n).match(/^([\d.]+)\s*(.+)$/)
  return m ? { v: m[1], u: m[2] } : { v: fmtBytes(n), u: '' }
}

/**
 * 资源轮询生命周期（组件被 KeepAlive 缓存）：
 * - 首次挂载与每次回到页面：onActivated 启动轮询（本地 3s / 远程 10s）并刷新运行状态
 * - 切走导航：onDeactivated 暂停轮询并收起弹窗（会话与日志订阅保留，数据继续累积）
 */
onActivated(() => {
  if (!statsTimer)
    statsTimer = setInterval(() => {
      void loadComposeStats()
      void loadAppSvcStats()
      void loadAppSvcStatuses()
    }, binding.value?.remote ? 10000 : 3000)
  // 回到页面时刷新准备态：docker-compose.yml 可能已被外部修改（新增/删除服务、改网段名），
  // 服务列表需重读（loadComposeServices 内部连带刷新运行状态），hosts 与容器网段同理
  void loadComposeServices()
  // 预置面板目录同理可能已被外部增删（面板 JSON 随仓库演进），重读以更新监控按钮显隐
  void loadDashboardServices()
  void loadHostsInitStatus()
  void loadNetworkStatus()
  void loadDbInitStatus()
  void loadInitImages()
  void loadAppSvcStatuses()
  // git 仓库状态同理可能已变化（如目录外删除了 .git），刷新后按需隐藏分支与拉取/切换按钮
  void loadGitInfo()
  // 绑定元信息同理：maozi-cloud-config.json 的 name/version 可能已被外部修改
  // （远程绑定的配置文件在服务器上无法本地监听，切回页面时经 state 重读同步兜底）
  void api.projects.state().then((r) => {
    if (r.ok) binding.value = r.data ?? null
  })
  // 窗口聚焦/回到前台即刷新：终端里切分支等外部变更切回即感知（监听幂等，重复激活先移除再挂）
  window.removeEventListener('focus', refreshGitOnFocus)
  document.removeEventListener('visibilitychange', refreshGitOnFocus)
  window.addEventListener('focus', refreshGitOnFocus)
  document.addEventListener('visibilitychange', refreshGitOnFocus)
  // 定时探测远程新提交（仅 git 仓库时实际生效）
  startGitRemoteWatch()
  // 回页首拉带 preferCache：10 分钟内的快照直接渲染（主进程 STATS_SNAPSHOT_TTL），随后由轮询刷新
  void loadComposeStats(true)
  void loadAppSvcStats(true)
})

onDeactivated(() => {
  if (statsTimer) {
    clearInterval(statsTimer)
    statsTimer = undefined
  }
  window.removeEventListener('focus', refreshGitOnFocus)
  document.removeEventListener('visibilitychange', refreshGitOnFocus)
  // 切走导航停止远程提交探测
  stopGitRemoteWatch()
  stopLogFollow()
  scriptVisible.value = false
  logVisible.value = false
  cloneVisible.value = false
  envVisible.value = false
})

onUnmounted(() => {
  if (statsTimer) clearInterval(statsTimer)
  window.removeEventListener('focus', refreshGitOnFocus)
  document.removeEventListener('visibilitychange', refreshGitOnFocus)
})

/** 基础服务操作（service=all 为全部）：启动走一键部署脚本、rebuild 强制重建，停止 / 重启走 compose；日志走执行会话 */
async function onCompose(
  service: string,
  action: 'start' | 'stop' | 'restart' | 'rebuild',
  skipConfirm = false
): Promise<void> {
  const isAll = service === 'all'
  const isAllStart = isAll && action === 'start'
  const isAllStop = isAll && action === 'stop'
  const isAllRestart = isAll && action === 'restart'
  const isRebuild = action === 'rebuild'
  const isRestart = action === 'restart'
  if (focusRunning((a) => a.type === 'compose' && a.service === service && a.action === action)) return
  const s = startSession(
    { type: 'compose', service, action },
    {
      label: isRebuild
        ? '重建自研服务'
        : isAllStart
          ? '全量启动'
          : isAllStop
            ? '全量关闭'
            : isAllRestart
              ? '全量重启'
              : `${svcName(service)} ${action === 'start' ? '启动' : action === 'stop' ? '关闭' : '重启'}`,
      icon: '🐳',
      title: isRebuild
        ? 'Docker 服务 · 重新构建自研中间件'
        : isAllStart
          ? 'Docker 服务 · 全量中间件启动'
          : isAllStop
            ? 'Docker 服务 · 全量中间件关闭'
            : isAllRestart
              ? 'Docker 服务 · 全量中间件重启'
              : `Docker 服务 · ${action === 'start' ? '启动' : action === 'stop' ? '关闭' : '重启'} ${svcName(service)}`,
      sub: isRebuild
        ? 'bash maozi-cloud-build-basics-force.sh · 强制 mvn 构建 + 重建镜像 · 实时输出'
        : isAllStart
          ? 'bash maozi-cloud-deploy-basics-all.sh · 补齐缺失镜像并启动全部 · 实时输出'
          : isAllStop
            ? 'docker compose down · 实时输出'
            : isAllRestart
              ? 'docker compose down && docker compose up -d · 实时输出'
              : isRestart
                ? `docker compose stop + rm -f ${service} && docker compose up -d ${service} · 实时输出`
                : action === 'start'
                  ? `bash maozi-cloud-deploy-basics-all.sh ${service} · 补齐缺失镜像并启动 · 实时输出`
                  : `docker compose stop + rm -f ${service} · 实时输出`
    }
  )
  try {
    const r = await api.projects.composeAction(service, action, s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? 'docker 操作失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) {
      ElMessage.success(
        isRebuild
          ? '自研中间件镜像已重建并重启运行中的容器'
          : isAllStart
            ? '全部基础中间件已启动'
            : isAllStop
              ? '全部基础中间件已关闭'
              : isAllRestart
                ? '全部基础中间件已重启'
                : action === 'start'
                  ? `服务 ${svcName(service)} 已启动`
                  : action === 'stop'
                    ? `服务 ${svcName(service)} 已关闭`
                    : `服务 ${svcName(service)} 已重启`
      )
      await loadComposeStatuses()
    }
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
  }
}

/** 监控采集开关：开启 = up -d 对应 exporter 容器供 Prometheus 抓取；关闭 = stop + rm 停止采集；日志走执行会话 */
async function onExporterToggle(service: string): Promise<void> {
  if (focusRunning((a) => a.type === 'exporter' && a.service === service)) return
  const action: 'start' | 'stop' = exporterRunning(service) ? 'stop' : 'start'
  const name = svcName(service)
  const exporter = `${service}-exporter`
  const verb = action === 'start' ? '开启' : '关闭'
  const s = startSession(
    { type: 'exporter', service, action },
    {
      label: `${name} 监控采集${verb}`,
      icon: '📡',
      title: `监控采集 · ${verb} ${name}`,
      sub:
        action === 'start'
          ? `docker compose up -d ${exporter} · 供 Prometheus 抓取 · 实时输出`
          : `docker compose stop + rm ${exporter} · 停止指标采集 · 实时输出`
    }
  )
  try {
    const r = await api.projects.exporterAction(service, action, s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? 'docker 操作失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) {
      ElMessage.success(`${name} 监控采集已${verb}`)
      await loadExporterStatuses()
    }
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
  }
}

/** 编译启动脚本：按目标变体互斥 —— 对侧有运行容器时先确认并在同一会话中关闭，再执行脚本 */
async function onRunScript(kind: DeployKind, skipConfirm = false): Promise<void> {
  // 同一脚本已在运行则聚焦其日志会话，否则新建会话并发执行
  if (focusRunning((a) => a.type === 'script' && a.kind === kind)) return
  const meta = DEPLOY_META[kind]
  if (!meta) {
    ElMessage.warning('该操作请在页面上重新发起')
    return
  }
  // 互斥：目标变体的对侧有运行容器时弹可视化确认（重新执行时静默处理）
  const other = OTHER_APP_VARIANT[meta.variant]
  const otherRunning = () => appServices.value[other].filter((x) => isAppSvcRunning(other, x.name))
  if (!skipConfirm && otherRunning().length > 0) {
    const go = await confirmMutex({
      desc: `执行「${meta.title}」前，需先关闭${APP_SVC_LABELS[other]}的全部运行容器`,
      stopLabel: APP_SVC_LABELS[other],
      stopList: otherRunning().map((x) => x.base ?? x.name),
      startLabel: meta.title,
      startSub: '部署脚本 · 编译 + 启动'
    })
    if (!go) return
  }
  const s = startSession({ type: 'script', kind }, { label: meta.title, ...meta })
  try {
    // 同一会话内先关闭对侧容器（若有运行），再执行编译启动脚本。
    // foreground 模式：等待真实完成且不发 __APP_SVC_DONE__——后台模式的标记会把本脚本会话提前标记完成
    if (otherRunning().length > 0) {
      const rs = await api.projects.appServiceAll(other, 'stop', s.id, { foreground: true })
      if (!rs.ok) {
        finishSession(s, false)
        ElMessage.error(rs.error ?? '关闭对侧服务失败')
        return
      }
      await loadAppSvcStatuses()
    }
    const r = await api.projects.runScript(kind, s.id)
    finishSession(s, r.ok)
    if (!r.ok && !stopRequestedSids.has(s.id)) ElMessage.error(r.error ?? '脚本执行失败')
    else if (r.ok && !stopRequestedSids.has(s.id)) ElMessage.success(meta.done)
  } finally {
    s.running = false
    stopRequestedSids.delete(s.id)
    // 脚本结束（含后台运行结束）后刷新应用服务状态与指标
    await loadAppSvcStatuses()
    void loadAppSvcStats()
    // 容器从 created → running 需要几秒，延迟补刷确保最终状态正确
    setTimeout(() => void loadAppSvcStatuses(), 5000)
  }
}

/** 打开本地拉取代码弹窗 */
async function openCloneDialog(): Promise<void> {
  await loadGitSecrets()
  cloneDest.value = ''
  cloneLogs.value = []
  cloneVisible.value = true
}

/** 选择克隆目标父目录 */
async function pickCloneDest(): Promise<void> {
  const r = await api.projects.pickDir()
  if (!r.ok) {
    ElMessage.error(r.error ?? '选择目录失败')
    return
  }
  if (r.data) cloneDest.value = r.data
}

/** 本地拉取代码：克隆到 <目标目录>/maozi-cloud 后自动绑定 */
async function startClone(): Promise<void> {
  if (!cloneSecretId.value) {
    ElMessage.warning('请选择密钥')
    return
  }
  if (!cloneDest.value) {
    ElMessage.warning('请选择目标目录')
    return
  }
  // 每次拉取前清空上一轮 git 输出
  cloneLogs.value = []
  cloning.value = true
  try {
    // 绑定动作执行时才创建项目（clone 完成的 saveBinding 写到激活项目上，须先创建并激活）
    if (!(await ensureWizardProject())) return
    const r = await api.projects.clone(cloneSecretId.value, cloneDest.value)
    if (!r.ok || !r.data) {
      ElMessage.error(r.error ?? '拉取失败')
      return
    }
    ElMessage.success(`拉取完成并绑定：${r.data.name}${r.data.version ? `（v${r.data.version}）` : ''}`)
    cloneVisible.value = false
    await loadState()
  } finally {
    cloning.value = false
  }
}

async function onOpenDir(): Promise<void> {
  const r = await api.projects.openDir()
  if (!r.ok) {
    ElMessage.error(r.error ?? '打开目录失败')
  }
}

/** ===== 项目 git 管理：仓库检测 / 拉取代码 / 切换分支 ===== */
/** 是否 git 仓库与当前分支 */
const gitInfo = ref<{ isRepo: boolean; branch: string }>({ isRepo: false, branch: '' })
const gitPulling = ref(false)

/** 读取 git 仓库状态与本地最后一次提交 */
async function loadGitInfo(): Promise<void> {
  const r = await api.projects.gitInfo()
  if (r.ok && r.data) {
    gitInfo.value = r.data
    // 最后一次提交随 gitInfo 即时就绪（本地读取，不等远程检测）
    gitLastCommit.value = { sha: r.data.lastSha ?? '', time: r.data.lastTime ?? '' }
  } else {
    gitInfo.value = { isRepo: false, branch: '', lastSha: '', lastTime: '' }
  }
}

/** ===== 远程新提交检测：定时 git fetch 统计落后提交数，有新提交则提示拉取 ===== */
const gitRemoteBehind = ref(0)
/** 本地领先远程的提交数（与 behind 同时 >0 即本地与远程分叉，拉取需选策略） */
const gitRemoteAhead = ref(0)
/** 探测代际：切换分支成功时自增，作废在途旧分支的探测响应（其分支/分叉数据回来后不得覆盖新分支状态） */
let gitProbeEpoch = 0
/** 本地最后一次提交：短 sha + 提交时间（原始串形如 2026-09-29 14:30:25 +0800） */
const gitLastCommit = ref<{ sha: string; time: string }>({ sha: '', time: '' })
/** 远程提交探测定时器（30 秒） */
let gitCheckTimer: ReturnType<typeof setInterval> | null = null
/** 防重复提示：同一批新提交只 toast 一次，归零后重置 */
let gitBehindNotified = false

/** 提交时间展示：2026-09-29 14:30:25 +0800 → 09-29 14:30 */
function fmtGitCommitTime(t: string): string {
  const m = t.match(/(\d{4})-(\d{2})-(\d{2}) (\d{2}:\d{2})/)
  return m ? `${m[2]}-${m[3]} ${m[4]}` : t
}

/** 即时检测远程状态（git fetch 网络）：更新落后/领先/最后提交与分支显示，返回 ahead/behind 供调用方判定分叉 */
async function probeGitRemote(): Promise<{ ahead: number; behind: number }> {
  const epoch = gitProbeEpoch
  let probed = false
  try {
    const r = await api.projects.gitRemoteCheck()
    // 等待期间发生了分支切换：本次响应是旧分支的数据，丢弃（分支名/分叉状态都已按新分支更新）
    if (epoch === gitProbeEpoch) {
      if (r.ok && r.data && r.data.isRepo) {
        // 分支可能被外部（终端等）切换：gitRemoteCheck 每次都会读当前分支（本地读取，不依赖网络），
        // 轮询顺带同步显示，控制台无需任何操作即可追上外部变更
        if (r.data.branch && r.data.branch !== gitInfo.value.branch) {
          gitInfo.value = { ...gitInfo.value, isRepo: true, branch: r.data.branch }
          gitBehindNotified = false
        }
        gitRemoteBehind.value = r.data.behind
        gitRemoteAhead.value = r.data.ahead ?? 0
        gitLastCommit.value = { sha: r.data.lastSha, time: r.data.lastTime }
        probed = true
      } else {
        gitRemoteBehind.value = 0
        gitRemoteAhead.value = 0
        probed = true
      }
    }
  } catch {
    /* 网络失败静默：下次轮询再试 */
  }
  const behind = gitRemoteBehind.value
  const ahead = gitRemoteAhead.value
  if (probed) {
    if (behind > 0 && !gitBehindNotified) {
      gitBehindNotified = true
      ElMessage({
        type: 'info',
        duration: 6000,
        showClose: true,
        message: `检测到远程有 ${behind} 个新提交，点击「拉取代码」更新`
      })
    }
    if (behind === 0) gitBehindNotified = false
  }
  return { ahead, behind }
}

/** 定时/回页轮询入口：拉取进行中跳过，其余交给 probeGitRemote */
async function checkGitRemote(): Promise<void> {
  if (!binding.value || !gitInfo.value.isRepo || gitPulling.value) return
  await probeGitRemote()
}

/** isRepo 就绪监听的停止函数（首查后即停止） */
let gitCheckWatchStop: (() => void) | null = null

/** 上次聚焦刷新时间（节流用） */
let gitFocusRefreshAt = 0
/** 窗口聚焦/回到前台即刷新 git 状态：在终端等外部切换分支后切回应用可立刻感知（5s 节流防频繁切换） */
function refreshGitOnFocus(): void {
  if (document.visibilityState !== 'visible') return
  const now = Date.now()
  if (now - gitFocusRefreshAt < 5_000) return
  gitFocusRefreshAt = now
  if (!binding.value) return
  void loadGitInfo()
  void checkGitRemote()
}

/** 启动远程提交探测（已启动则忽略） */
function startGitRemoteWatch(): void {
  if (gitCheckTimer) return
  // gitInfo 就绪（isRepo 变真）立即首查（fetch 网络耗时即全部延迟），之后每 30 秒探测一次
  gitCheckWatchStop?.()
  gitCheckWatchStop = watch(
    () => gitInfo.value.isRepo,
    (isRepo) => {
      if (isRepo) {
        void checkGitRemote()
        gitCheckWatchStop?.()
        gitCheckWatchStop = null
      }
    },
    { immediate: true }
  )
  gitCheckTimer = setInterval(() => void checkGitRemote(), 30_000)
}

/** 停止远程提交探测（定时器与 isRepo 监听） */
function stopGitRemoteWatch(): void {
  if (gitCheckTimer) {
    clearInterval(gitCheckTimer)
    gitCheckTimer = null
  }
  gitCheckWatchStop?.()
  gitCheckWatchStop = null
}

onUnmounted(stopGitRemoteWatch)

/** 拉取代码：先即时 fetch 检测，本地与远程分叉时弹窗选策略（变基/合并/重置），否则直接拉取 */
async function onGitPull(): Promise<void> {
  if (gitPulling.value) return
  if (focusRunning((a) => a.type === 'gitPull' || a.type === 'gitCheckout')) return
  gitPulling.value = true
  try {
    const st = await probeGitRemote()
    if (st.ahead > 0 && st.behind > 0) {
      openPullDiverge()
      return
    }
  } finally {
    gitPulling.value = false
  }
  await runGitPull()
}

/** ===== 分叉处理弹窗：本地与远程各有新提交，选择拉取策略 ===== */
const pullDivergeVisible = ref(false)
/** 选中的分叉处理策略 */
const pullDivergeMode = ref<'rebase' | 'merge' | 'reset'>('rebase')

/** 打开分叉处理弹窗 */
function openPullDiverge(): void {
  // 每次打开重置为推荐策略，避免上次选择残留
  pullDivergeMode.value = 'rebase'
  pullDivergeVisible.value = true
}

/** 按所选策略执行拉取 */
async function confirmPullDiverge(): Promise<void> {
  const mode = pullDivergeMode.value
  pullDivergeVisible.value = false
  await runGitPull(mode)
}

/** 执行拉取（git pull / 变基 / 合并 / 硬重置到远程），日志走脚本日志会话，成功后刷新分支与项目版本 */
async function runGitPull(mode: '' | 'rebase' | 'merge' | 'reset' = ''): Promise<void> {
  if (focusRunning((a) => a.type === 'gitPull' || a.type === 'gitCheckout')) return
  const s = startSession({ type: 'gitPull' }, {
    label: mode === 'reset' ? '重置到远程' : mode === 'rebase' ? '变基拉取' : mode === 'merge' ? '合并拉取' : '拉取代码',
    icon: mode === 'reset' ? '⚠️' : '⬇️',
    title: '拉取代码',
    sub: `${mode === 'reset' ? 'git fetch + reset --hard @{u}' : `git pull${mode === 'rebase' ? ' --rebase' : ''}`} · ${binding.value?.path ?? ''}`
  })
  gitPulling.value = true
  try {
    const r = await api.projects.gitPull(mode, s.id)
    finishSession(s, r.ok)
    if (r.ok) {
      ElMessage.success(mode === 'reset' ? '已重置到远程分支' : '代码已更新到最新')
      // 拉取后重置新提交提示并立即复测
      gitRemoteBehind.value = 0
      gitRemoteAhead.value = 0
      gitBehindNotified = false
      await loadGitInfo()
      void loadState()
      // 直接探测（checkGitRemote 会因 gitPulling 守卫跳过）：拉取完成后立即复测最新落后/领先状态
      void probeGitRemote()
    } else if (r.error !== '已手动中断') {
      ElMessage.error(r.error ?? '拉取失败')
    }
  } finally {
    gitPulling.value = false
  }
}

/** 分支选择弹窗状态与分支列表（local 表示本地已有） */
const branchVisible = ref(false)
const branchLoading = ref(false)
const branchError = ref('')
const branchList = ref<Array<{ name: string; local: boolean }>>([])

/** 打开分支选择弹窗 */
function openBranchDialog(): void {
  branchError.value = ''
  branchVisible.value = true
}

/** 分支列表：本地在前、远程仅列出本地没有的，当前分支置顶 */
async function loadGitBranches(): Promise<void> {
  branchLoading.value = true
  branchError.value = ''
  try {
    // 先刷新当前分支：外部（终端）可能已切换，置顶与“当前”标记要以最新为准（本地读取，很快）
    await loadGitInfo()
    const r = await api.projects.gitBranches()
    if (r.ok && r.data) {
      const cur = gitInfo.value.branch
      const locals = r.data.locals ?? []
      const remoteOnly = (r.data.branches ?? []).filter((b) => !locals.includes(b))
      const merged = [...locals, ...remoteOnly]
      branchList.value = [
        ...merged.filter((b) => b === cur),
        ...merged.filter((b) => b !== cur)
      ].map((name) => ({ name, local: locals.includes(name) }))
      if (r.data.remoteError) branchError.value = `远程分支获取失败：${r.data.remoteError}，仅显示本地分支`
    } else {
      branchError.value = r.error ?? '获取分支列表失败'
    }
  } finally {
    branchLoading.value = false
  }
}

/** 切换确认弹窗：目标分支及其是否本地已有 */
const branchConfirmVisible = ref(false)
const branchConfirmTarget = ref('')
const branchConfirmLocal = ref(false)

/** 选中分支：弹确认框（当前 → 目标流转展示），确认后执行切换 */
function onPickBranch(b: string): void {
  if (b === gitInfo.value.branch) {
    branchVisible.value = false
    return
  }
  branchConfirmTarget.value = b
  branchConfirmLocal.value = branchList.value.some((x) => x.name === b && x.local)
  branchConfirmVisible.value = true
}

/** 确认切换分支：关闭弹窗并走脚本日志会话执行 */
async function confirmBranchSwitch(): Promise<void> {
  const b = branchConfirmTarget.value
  branchConfirmVisible.value = false
  branchVisible.value = false
  await runGitCheckout(b)
}

/** 执行分支切换（本地已有分支直接 checkout，否则先 fetch 再 checkout），日志走脚本日志会话 */
async function runGitCheckout(b: string): Promise<void> {
  if (focusRunning((a) => a.type === 'gitPull' || a.type === 'gitCheckout')) return
  const s = startSession({ type: 'gitCheckout', branch: b }, {
    label: `切换分支 → ${b}`,
    icon: '🌿',
    title: '切换分支',
    sub: branchConfirmLocal.value ? `git checkout ${b}` : `git fetch + checkout ${b}`
  })
  try {
    const r = await api.projects.gitCheckout(b, s.id)
    finishSession(s, r.ok)
    if (r.ok) {
      ElMessage.success(`已切换到分支 ${b}`)
      // 作废在途的远程探测响应（测的是旧分支），并清掉旧分支的落后/领先状态
      // （残留的分叉徽标会误以为新分支也分叉），再按新分支实测
      gitProbeEpoch++
      gitRemoteBehind.value = 0
      gitRemoteAhead.value = 0
      gitBehindNotified = false
      await loadGitInfo()
      void loadState()
      void probeGitRemote()
    } else if (r.error !== '已手动中断') {
      ElMessage.error(r.error ?? '切换分支失败')
    }
  } catch (err) {
    finishSession(s, false)
    ElMessage.error((err as Error).message)
  }
}

/** 解绑确认弹窗状态 */
const unbindVisible = ref(false)

/** 打开解绑确认 */
function onUnbind(): void {
  unbindVisible.value = true
}

/** 确认解绑：清空当前项目绑定并返回列表（项目记录保留） */
async function confirmUnbind(): Promise<void> {
  unbindVisible.value = false
  const r = await api.projects.unbind()
  if (!r.ok) {
    ElMessage.error(r.error ?? '解绑失败')
    return
  }
  ElMessage.success('已解绑，项目仍保留在列表中')
  binding.value = null
  view.value = 'projects'
  await reloadProjects()
}

onMounted(loadState)
</script>

<style scoped>
.pc-page {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

/* ===== Hero ===== */
.pc-hero {
  -webkit-app-region: drag;
  position: relative;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
  padding: 24px 32px;
  border-radius: 18px;
  background: linear-gradient(135deg, #16283c 0%, #1e3fae 62%, #2563eb 100%);
  color: #fff;
  box-shadow: 0 10px 30px rgba(30, 64, 175, 0.25);
}

.pc-deco {
  position: absolute;
  border-radius: 50%;
  border: 1.5px solid rgba(255, 255, 255, 0.1);
  pointer-events: none;
}

.pc-deco-1 {
  width: 300px;
  height: 300px;
  right: -70px;
  top: -160px;
}

.pc-deco-2 {
  width: 190px;
  height: 190px;
  right: 150px;
  bottom: -120px;
  border-color: rgba(255, 255, 255, 0.07);
}

.pc-hero-left {
  position: relative;
  min-width: 0;
}

.pc-hero-name {
  font-size: 22px;
  font-weight: 700;
  letter-spacing: 0.5px;
}

.pc-hero-sub {
  margin-top: 7px;
  font-size: 13px;
  color: rgba(255, 255, 255, 0.75);
}

.pc-hero-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.pc-chip {
  padding: 3px 11px;
  border-radius: 999px;
  font-size: 11.5px;
  color: rgba(255, 255, 255, 0.9);
  background: rgba(255, 255, 255, 0.12);
  border: 1px solid rgba(255, 255, 255, 0.18);
  backdrop-filter: blur(6px);
}

.pc-chip.ok {
  background: rgba(52, 211, 153, 0.28);
}

.pc-chip.idle {
  background: rgba(251, 191, 36, 0.28);
}

.pc-chip.ver {
  background: rgba(167, 139, 250, 0.3);
}

.pc-hero-tools {
  -webkit-app-region: no-drag;
  position: relative;
  flex-shrink: 0;
}

.pc-link {
  padding: 10px 18px;
  border: 1px solid rgba(255, 255, 255, 0.35);
  border-radius: 12px;
  background: rgba(255, 255, 255, 0.12);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  backdrop-filter: blur(8px);
  transition: background 0.2s;
}

.pc-link:hover {
  background: rgba(255, 255, 255, 0.24);
}

/* ===== 项目面板 ===== */
.pc-panel {
  background: #fff;
  border: 1px solid #eef2f7;
  border-radius: 16px;
  padding: 20px 26px 24px;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.05);
}

/* 项目简介 */
.pc-intro {
  display: flex;
  gap: 12px;
  padding: 14px 16px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  border-radius: 12px;
}

.pc-intro-bar {
  width: 4px;
  border-radius: 4px;
  background: linear-gradient(180deg, #60a5fa, #2563eb);
  flex-shrink: 0;
}

.pc-intro-title {
  font-size: 12px;
  font-weight: 700;
  color: #475569;
  letter-spacing: 1px;
  margin-bottom: 4px;
}

.pc-intro-text {
  font-size: 12.5px;
  line-height: 1.8;
  color: #64748b;
}

/* 已绑定 */
.pc-bound {
  margin-top: 18px;
}

.pc-bound-head {
  display: flex;
  align-items: center;
  gap: 16px;
  /* 标题列与 git 操作栏按基础宽度放不下时整体换行（操作栏掉到下一行靠右），
     避免标题列被压缩到比路径药丸还窄、药丸溢出盖到分支徽标上 */
  flex-wrap: wrap;
}

/* git 管理操作区（检测到仓库才渲染）：当前分支徽标 + 最后提交 + 新提交提示 + 切换分支 / 拉取代码。
 * 元素增多后整体较宽：允许收缩并在窄窗口换行（靠右对齐），避免把左侧标题列挤到 0 宽导致文字重叠 */
.pc-git-ops {
  margin-left: auto;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
  row-gap: 6px;
  flex-shrink: 1;
}

/* ===== git 信息区：渐变描边药丸 + 图标圆徽 + 精致按钮（分支 / 最后提交 / 新提交 / 操作） ===== */
/* 分支：翠绿渐变描边 + 圆形图标徽 + 粗体等宽分支名 */
.pc-git-branch {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 32px;
  padding: 0 12px 0 4px;
  border-radius: 10px;
  background:
    linear-gradient(180deg, #ffffff 0%, #f4fdf7 100%) padding-box,
    linear-gradient(135deg, #86efac 0%, #34d399 55%, #10b981 100%) border-box;
  border: 1px solid transparent;
  box-shadow: 0 1px 4px rgba(16, 185, 129, 0.14), inset 0 1px 0 rgba(255, 255, 255, 0.9);
  color: #15803d;
  font-size: 12px;
  font-weight: 700;
  max-width: 220px;
  white-space: nowrap;
  transition: box-shadow 0.18s ease, transform 0.18s ease;
}

.pc-git-branch:hover {
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(16, 185, 129, 0.22), inset 0 1px 0 rgba(255, 255, 255, 0.9);
}

/* 分支图标圆徽：翠绿渐变托白色分支图形 */
.pc-git-bico {
  width: 24px;
  height: 24px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 8px;
  background: linear-gradient(135deg, #34d399 0%, #059669 100%);
  color: #fff;
  box-shadow: 0 1px 4px rgba(5, 150, 105, 0.32), inset 0 1px 0 rgba(255, 255, 255, 0.3);
  flex-shrink: 0;
}

.pc-git-bico svg {
  width: 13px;
  height: 13px;
}

.pc-git-branch .mono-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 最后一次提交：靛蓝渐变描边 + 时钟图标 + 渐变 sha */
.pc-git-last {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 12px;
  border-radius: 10px;
  background:
    linear-gradient(180deg, #ffffff 0%, #f7faff 100%) padding-box,
    linear-gradient(135deg, #a5c8fc 0%, #818cf8 50%, #6366f1 100%) border-box;
  border: 1px solid transparent;
  box-shadow: 0 1px 4px rgba(99, 102, 241, 0.13), inset 0 1px 0 rgba(255, 255, 255, 0.9);
  color: #64748b;
  font-size: 12px;
  white-space: nowrap;
  transition: box-shadow 0.18s ease, transform 0.18s ease;
}

.pc-git-last:hover {
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(99, 102, 241, 0.2), inset 0 1px 0 rgba(255, 255, 255, 0.9);
}

.pc-git-lico {
  width: 13px;
  height: 13px;
  color: #6366f1;
  flex-shrink: 0;
}

.pc-git-last .mono-text {
  font-weight: 800;
  background: linear-gradient(135deg, #4338ca, #6366f1);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
  letter-spacing: 0.3px;
}

.pc-git-last em {
  font-style: normal;
  color: #c7d2fe;
}

/* 远程新提交提示：琥珀渐变描边 + 呼吸圆点 + 辉光 */
.pc-git-behind {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 32px;
  padding: 0 13px;
  border-radius: 10px;
  background:
    linear-gradient(180deg, #fffdf5 0%, #fff8e6 100%) padding-box,
    linear-gradient(135deg, #fcd34d 0%, #f59e0b 55%, #d97706 100%) border-box;
  border: 1px solid transparent;
  box-shadow: 0 2px 8px rgba(217, 119, 6, 0.2), inset 0 1px 0 rgba(255, 255, 255, 0.9);
  color: #b45309;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}

.pc-git-behind i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: linear-gradient(135deg, #fbbf24, #d97706);
  box-shadow: 0 0 0 3px rgba(245, 158, 11, 0.18);
  animation: pc-live-pulse 1.6s ease infinite;
}

.pc-git-btn {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 32px;
  padding: 0 13px;
  border-radius: 10px;
  border: 1px solid #dbe4f0;
  background: #fff;
  color: #475569;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  white-space: nowrap;
  box-shadow: 0 1px 3px rgba(31, 45, 61, 0.05);
  transition: all 0.16s ease;
}

.pc-git-btn:hover:not(:disabled) {
  border-color: #a5c3f5;
  color: #2563eb;
  background: #f5f9ff;
  transform: translateY(-1px);
  box-shadow: 0 3px 8px rgba(37, 99, 235, 0.12);
}

.pc-git-btn.primary {
  background: linear-gradient(135deg, #60a5fa 0%, #2563eb 100%);
  border-color: transparent;
  color: #fff;
  box-shadow: 0 2px 8px rgba(37, 99, 235, 0.32), inset 0 1px 0 rgba(255, 255, 255, 0.28);
}

.pc-git-btn.primary:hover:not(:disabled) {
  filter: brightness(1.06);
  transform: translateY(-1px);
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.4), inset 0 1px 0 rgba(255, 255, 255, 0.28);
}

.pc-git-btn:disabled {
  opacity: 0.55;
  cursor: not-allowed;
}

/* 切换分支弹窗 */
.pbr-list {
  max-height: 320px;
  overflow-y: auto;
  padding: 6px;
}

.pbr-item {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 9px 10px;
  border-radius: 8px;
  cursor: pointer;
  font-size: 13px;
  color: #334155;
}

.pbr-item svg {
  width: 14px;
  height: 14px;
  color: #94a3b8;
  flex-shrink: 0;
}

.pbr-item:hover {
  background: #f1f5f9;
}

.pbr-item.current {
  background: #f0fdf4;
  color: #15803d;
}

.pbr-item.current svg {
  color: #15803d;
}

.pbr-cur {
  margin-left: auto;
  font-size: 11px;
  padding: 1px 8px;
  border-radius: 999px;
  background: #dcfce7;
  color: #15803d;
}

.pbr-tag {
  flex-shrink: 0;
  font-size: 11px;
  padding: 1px 7px;
  border-radius: 999px;
}

.pbr-tag.local {
  background: #eff6ff;
  color: #2563eb;
}

.pbr-tag.remote {
  background: #f1f5f9;
  color: #64748b;
}

.pbr-arrow {
  margin-left: auto;
}

.pbr-loading,
.pbr-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  padding: 28px 0;
  color: #94a3b8;
  font-size: 13px;
}

/* 确认切换分支弹窗 */
.pbc-header .pcd-header-icon {
  color: #fff;
}

.pbc-header .pcd-header-icon svg {
  width: 24px;
  height: 24px;
}

.pbc-body {
  padding: 18px 24px;
}

.pbc-flow {
  display: flex;
  align-items: stretch;
  gap: 10px;
  padding: 14px;
  border-radius: 12px;
  background: linear-gradient(180deg, #f8fafc, #f1f5f9);
  border: 1px solid #eef2f7;
}

.pbc-chip {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 11px 8px;
  border-radius: 10px;
}

.pbc-chip.from {
  background: #fff;
  border: 1px dashed #94a3b8;
  animation: pbc-in-left 0.35s ease both;
}

.pbc-chip.to {
  background: linear-gradient(135deg, #eff6ff, #dbeafe);
  border: 1px solid #bfdbfe;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.1);
  animation: pbc-in-right 0.35s ease 0.08s both;
}

.pbc-tag {
  font-size: 10.5px;
  font-weight: 700;
  letter-spacing: 1px;
  padding: 2px 10px;
  border-radius: 999px;
  white-space: nowrap;
}

.pbc-chip.from .pbc-tag {
  background: #f1f5f9;
  color: #64748b;
}

.pbc-chip.to .pbc-tag {
  background: #2563eb;
  color: #fff;
}

.pbc-name {
  max-width: 100%;
  font-size: 13px;
  font-weight: 600;
  color: #1e293b;
  word-break: break-all;
  text-align: center;
  line-height: 1.35;
}

.pbc-arrow {
  align-self: center;
  width: 24px;
  height: 24px;
  color: #2563eb;
  flex-shrink: 0;
  animation: pbc-arrow-move 1.3s ease-in-out infinite;
}

.pbc-steps {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 13px;
  animation: pbc-in-up 0.3s ease 0.1s both;
}

.pbc-step {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: #475569;
  white-space: nowrap;
}

.pbc-dot {
  width: 18px;
  height: 18px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #eff6ff;
  border: 1px solid #bfdbfe;
  color: #2563eb;
  font-size: 11px;
  font-weight: 700;
  flex-shrink: 0;
}

.pbc-line {
  flex: 1;
  min-width: 8px;
  height: 1px;
  background: #e2e8f0;
}

.pbc-note {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-top: 13px;
  padding: 9px 12px;
  border-radius: 9px;
  background: #fffbeb;
  border: 1px solid #fde68a;
  color: #92400e;
  font-size: 12px;
  line-height: 1.55;
  animation: pbc-in-up 0.3s ease 0.18s both;
}

.pbc-note svg {
  width: 14px;
  height: 14px;
  flex-shrink: 0;
  margin-top: 2px;
}

.pbc-confirm-ico {
  width: 14px;
  height: 14px;
}

@keyframes pbc-arrow-move {
  0%, 100% { transform: translateX(-2.5px); opacity: 0.65; }
  50% { transform: translateX(2.5px); opacity: 1; }
}

/* 分叉提示（状态栏，红色系区别于普通“远程有新提交”） */
.pc-git-diverge {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 32px;
  padding: 0 13px;
  border-radius: 10px;
  background:
    linear-gradient(180deg, #fff5f6 0%, #ffeced 100%) padding-box,
    linear-gradient(135deg, #fda4af 0%, #f43f5e 55%, #be123c 100%) border-box;
  border: 1px solid transparent;
  box-shadow: 0 2px 8px rgba(190, 18, 60, 0.2), inset 0 1px 0 rgba(255, 255, 255, 0.9);
  color: #be123c;
  font-size: 12px;
  font-weight: 700;
  white-space: nowrap;
}

.pc-git-diverge i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: linear-gradient(135deg, #fb7185, #be123c);
}

/* 分叉处理弹窗 */
.pvd-stat {
  display: flex;
  align-items: stretch;
  gap: 10px;
  padding: 14px;
  border-radius: 12px;
  background: linear-gradient(180deg, #f8fafc, #f1f5f9);
  border: 1px solid #eef2f7;
}

.pvd-side {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 7px;
  padding: 12px 8px;
  border-radius: 10px;
}

.pvd-side.local {
  background: #fff;
  border: 1px dashed #94a3b8;
}

.pvd-side.remote {
  background: linear-gradient(135deg, #fff1f2, #ffe4e6);
  border: 1px solid #fecdd3;
}

.pvd-num {
  font-size: 22px;
  font-weight: 800;
  color: #1e293b;
  line-height: 1;
}

.pvd-side.remote .pvd-num {
  color: #be123c;
}

.pvd-label {
  font-size: 11.5px;
  color: #64748b;
}

.pvd-vs {
  align-self: center;
  width: 20px;
  height: 20px;
  color: #94a3b8;
  flex-shrink: 0;
}

.pvd-opts {
  display: flex;
  flex-direction: column;
  gap: 9px;
  margin-top: 12px;
}

.pvd-opt {
  display: flex;
  gap: 10px;
  padding: 11px 12px;
  border-radius: 10px;
  border: 1px solid #e2e8f0;
  background: #fff;
  cursor: pointer;
  transition: border-color 0.15s, box-shadow 0.15s;
}

.pvd-opt:hover {
  border-color: #93c5fd;
}

.pvd-opt.active {
  border-color: #2563eb;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.12);
}

.pvd-opt.danger:hover {
  border-color: #fda4af;
}

.pvd-opt.danger.active {
  border-color: #e11d48;
  box-shadow: 0 0 0 3px rgba(225, 29, 72, 0.12);
}

.pvd-radio {
  position: relative;
  width: 16px;
  height: 16px;
  margin-top: 2px;
  border-radius: 50%;
  border: 2px solid #cbd5e1;
  flex-shrink: 0;
  transition: border-color 0.15s;
}

.pvd-opt.active .pvd-radio {
  border-color: #2563eb;
}

.pvd-opt.active .pvd-radio::after {
  content: '';
  position: absolute;
  inset: 3px;
  border-radius: 50%;
  background: #2563eb;
}

.pvd-opt.danger.active .pvd-radio {
  border-color: #e11d48;
}

.pvd-opt.danger.active .pvd-radio::after {
  background: #e11d48;
}

.pvd-opt-main {
  flex: 1;
  min-width: 0;
}

.pvd-opt-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 700;
  color: #1e293b;
}

.pvd-opt.danger .pvd-opt-title {
  color: #be123c;
}

.pvd-opt-title em {
  font-style: normal;
  font-size: 10.5px;
  padding: 1px 7px;
  border-radius: 999px;
  background: #dbeafe;
  color: #2563eb;
}

.pvd-opt.danger .pvd-opt-title em {
  background: #ffe4e6;
  color: #be123c;
}

.pvd-opt-desc {
  margin-top: 3px;
  font-size: 12px;
  color: #64748b;
  line-height: 1.5;
}

@keyframes pbc-in-left {
  from { opacity: 0; transform: translateX(-10px); }
  to { opacity: 1; transform: none; }
}

@keyframes pbc-in-right {
  from { opacity: 0; transform: translateX(10px); }
  to { opacity: 1; transform: none; }
}

@keyframes pbc-in-up {
  from { opacity: 0; transform: translateY(6px); }
  to { opacity: 1; transform: none; }
}

.pc-proj-ico {
  width: 56px;
  height: 56px;
  border-radius: 16px;
  background: linear-gradient(135deg, #16283c, #2563eb);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 27px;
  flex-shrink: 0;
  box-shadow: 0 8px 20px rgba(37, 99, 235, 0.3);
}

.pc-bound-title {
  min-width: 0;
  /* 基础宽度 240px：先保住项目名/路径的空间，超出部分再分配；空间不足时与右侧
     git 操作栏按比例压缩（操作栏可换行），避免标题列被挤到 0 宽导致文字重叠 */
  flex: 1 1 240px;
}

.pc-proj-name {
  display: flex;
  align-items: center;
  gap: 10px;
  font-size: 19px;
  font-weight: 700;
  color: #0f1e30;
}

.pc-ver-pill {
  padding: 2px 11px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  color: #059669;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
}

/* 远程服务器标签 */
.pc-path-row {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  flex-wrap: wrap;
}

.pc-remote-badge {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 12px;
  border-radius: 9px;
  font-size: 11.5px;
  font-weight: 600;
  color: #334155;
  background: linear-gradient(135deg, #f1f5f9, #e2e8f0);
  border: 1px solid #cbd5e1;
  cursor: default;
}

.pc-remote-ico {
  width: 13px;
  height: 13px;
  color: #64748b;
}

.pc-remote-badge em {
  font-style: normal;
  font-size: 10.5px;
  color: #8a94a6;
  margin-left: 2px;
}

.pc-path {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-top: 8px;
  padding: 6px 12px;
  border-radius: 9px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  font-size: 12px;
  color: #475569;
  cursor: pointer;
  max-width: 100%;
  /* 释放 flex 项的自动最小宽度：否则 min-content 大于 max-width:100% 时药丸
     会溢出标题列、盖到右侧 git 徽标，配合内部 ellipsis 收缩截断 */
  min-width: 0;
  transition: border-color 0.15s, background 0.15s;
}

.pc-path:hover {
  background: #eff6ff;
  border-color: #93c5fd;
}

.pc-path .mono-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pc-path-copy {
  color: #2563eb;
  font-size: 11px;
  flex-shrink: 0;
}

/* 绑定信息统计卡 */
.pc-stats {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 14px;
  margin-top: 18px;
}

.pc-stat {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 16px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  border-radius: 12px;
  min-width: 0;
}

.pc-stat-ico {
  width: 42px;
  height: 42px;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 19px;
  flex-shrink: 0;
}

.pc-stat-value {
  font-size: 14px;
  font-weight: 700;
  color: #1f2d3d;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pc-stat-label {
  margin-top: 2px;
  font-size: 11px;
  color: #8a94a6;
}

/* ===== 应用服务（单体/微服务）面板 ===== */
/* 头部徽标：靛蓝渐变，与基础服务蓝色徽标区分 */
.pas-badge {
  background: linear-gradient(135deg, #818cf8, #4338ca) !important;
  box-shadow:
    0 6px 16px rgba(67, 56, 202, 0.28),
    inset 0 1px 0 rgba(255, 255, 255, 0.32) !important;
}

/* Tab 切换栏：大号分段控件，带运行计数 */
.pas-tabs {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
  padding: 4px;
  margin-bottom: 14px;
  background: #eef1f8;
  border: 1px solid #e4e9f4;
  border-radius: 13px;
}

.pas-tab {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 36px;
  padding: 0 18px;
  border: none;
  border-radius: 10px;
  background: transparent;
  color: #64748b;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  transition: all 0.18s ease;
}

.pas-tab em {
  font-style: normal;
  font-size: 10.5px;
  font-weight: 700;
  padding: 1px 8px;
  border-radius: 999px;
  background: rgba(100, 116, 139, 0.12);
  color: #64748b;
  transition: all 0.18s ease;
}

.pas-tab:hover {
  color: #1f2d3d;
}

.pas-tab.active {
  background: #fff;
  color: #1e1b4b;
  box-shadow: 0 2px 8px rgba(30, 27, 75, 0.12);
}

.pas-tab.active em {
  background: linear-gradient(135deg, #818cf8, #4f46e5);
  color: #fff;
}

.pas-tabs-hint {
  margin-left: auto;
  font-size: 10.5px;
  color: #98a3b8;
  white-space: nowrap;
}

/* 「接口不停机更新」开关（单体/微服务各一）：药丸滑块，开启绿色 */
.hotswap-toggle {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 6px 13px;
  border: 1px solid #dbe4f0;
  border-radius: 999px;
  background: #fff;
  color: #64748b;
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition: all 0.18s ease;
}

.hotswap-toggle .hotswap-dot {
  width: 14px;
  height: 14px;
  border-radius: 50%;
  background: #cbd5e1;
  box-shadow: inset 0 1px 2px rgba(15, 23, 42, 0.18);
  transition: all 0.18s ease;
}

.hotswap-toggle.on {
  border-color: #a7f3d0;
  background: #ecfdf5;
  color: #059669;
}

.hotswap-toggle.on .hotswap-dot {
  background: linear-gradient(135deg, #34d399, #059669);
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.16);
}

.hotswap-toggle:hover {
  border-color: #93c5fd;
}

/* 部署栏（单体/微服务 Tab 均展示，按钮随变体切换）—— 提示语居左，按钮组靠右（与上方仪表卡保持间距） */
.pas-deploy {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin-top: 14px;
  margin-bottom: 12px;
}

.pas-deploy .pc-btn:first-of-type {
  margin-left: auto;
}

/* 全链路日志行：服务列表下方靠右 */
.pas-trace-row {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px dashed #e4eaf3;
}

.pas-trace-hint {
  font-size: 11px;
  color: #98a3b8;
}

.pas-deploy-hint {
  font-size: 10.5px;
  color: #98a3b8;
  white-space: nowrap;
}

/* 环境准备卡片：图标 + 标题/描述 + 右侧操作（位于基础服务之前） */
/* ===== 环境准备：头部（渐变图标 + 进度条）+ 初始化清单瓦片 + 快捷工具 ===== */
.pc-prep {
  margin-top: 18px;
  padding: 18px 20px 15px;
  background: linear-gradient(180deg, #fbfdff 0%, #fff 55%);
  border: 1px solid #e4ecf6;
  border-radius: 18px;
  box-shadow: 0 2px 10px rgba(15, 30, 48, 0.04);
}

.pc-prep-head {
  display: flex;
  align-items: center;
  gap: 14px;
}

.pc-prep-icon {
  width: 46px;
  height: 46px;
  flex-shrink: 0;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: linear-gradient(135deg, #818cf8, #4f46e5);
  box-shadow:
    0 6px 16px rgba(79, 70, 229, 0.24),
    inset 0 1px 0 rgba(255, 255, 255, 0.25);
}

.pc-prep-icon svg {
  width: 21px;
  height: 21px;
}

.pc-prep-text {
  flex: 1;
  min-width: 200px;
}

.pc-prep-title {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  font-size: 15.5px;
  font-weight: 800;
  color: #0f1e30;
}

/* 完成度进度：迷你渐变进度条 + n/n 计数 */
.pc-prep-prog {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 3px 11px 3px 5px;
  border-radius: 999px;
  background: #f1f5f9;
  border: 1px solid #e2e8f0;
}

.pc-prep-prog-bar {
  width: 76px;
  height: 6px;
  border-radius: 4px;
  background: #e2e8f0;
  overflow: hidden;
}

.pc-prep-prog-bar i {
  display: block;
  height: 100%;
  border-radius: 4px;
  background: linear-gradient(90deg, #60a5fa, #2563eb);
  transition: width 0.4s ease;
}

.pc-prep-prog.ok .pc-prep-prog-bar i {
  background: linear-gradient(90deg, #34d399, #059669);
}

.pc-prep-prog-text {
  font-size: 11px;
  font-weight: 700;
  color: #64748b;
}

.pc-prep-prog.ok .pc-prep-prog-text {
  color: #059669;
}

.pc-prep-ok {
  font-size: 10.5px;
  font-weight: 700;
  color: #059669;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  padding: 2px 9px;
  border-radius: 999px;
}

.pc-prep-desc {
  margin-top: 3px;
  font-size: 12px;
  color: #8a94a6;
}

/* 初始化清单瓦片 */
.pci-grid {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(215px, 1fr));
  gap: 10px;
  margin-top: 14px;
}

.pci-tile {
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 11px 13px;
  border-radius: 13px;
  border: 1px solid #dbe4f0;
  background: #fff;
  cursor: pointer;
  text-align: left;
  font-family: inherit;
  transition: all 0.18s ease;
}

.pci-tile.todo {
  background: linear-gradient(135deg, #f5f9ff, #ffffff 70%);
  border-color: #c7dbfb;
}

.pci-tile.todo:hover {
  transform: translateY(-2px);
  border-color: #93c5fd;
  box-shadow: 0 8px 18px rgba(37, 99, 235, 0.14);
}

.pci-tile.done {
  cursor: default;
  background: linear-gradient(135deg, #f0fdf6, #f7fef9 70%);
  border-color: #bbf0cf;
}

/* 已完成但仍可点开清单的瓦片（初始化镜像）：恢复指针与悬浮反馈 */
.pci-tile.done.reopen {
  cursor: pointer;
}

.pci-tile.done.reopen:hover {
  transform: translateY(-2px);
  border-color: #6ee7b7;
  box-shadow: 0 8px 18px rgba(5, 150, 105, 0.14);
}

.pci-ico {
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  background: #eef4ff;
  border: 1px solid #dde9fc;
}

.pci-tile.done .pci-ico {
  background: #ecfdf5;
  border-color: #d1fae5;
}

.pci-main {
  min-width: 0;
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.pci-name {
  font-size: 13px;
  font-weight: 700;
  color: #1f2d3d;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pci-sub {
  font-size: 11px;
  color: #8a94a6;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pci-tile.done .pci-sub {
  color: #059669;
}

.pci-state {
  flex-shrink: 0;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
}

.pci-state svg {
  width: 12px;
  height: 12px;
}

.pci-tile.todo .pci-state {
  background: linear-gradient(135deg, #3b82f6, #2563eb);
  color: #fff;
  box-shadow: 0 2px 6px rgba(37, 99, 235, 0.32);
}

.pci-tile.done .pci-state {
  background: linear-gradient(135deg, #34d399, #059669);
  color: #fff;
  box-shadow: 0 2px 6px rgba(16, 185, 129, 0.32);
}

/* 快捷工具行：整体靠右 */
.pc-prep-tools {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: 14px;
  padding-top: 13px;
  border-top: 1px dashed #e8eef7;
}

.pc-prep-tools-label {
  font-size: 11.5px;
  font-weight: 700;
  color: #94a3b8;
  letter-spacing: 0.5px;
}

.pc-prep-tools-row {
  display: flex;
  align-items: center;
  gap: 9px;
  flex-wrap: wrap;
}

.pc-prep-tool {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 32px;
  padding: 0 14px;
  border-radius: 10px;
  border: 1px solid #dbe4f0;
  background: #fff;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  cursor: pointer;
  transition: all 0.16s ease;
}

.pc-prep-tool:hover {
  transform: translateY(-1px);
  border-color: #93c5fd;
  color: #2563eb;
  background: #f0f7ff;
  box-shadow: 0 4px 10px rgba(37, 99, 235, 0.12);
}

.pc-ops {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 18px;
  padding-top: 16px;
  border-top: 1px dashed #eef2f7;
}

.pc-btn {
  padding: 10px 20px;
  border-radius: 11px;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.18s ease;
  border: 1px solid transparent;
}

.pc-btn.primary {
  background: linear-gradient(135deg, #2563eb, #1e3fae);
  color: #fff;
  box-shadow: 0 4px 14px rgba(37, 99, 235, 0.35);
}

.pc-btn.primary:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 18px rgba(37, 99, 235, 0.45);
}

.pc-btn.success {
  background: linear-gradient(135deg, #34d399, #059669);
  color: #fff;
  box-shadow: 0 4px 14px rgba(5, 150, 105, 0.3);
}

.pc-btn.success:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 18px rgba(5, 150, 105, 0.4);
}

/* 按需编译启动：紫色渐变（区别于绿色后台 / 蓝色全量） */
/* 全链路日志：青色渐变（与弹窗头部同色系） */
.pc-btn.cyan {
  background: linear-gradient(135deg, #22d3ee, #0891b2);
  color: #fff;
  box-shadow: 0 4px 14px rgba(8, 145, 178, 0.32);
}

.pc-btn.cyan:hover {
  transform: translateY(-1px);
  filter: brightness(1.05);
  box-shadow: 0 6px 18px rgba(8, 145, 178, 0.42);
}

.pc-btn.violet {
  background: linear-gradient(135deg, #a78bfa, #7c3aed);
  color: #fff;
  box-shadow: 0 4px 14px rgba(124, 58, 237, 0.32);
}

.pc-btn.violet:hover {
  transform: translateY(-1px);
  filter: brightness(1.05);
  box-shadow: 0 6px 18px rgba(124, 58, 237, 0.42);
}

.pc-btn.danger {
  background: linear-gradient(135deg, #f87171, #dc2626);
  color: #fff;
  box-shadow: 0 4px 14px rgba(220, 38, 38, 0.3);
}

.pc-btn.danger:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 18px rgba(220, 38, 38, 0.4);
}

.pc-btn.done {
  background: #f1f5f9;
  color: #64748b;
  cursor: default;
}

.pc-btn:disabled {
  opacity: 0.8;
}

.pc-btn.plain {
  background: #fff;
  border-color: #bfdbfe;
  color: #2563eb;
}

.pc-btn.plain:hover {
  background: #eff6ff;
  border-color: #93c5fd;
}

.pc-btn.danger-ghost {
  background: #fff;
  border-color: #fecaca;
  color: #dc2626;
}

.pc-btn.danger-ghost:hover {
  background: #fef2f2;
  border-color: #fca5a5;
}

/* 基础服务 */
/* ===== 基础服务：纯白监控面板（白色统计卡 + 品牌服务卡片网格） ===== */
.pc-compose {
  position: relative;
  margin-top: 20px;
  padding: 22px;
  border-radius: 20px;
  border: 1px solid #e6ecf4;
  background: linear-gradient(180deg, #fcfdff 0%, #f6f8fb 100%);
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.04);
}

.pc-compose-head {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px 16px;
  padding: 2px 2px 18px;
}

.pc-compose-title {
  display: flex;
  align-items: center;
  gap: 13px;
  min-width: 0;
}

.pc-compose-badge {
  width: 46px;
  height: 46px;
  flex-shrink: 0;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  background: linear-gradient(135deg, #3b82f6, #1d4ed8);
  box-shadow:
    0 6px 16px rgba(37, 99, 235, 0.28),
    inset 0 1px 0 rgba(255, 255, 255, 0.32);
}

.pc-compose-badge svg {
  width: 21px;
  height: 21px;
}

.pc-compose-heading {
  min-width: 0;
}

.pc-compose-name {
  display: flex;
  align-items: center;
  gap: 9px;
  /* 窗口较窄时徽章折到名称下方，避免把操作按钮挤换行 */
  flex-wrap: wrap;
  row-gap: 6px;
  font-size: 16px;
  font-weight: 800;
  color: #0f1e30;
  letter-spacing: -0.2px;
  white-space: nowrap;
}

.pc-compose-sub {
  padding: 2px 8px;
  border-radius: 7px;
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.3px;
  color: #64748b;
  background: #f1f5f9;
  border: 1px solid #e2e8f0;
}

.pc-compose-desc {
  margin-top: 4px;
  font-size: 11.5px;
  color: #8a94a6;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* 运行计数胶囊（带呼吸圆点） */
.pc-compose-live {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 600;
  color: #059669;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  white-space: nowrap;
}

/* 编排取值徽章（环境/灰度）：渐变描边药丸 + 图标圆徽 + 双色标签 + 渐变取值 */
.pc-env-pill {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  padding: 4px 15px 4px 5px;
  border-radius: 999px;
  /* 渐变描边：白底 padding-box + 渐变 border-box */
  background:
    linear-gradient(180deg, #ffffff 0%, #f7faff 100%) padding-box,
    linear-gradient(135deg, #a5c8fc 0%, #818cf8 45%, #7dd3fc 100%) border-box;
  border: 1px solid transparent;
  box-shadow:
    0 2px 10px rgba(99, 102, 241, 0.16),
    0 1px 2px rgba(30, 58, 138, 0.06),
    inset 0 1px 0 rgba(255, 255, 255, 0.95);
  white-space: nowrap;
  overflow: hidden;
  transition: box-shadow 0.2s ease, transform 0.2s ease;
}

/* 悬浮：上浮 + 光晕加深 + 一道光泽从左扫过 */
.pc-env-pill:hover {
  transform: translateY(-1.5px);
  box-shadow:
    0 6px 18px rgba(99, 102, 241, 0.28),
    0 2px 4px rgba(30, 58, 138, 0.08),
    inset 0 1px 0 rgba(255, 255, 255, 0.95);
}

.pc-env-pill::after {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: inherit;
  background: linear-gradient(105deg, transparent 38%, rgba(255, 255, 255, 0.6) 50%, transparent 62%);
  transform: translateX(-130%);
  transition: transform 0.65s ease;
  pointer-events: none;
}

.pc-env-pill:hover::after {
  transform: translateX(130%);
}

/* 左端图标圆徽：靛蓝渐变 + 内高光 */
.pc-env-ico {
  width: 23px;
  height: 23px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: linear-gradient(135deg, #818cf8 0%, #2563eb 100%);
  color: #fff;
  box-shadow:
    0 2px 6px rgba(37, 99, 235, 0.38),
    inset 0 1px 0 rgba(255, 255, 255, 0.35);
}

.pc-env-ico svg {
  width: 12px;
  height: 12px;
}

.pc-env-seg {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

/* 小标签：环境=蓝 / 灰度=紫罗兰，渐变胶囊白字 */
.pc-env-tag {
  padding: 1.5px 8px;
  border-radius: 999px;
  font-size: 10px;
  font-style: normal;
  font-weight: 700;
  letter-spacing: 1px;
  color: #fff;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.28);
}

.pc-env-tag.env {
  background: linear-gradient(135deg, #60a5fa, #2563eb);
}

.pc-env-tag.gray {
  background: linear-gradient(135deg, #a78bfa, #7c3aed);
}

/* 取值：等宽加粗 + 深蓝渐变文字；未取到（—）置灰 */
.pc-env-seg b {
  font-size: 12.5px;
  font-weight: 800;
  background: linear-gradient(135deg, #1e40af, #3b82f6);
  -webkit-background-clip: text;
  background-clip: text;
  color: transparent;
}

.pc-env-seg b.none {
  background: none;
  color: #94a3b8;
  font-weight: 500;
}

/* 段间细分隔线 */
.pc-env-div {
  width: 1px;
  height: 14px;
  background: linear-gradient(180deg, transparent, #c7d6f5, transparent);
}

.pc-compose-live i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #10b981;
  animation: pc-live-pulse 1.8s ease infinite;
}

.pc-compose-live.idle {
  color: #64748b;
  background: #f1f5f9;
  border-color: #e2e8f0;
}

.pc-compose-live.idle i {
  background: #94a3b8;
  animation: none;
}

.pc-compose-head-ops {
  display: flex;
  align-items: center;
  gap: 9px;
  flex-shrink: 0;
  /* 标题行过宽触发换行时仍贴最右（space-between 对换行后的行首元素失效） */
  margin-left: auto;
}

/* 应用服务操作组：纵向两行——编排取值徽章（环境/灰度）在上、按钮行在下，整体贴最右 */
.pas-ops {
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
}

.pc-compose-head-btns {
  display: flex;
  align-items: center;
  gap: 9px;
}

/* 全部关闭：上方 42px 为悬置的重建按钮预留空间，行高不变；容器宽度只由全部关闭决定 */
.svc-stop-stack {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  padding-top: 42px;
}

/* 重建按钮悬于操作行顶部、靠最右（右缘与收展按钮对齐），向左伸展；
   绝对定位的收缩适应宽度会被钳制在容器宽内，显式按内容取宽 + 禁止换行 */
.basics-ops-row .svc-all-btn.rebuild {
  position: absolute;
  top: 0;
  right: 0;
  width: max-content;
  white-space: nowrap;
}

/* 基础服务操作行：定位锚点 + 底对齐——全部关闭仍与 全部启动/全部重启 同一水平线，重建按钮悬于其上 */
.basics-ops-row {
  position: relative;
  align-items: flex-end;
}

/* 全量启停：翠绿渐变主按钮与浅红描边幽灵变体 */
.svc-all-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 36px;
  padding: 0 16px;
  border: none;
  border-radius: 11px;
  background: linear-gradient(135deg, #34d399, #059669);
  color: #fff;
  font-size: 12.5px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 4px 14px rgba(16, 185, 129, 0.3), inset 0 1px 0 rgba(255, 255, 255, 0.25);
  transition: filter 0.15s ease, transform 0.12s ease, box-shadow 0.15s ease;
}

.svc-all-btn svg {
  width: 12px;
  height: 12px;
  fill: currentColor;
}

.svc-all-btn:hover {
  filter: brightness(1.05);
  box-shadow: 0 6px 18px rgba(16, 185, 129, 0.4), inset 0 1px 0 rgba(255, 255, 255, 0.25);
}

.svc-all-btn:active {
  filter: brightness(0.96);
  transform: scale(0.98);
}

.svc-all-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
  transform: none;
  filter: none;
  box-shadow: none;
}

.svc-all-btn.stop {
  background: #fef2f2;
  color: #dc2626;
  box-shadow: inset 0 0 0 1px rgba(220, 38, 38, 0.25);
}

.svc-all-btn.stop:hover {
  background: #fee2e2;
  filter: none;
}

/* 全部重启：琥珀渐变，与启动（绿）/关闭（红）区分 */
.svc-all-btn.restart {
  background: linear-gradient(135deg, #fbbf24, #d97706);
  box-shadow: 0 4px 14px rgba(217, 119, 6, 0.3), inset 0 1px 0 rgba(255, 255, 255, 0.25);
}

.svc-all-btn.restart:hover {
  box-shadow: 0 6px 18px rgba(217, 119, 6, 0.4), inset 0 1px 0 rgba(255, 255, 255, 0.25);
}

/* 重建自研服务：极光蓝紫渐变 + 顶部高光 + 悬停光泽扫过（构建类主操作，与启停按钮区分）；
   文字较长，按钮做长：内距 / 图文间距 / 字距均明显放宽，避免拥挤 */
.svc-all-btn.rebuild {
  position: relative;
  overflow: hidden;
  padding: 0 28px;
  gap: 10px;
  letter-spacing: 0.4px;
  background:
    radial-gradient(130% 150% at 18% 0%, rgba(255, 255, 255, 0.25) 0%, rgba(255, 255, 255, 0) 46%),
    linear-gradient(135deg, #6f8dff 0%, #5b5ef2 46%, #8147f0 100%);
  box-shadow:
    0 4px 14px rgba(91, 94, 242, 0.34),
    0 1px 3px rgba(49, 46, 129, 0.28),
    inset 0 1px 0 rgba(255, 255, 255, 0.28),
    inset 0 0 0 1px rgba(255, 255, 255, 0.08);
}

/* 悬停光泽：斜切高光条自左向右扫过一次（不遮挡点击） */
.svc-all-btn.rebuild::after {
  content: '';
  position: absolute;
  top: 0;
  bottom: 0;
  left: -55%;
  width: 38%;
  background: linear-gradient(105deg, rgba(255, 255, 255, 0) 0%, rgba(255, 255, 255, 0.42) 50%, rgba(255, 255, 255, 0) 100%);
  transform: skewX(-18deg);
  transition: left 0.6s cubic-bezier(0.22, 0.61, 0.36, 1);
  pointer-events: none;
}

.svc-all-btn.rebuild:hover {
  transform: translateY(-1px);
  box-shadow:
    0 8px 22px rgba(91, 94, 242, 0.46),
    0 2px 6px rgba(49, 46, 129, 0.3),
    inset 0 1px 0 rgba(255, 255, 255, 0.3),
    inset 0 0 0 1px rgba(255, 255, 255, 0.1);
}

.svc-all-btn.rebuild:hover::after {
  left: 118%;
}

/* 图标：悬停轻微回弹摆动（挥动扳手的意象） */
.svc-all-btn.rebuild svg {
  width: 13px;
  height: 13px;
  transition: transform 0.35s cubic-bezier(0.34, 1.56, 0.64, 1);
}

.svc-all-btn.rebuild:hover svg {
  transform: rotate(-24deg);
}

.svc-all-btn.rebuild:active {
  transform: translateY(0) scale(0.97);
  box-shadow:
    0 3px 10px rgba(91, 94, 242, 0.36),
    inset 0 1px 0 rgba(255, 255, 255, 0.18);
}

/* 刷新：方形图标按钮（加载时旋转） */
.pc-compose-refresh {
  width: 36px;
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 1px solid #dbe4ee;
  border-radius: 11px;
  background: #fff;
  color: #64748b;
  cursor: pointer;
  user-select: none;
  transition: background-color 0.12s ease, border-color 0.12s ease;
}

.pc-compose-refresh:hover {
  background: #f1f5f9;
  border-color: #c4d2e2;
}

.pc-compose-refresh:active {
  background: #e8eef6;
}

.refresh-ico {
  display: flex;
}

.refresh-ico svg {
  width: 15px;
  height: 15px;
}

.refresh-ico.spinning {
  animation: refresh-spin 1s linear infinite;
}

@keyframes refresh-spin {
  to {
    transform: rotate(360deg);
  }
}

@keyframes pc-live-pulse {
  0%,
  100% {
    box-shadow: 0 0 0 0 rgba(16, 185, 129, 0.3);
  }
  50% {
    box-shadow: 0 0 0 4px rgba(16, 185, 129, 0);
  }
}

/* ===== 通用等宽字体 ===== */
.mono-text {
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
  font-variant-numeric: tabular-nums;
}

/* ===== 汇总仪表卡：环形进度（conic-gradient）+ 关键数值 ===== */
.pc-sum {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px;
}

.pc-sum-card {
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 18px 20px;
  background: #fff;
  border: 1px solid #e8eef6;
  border-radius: 16px;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.05);
  animation: pc-sum-in 0.45s ease backwards;
  transition: transform 0.2s ease, box-shadow 0.2s ease, border-color 0.2s ease;
}

.pc-sum-card:nth-child(2) {
  animation-delay: 0.07s;
}

@keyframes pc-sum-in {
  from {
    opacity: 0;
    transform: translateY(10px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}

.pc-sum-card:hover {
  transform: translateY(-2px);
  border-color: #d3e0f5;
  box-shadow: 0 10px 24px rgba(37, 99, 235, 0.08);
}

/* 分段占比环容器：SVG 色段层 + 白芯数字层 */
.pc-ring {
  position: relative;
  width: 120px;
  height: 120px;
  flex-shrink: 0;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
}

/* 环外柔光：主题色径向光晕垫底，衬出立体感 */
.pc-ring::before {
  content: '';
  position: absolute;
  inset: -18px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(96, 165, 250, 0.34) 0%, rgba(96, 165, 250, 0) 70%);
  pointer-events: none;
}

.pc-sum-card.mem .pc-ring::before {
  background: radial-gradient(circle, rgba(167, 139, 250, 0.34) 0%, rgba(167, 139, 250, 0) 70%);
}

/* 白芯：内高光 + 外柔影，悬浮感 */
.pc-ring-core {
  position: relative;
  width: 92px;
  height: 92px;
  border-radius: 50%;
  background: #fff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  box-shadow: inset 0 1px 3px rgba(16, 24, 40, 0.06), 0 12px 26px -12px rgba(16, 24, 40, 0.22);
}

.pc-ring-val {
  font-size: 17px;
  font-weight: 800;
  color: #0f1e30;
  letter-spacing: -0.5px;
  white-space: nowrap;
}

.pc-ring-val em {
  font-style: normal;
  font-size: 10px;
  font-weight: 600;
  color: #8a94a6;
  margin-left: 3px;
}

/* 中心小标注（服务数 / 采集态） */
.pc-ring-cap {
  margin-top: 3px;
  font-size: 9px;
  letter-spacing: 1.2px;
  color: #94a3b8;
  white-space: nowrap;
}

.pc-ring-val.waiting {
  animation: pc-total-wait 1.1s ease infinite;
}

@keyframes pc-total-wait {
  0%,
  100% {
    opacity: 0.3;
  }
  50% {
    opacity: 0.8;
  }
}

/* ===== 分段占比环（CPU / 内存卡）：整环 = 全部服务占用合计，每段一个服务（SVG stroke 按占比切弧） ===== */

.pc-ring-svg {
  position: absolute;
  inset: 0;
  width: 100%;
  height: 100%;
}

.pc-ring-track,
.pc-ring-arc {
  fill: none;
  /* 120px 环 ↔ 42 viewBox：约 14px 环带折算 4.9，内缘正好贴 92px 白芯 */
  stroke-width: 4.9;
}

.pc-ring-track {
  stroke: #edf1f7;
}

/* 底环随卡主题轻微着色 */
.pc-sum-card.cpu .pc-ring-track {
  stroke: #e6eefb;
}

.pc-sum-card.mem .pc-ring-track {
  stroke: #ece6fa;
}

.pc-ring-arc {
  transition: stroke-dasharray 0.9s cubic-bezier(0.25, 0.8, 0.35, 1), stroke-dashoffset 0.9s cubic-bezier(0.25, 0.8, 0.35, 1),
    stroke-width 0.25s ease, filter 0.25s ease, opacity 0.25s ease;
}

/* 悬浮色段加粗提亮：快速定位该段对应的服务（.hover 为环 / 占比列表悬浮联动类） */
.pc-ring-arc:hover,
.pc-ring-arc.hover {
  stroke-width: 5.9;
  filter: brightness(1.06) saturate(1.12);
}

/* 联动悬浮时同环其余段弱化：反衬悬浮段 */
.pc-ring-arc.dim {
  opacity: 0.32;
}

/* ===== 分段环跟随提示：悬浮段对应服务与占比的浮动小卡（fixed 挂在页面根） ===== */
.pc-ring-tip {
  position: fixed;
  z-index: 9999;
  pointer-events: none;
  display: flex;
  flex-direction: column;
  gap: 4px;
  width: max-content;
  max-width: 300px;
  padding: 8px 12px;
  border-radius: 10px;
  background: rgba(15, 23, 42, 0.92);
  color: #fff;
  box-shadow: 0 14px 32px -12px rgba(15, 23, 42, 0.5);
  animation: pc-ring-tip-in 0.16s ease;
}

@keyframes pc-ring-tip-in {
  from {
    opacity: 0;
    transform: translateY(4px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}

/* 头行：品牌色点 + 服务名 + 占合计百分比 */
.pc-ring-tip-head {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

/* 品牌色点：与环段 / 占比列表项同色 */
.pc-ring-tip-head > i {
  width: 9px;
  height: 9px;
  border-radius: 3px;
  flex-shrink: 0;
}

/* 服务名：超长省略 */
.pc-ring-tip-head > em {
  font-style: normal;
  font-size: 12px;
  font-weight: 700;
  color: #fff;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 占合计百分比：随所在环卡主题（CPU 蓝 / 内存紫） */
.pc-ring-tip-head > b {
  font-size: 12.5px;
  font-weight: 800;
  flex-shrink: 0;
}

.pc-ring-tip.cpu .pc-ring-tip-head > b {
  color: #93c5fd;
}

.pc-ring-tip.mem .pc-ring-tip-head > b {
  color: #c4b5fd;
}

/* 次行：该服务具体占用（CPU xx% / 内存 xx） */
.pc-ring-tip-sub {
  font-size: 10.5px;
  color: #cbd5e1;
  white-space: nowrap;
}

/* 占比卡：上排（标题 + 合计说明），下方环绕式占比区（左右两列标注夹住分段环） */
.pc-sum-card.col {
  flex-direction: column;
  align-items: stretch;
}

/* 卡片主题：CPU 蓝 / 内存 紫，柔和渐变底与同色悬浮光晕 */
.pc-sum-card.col.cpu {
  background: linear-gradient(165deg, #f3f8ff 0%, #ffffff 46%, #eaf2ff 100%);
  border-color: #dce8f8;
}

.pc-sum-card.col.mem {
  background: linear-gradient(165deg, #f9f6ff 0%, #ffffff 46%, #f2ecff 100%);
  border-color: #e6def7;
}

.pc-sum-card.col.cpu:hover {
  border-color: #c6d9f6;
  box-shadow: 0 14px 34px rgba(37, 99, 235, 0.13);
}

.pc-sum-card.col.mem:hover {
  border-color: #d8caf6;
  box-shadow: 0 14px 34px rgba(124, 58, 237, 0.13);
}

/* 占比区：分段环居左，右侧为服务占比列表 */
.pc-share-chart {
  display: flex;
  align-items: center;
  gap: 24px;
  margin-top: 16px;
}

/* 服务占比列表：磨砂浅底面板 + 双列网格，服务多时内部滚动（细滚动条） */
.pc-share-list {
  flex: 1;
  min-width: 0;
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 10px;
  row-gap: 7px;
  align-content: center;
  max-height: 212px;
  overflow-y: auto;
  padding: 8px 9px;
  background: rgba(255, 255, 255, 0.55);
  border-radius: 12px;
  box-shadow: inset 0 1px 2px rgba(16, 24, 40, 0.04);
  scrollbar-width: thin;
  scrollbar-color: #cbd5e1 transparent;
}

.pc-share-list::-webkit-scrollbar {
  width: 4px;
}

.pc-share-list::-webkit-scrollbar-thumb {
  background: #cbd5e1;
  border-radius: 99px;
}

.pc-share-list::-webkit-scrollbar-track {
  background: transparent;
}

/* 列表项：品牌色点 + 服务名（超长省略）+ 占合计百分比（右对齐成列） */
.pc-share-item {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 10.5px;
  color: #475569;
  white-space: nowrap;
  padding: 4px 6px;
  border-radius: 6px;
  transition: background 0.2s ease;
}

.pc-share-item:hover,
.pc-share-item.hover {
  background: rgba(15, 23, 42, 0.05);
}

.pc-share-item > i {
  width: 8px;
  height: 8px;
  border-radius: 3px;
  flex-shrink: 0;
  box-shadow: 0 0 0 2.5px rgba(15, 23, 42, 0.045);
}

.pc-share-item > em {
  font-style: normal;
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pc-share-item > b {
  font-weight: 700;
  color: #0f1e30;
  flex-shrink: 0;
  text-align: right;
}

/* 卡片右侧信息列 */
.pc-sum-side {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.pc-sum-label {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 700;
  color: #1f2d3d;
  /* 标题不允许折行（窄窗下曾逐字竖排） */
  white-space: nowrap;
}

.pc-sum-ico {
  width: 26px;
  height: 26px;
  flex-shrink: 0;
  border-radius: 8px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.pc-sum-ico svg {
  width: 12px;
  height: 12px;
}

/* 图标芯片：主题渐变 + 同色柔影 */
.pc-sum-ico.cpu {
  background: linear-gradient(135deg, #60a5fa, #2563eb);
  color: #fff;
  box-shadow: 0 4px 10px rgba(37, 99, 235, 0.3);
}

.pc-sum-ico.mem {
  background: linear-gradient(135deg, #a78bfa, #7c3aed);
  color: #fff;
  box-shadow: 0 4px 10px rgba(124, 58, 237, 0.3);
}

.pc-sum-note {
  font-size: 10.5px;
  color: #8a94a6;
  line-height: 1.5;
  word-break: break-all;
}

.pc-sum-note em {
  font-style: normal;
  font-weight: 600;
  color: #475569;
}

/* ===== 服务列表工具栏：标题 + 筛选分段控件 ===== */
.pc-svc-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin: 18px 2px 12px;
}

.pc-svc-bar-title {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  font-weight: 700;
  color: #1f2d3d;
}

.pc-svc-bar-title::before {
  content: '';
  width: 3.5px;
  height: 13px;
  border-radius: 4px;
  background: linear-gradient(180deg, #60a5fa, #2563eb);
}

.pc-svc-bar-count {
  font-size: 10.5px;
  font-weight: 600;
  color: #8a94a6;
}

/* 服务搜索框：放大镜 + 清除按钮 */
.pc-svc-search {
  position: relative;
  width: 190px;
  flex-shrink: 0;
}

.pc-svc-search-ico {
  position: absolute;
  left: 10px;
  top: 50%;
  transform: translateY(-50%);
  width: 13px;
  height: 13px;
  color: #94a3b8;
  pointer-events: none;
}

.pc-svc-search input {
  box-sizing: border-box;
  width: 100%;
  height: 32px;
  padding: 0 28px 0 31px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  background: #fff;
  font-size: 12px;
  color: #1f2d3d;
  outline: none;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.pc-svc-search input::placeholder {
  color: #aab4c4;
}

.pc-svc-search input:focus {
  border-color: #93c5fd;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.1);
}

.pc-svc-search-clear {
  position: absolute;
  right: 6px;
  top: 50%;
  transform: translateY(-50%);
  width: 18px;
  height: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: none;
  border-radius: 50%;
  background: transparent;
  color: #94a3b8;
  cursor: pointer;
  transition: all 0.14s ease;
}

.pc-svc-search-clear svg {
  width: 10px;
  height: 10px;
}

.pc-svc-search-clear:hover {
  background: #eef2f7;
  color: #475569;
}

.pc-filters {
  margin-left: auto;
  display: inline-flex;
  gap: 4px;
  padding: 3px;
  background: #eef2f7;
  border-radius: 11px;
}

.pc-filter {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 12px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #64748b;
  font-size: 11.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.18s ease;
}

.pc-filter em {
  font-style: normal;
  font-size: 10px;
  font-weight: 700;
  padding: 0 6px;
  border-radius: 999px;
  background: rgba(100, 116, 139, 0.12);
  color: #64748b;
  transition: all 0.18s ease;
}

.pc-filter:hover {
  color: #1f2d3d;
}

.pc-filter.active {
  background: #fff;
  color: #0f1e30;
  box-shadow: 0 1px 4px rgba(16, 24, 40, 0.1);
}

.pc-filter.run em {
  background: rgba(5, 150, 105, 0.12);
  color: #059669;
}

.pc-filter.off em {
  background: rgba(100, 116, 139, 0.14);
  color: #8a94a6;
}

.pc-filter.run.active {
  color: #059669;
}

.pc-filter.off.active {
  color: #475569;
}

/* 筛选无结果占位 */
.pc-svc-none {
  grid-column: 1 / -1;
  padding: 26px 16px;
  text-align: center;
  font-size: 12.5px;
  color: #8a94a6;
  background: #f8fafc;
  border: 1px dashed #dbe4ee;
  border-radius: 14px;
}

/* ===== 服务卡片：品牌渐变顶栏（点阵纹理）+ 指标双芯片 + 底部操作 ===== */
.pc-svc-grid {
  margin-top: 14px;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(252px, 1fr));
  gap: 14px;
}

.pc-svc {
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  background: #fff;
  border: 1px solid #e8eef6;
  border-radius: 16px;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.04);
  animation: pc-svc-in 0.4s ease backwards;
  transition: transform 0.2s ease, box-shadow 0.2s ease, border-color 0.2s ease;
}

@keyframes pc-svc-in {
  from {
    opacity: 0;
    transform: translateY(8px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}

/* 停止态：虚线边框 + 内容微降存在感 */
.pc-svc:not(.on) {
  border-style: dashed;
  background: #fcfdfe;
}

.pc-svc:hover {
  transform: translateY(-3px);
  border-color: #c7dbfb;
  box-shadow: 0 12px 28px rgba(37, 99, 235, 0.1);
}

/* 品牌顶栏：柔和品牌渐变（svcBandStyle 内联）+ 点阵纹理层 */
.pc-svc-top {
  position: relative;
  display: flex;
  align-items: center;
  gap: 11px;
  padding: 15px 16px 13px;
  border-bottom: 1px solid #f1f5f9;
}

.pc-svc-top::after {
  content: '';
  position: absolute;
  inset: 0;
  background-image: radial-gradient(rgba(15, 30, 48, 0.07) 1px, transparent 1.2px);
  background-size: 11px 11px;
  -webkit-mask-image: linear-gradient(115deg, rgba(0, 0, 0, 0.9), transparent 68%);
  mask-image: linear-gradient(115deg, rgba(0, 0, 0, 0.9), transparent 68%);
  pointer-events: none;
}

.pc-svc-ava {
  position: relative;
  width: 42px;
  height: 42px;
  flex-shrink: 0;
  border-radius: 13px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 19px;
  font-weight: 700;
  color: #fff;
  /* 阴影由 svcAvaStyle 内联提供：运行中带品牌色光晕 */
  transition: filter 0.25s ease, opacity 0.25s ease, box-shadow 0.3s ease;
}

/* 停止态：图标去色、名称置灰 */
.pc-svc:not(.on) .pc-svc-ava {
  filter: grayscale(0.9);
  opacity: 0.45;
}

.pc-svc-title {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
}

/* 运行状态 + 健康状态同一横排（健康徽标紧贴运行徽标右侧） */
.pc-svc-badges {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.pc-svc-name {
  max-width: 100%;
  font-size: 13.5px;
  font-weight: 650;
  color: #1f2d3d;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pc-svc:not(.on) .pc-svc-name {
  color: #8a94a6;
}

/* 名称行：服务名 + IP 徽标同一横排（名称过长省略，徽标不缩）。
 * align-self 撑满整行——pc-svc-title 的 align-items:flex-start 会让子项收缩为内容宽，
 * 不撑满时 IP 徽标的 margin-left:auto 无空间可推、无法贴右 */
.pc-svc-name-row {
  display: flex;
  align-items: center;
  align-self: stretch;
  gap: 6px;
  max-width: 100%;
  min-width: 0;
}

/* 容器 IP 徽标：网络节点图标 + 地址（信息型蓝，与运行/健康绿区分）；名称行内靠右，
 * 离卡片右缘留 ~20px 呼吸空间（顶栏自带 16px 内边距 + 此处 4px） */
.pc-svc-ip {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-shrink: 0;
  margin-left: auto;
  margin-right: 4px;
  max-width: 65%;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 600;
  color: #2563eb;
  background: #eff6ff;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pc-svc-ip svg {
  width: 10px;
  height: 10px;
  flex-shrink: 0;
}

/* 状态胶囊：浅灰 = 停止，浅绿 = 运行 */
.pc-svc-state {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 600;
  color: #94a3b8;
  background: #f1f5f9;
}

.pc-svc-state i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
}

.pc-svc-state.on {
  color: #059669;
  background: #ecfdf5;
}

.pc-svc-state.on i {
  background: #10b981;
  animation: pc-live-pulse 1.8s ease infinite;
}

/* healthcheck 状态徽标：健康绿 / 异常红 / 启动中琥珀（呼吸闪烁表示检测中） */
.pc-svc-health {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 600;
  color: #64748b;
  background: #f1f5f9;
}

.pc-svc-health i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
}

.pc-svc-health.healthy {
  color: #059669;
  background: #ecfdf5;
}

.pc-svc-health.healthy i {
  background: #10b981;
  animation: pc-live-pulse 1.8s ease infinite;
}

.pc-svc-health.unhealthy {
  color: #dc2626;
  background: #fef2f2;
}

.pc-svc-health.unhealthy i {
  background: #ef4444;
}

.pc-svc-health.starting {
  color: #d97706;
  background: #fffbeb;
}

.pc-svc-health.starting i {
  background: #f59e0b;
  animation: pc-live-pulse 1.1s ease infinite;
}

/* 监控采集开关（状态徽标右侧，仅有 exporter 的服务显示）：药丸滑块紧凑版，开启绿色（与「接口不停机更新」同视觉语言） */
.svc-collect-toggle {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  border: 1px solid #dbe4f0;
  border-radius: 999px;
  background: #fff;
  color: #94a3b8;
  font-size: 10px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition: all 0.18s ease;
}

.svc-collect-toggle .collect-dot {
  width: 9px;
  height: 9px;
  border-radius: 50%;
  background: #cbd5e1;
  box-shadow: inset 0 1px 2px rgba(15, 23, 42, 0.18);
  transition: all 0.18s ease;
}

.svc-collect-toggle.on {
  border-color: #a7f3d0;
  background: #ecfdf5;
  color: #059669;
}

.svc-collect-toggle.on .collect-dot {
  background: linear-gradient(135deg, #34d399, #059669);
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.16);
}

.svc-collect-toggle:hover {
  border-color: #93c5fd;
}

/* 监控查看（状态徽标右侧）：点击经系统浏览器打开该服务的 Grafana 面板，仅微服务 nginx / 后端服务显示 */
.svc-monitor-link {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 9px;
  border: 1px solid #dbe4f0;
  border-radius: 999px;
  background: #fff;
  color: #64748b;
  font-size: 10px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition: all 0.18s ease;
}

.svc-monitor-link svg {
  width: 10px;
  height: 10px;
}

.svc-monitor-link:hover {
  border-color: #5eead4;
  background: #f0fdfa;
  color: #0f766e;
}

/* 底部操作：日志 + 启动/停止 等宽双按钮 */
.pc-svc-foot {
  display: flex;
  gap: 8px;
  padding: 12px 14px 14px;
  margin-top: auto;
}

.pc-svc-btn {
  flex: 1;
  height: 30px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  border-radius: 9px;
  border: 1px solid transparent;
  font-size: 11.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.16s ease;
}

.pc-svc-btn svg {
  width: 11px;
  height: 11px;
  fill: currentColor;
}

.pc-svc-btn.log {
  background: #fff;
  border-color: #dbe4f0;
  color: #475569;
}

.pc-svc-btn.log:hover {
  border-color: #93c5fd;
  color: #2563eb;
  background: #f0f7ff;
}

/* 配置：靛蓝描边悬停填充 */
.pc-svc-btn.cfg {
  background: #fff;
  border-color: #dbe4f0;
  color: #475569;
}

.pc-svc-btn.cfg:hover {
  border-color: #a5b4fc;
  color: #4f46e5;
  background: #eef2ff;
}

.pc-svc-btn.start {
  background: linear-gradient(135deg, #34d399, #059669);
  color: #fff;
  box-shadow: 0 3px 10px rgba(5, 150, 105, 0.28);
}

.pc-svc-btn.start:hover {
  filter: brightness(1.06);
  transform: translateY(-1px);
  box-shadow: 0 5px 14px rgba(5, 150, 105, 0.36);
}

/* 重启按钮：浅琥珀底，悬停琥珀渐变填充 */
.pc-svc-btn.restart {
  background: #fffbeb;
  border-color: #fde68a;
  color: #b45309;
}

.pc-svc-btn.restart:hover {
  background: linear-gradient(135deg, #fbbf24, #d97706);
  border-color: transparent;
  color: #fff;
  box-shadow: 0 4px 12px rgba(217, 119, 6, 0.32);
}

.pc-svc-btn.stop {
  background: #fef2f2;
  border-color: #fecaca;
  color: #dc2626;
}

.pc-svc-btn.stop:hover {
  background: #fee2e2;
  border-color: #fca5a5;
}

/* 指标：双芯片（CPU / 内存）并排 */
.pc-svc-metrics {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
  padding: 13px 14px 0;
}

.pc-svc-metric {
  min-width: 0;
  padding: 9px 11px 10px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  border-radius: 11px;
  transition: border-color 0.18s ease;
}

.pc-svc:hover .pc-svc-metric {
  border-color: #e3eaf3;
}

/* 停止态：指标整体降透明度 */
.pc-svc:not(.on) .pc-svc-metrics {
  opacity: 0.6;
}

.pc-svc-mrow {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 6px;
  min-width: 0;
}

.pc-svc-mlabel {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 9.5px;
  font-weight: 600;
  letter-spacing: 0.5px;
  color: #8a94a6;
}

.pc-svc-mlabel svg {
  width: 10px;
  height: 10px;
  opacity: 0.75;
}

.pc-svc-mrow b {
  font-size: 12.5px;
  font-weight: 600;
  color: #1f2d3d;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pc-svc-mrow b.warn {
  color: #d97706;
}

.pc-svc-mrow b.high {
  color: #dc2626;
}

.pc-svc-mrow b.na {
  color: #aab4c4;
  font-weight: 400;
}

/* 指标轨道与填充（按负载等级变色） */
.pc-svc-track {
  margin-top: 6px;
  height: 5px;
  border-radius: 99px;
  background: #f1f5f9;
  overflow: hidden;
}

.pc-svc-fill {
  display: block;
  height: 100%;
  min-width: 4px;
  border-radius: 99px;
  transition: width 0.6s cubic-bezier(0.3, 0.8, 0.4, 1);
}

.pc-svc-fill.cpu {
  background: linear-gradient(90deg, #60a5fa, #2563eb);
  box-shadow: 0 0 6px rgba(37, 99, 235, 0.35);
}

.pc-svc-fill.mem {
  background: linear-gradient(90deg, #c4b5fd, #8b5cf6);
  box-shadow: 0 0 6px rgba(139, 92, 246, 0.35);
}

.pc-svc-fill.warn {
  background: linear-gradient(90deg, #fbbf24, #f59e0b);
}

.pc-svc-fill.high {
  background: linear-gradient(90deg, #f87171, #ef4444);
}

/* 窄窗：汇总统计卡退化为单列（断点略高于常规分栏场景宽度，避免第三卡文字被挤压） */
@media (max-width: 1024px) {
  .pc-sum {
    grid-template-columns: 1fr;
  }
}

.pc-compose-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 46px 16px;
  text-align: center;
  background: #f8fafc;
  border: 1px dashed #d7e0ec;
  border-radius: 16px;
}

.pc-compose-empty-ico {
  width: 52px;
  height: 52px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 16px;
  background: #eef2f7;
  color: #94a3b8;
}

.pc-compose-empty-ico svg {
  width: 24px;
  height: 24px;
}

.pc-compose-empty-title {
  font-size: 13px;
  font-weight: 600;
  color: #475569;
}

.pc-compose-empty-sub {
  font-size: 11.5px;
  color: #8a94a6;
}
/* ===== 创建/绑定向导与项目列表 ===== */
/* 绑定方式选择（向导第 2 步容器） */
.pc-unbound {
  margin-top: 18px;
  text-align: center;
}

.pc-unbound-wz {
  margin-top: 0;
}

.pc-unbound-wz .pc-options {
  margin-top: 16px;
}

/* 向导步骤条：① 填写项目信息 → ② 选择绑定方式 */
.pc-wizard {
  margin-top: 18px;
}

.pc-steps {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 14px;
  margin: 10px 0 22px;
}

.pc-step {
  display: flex;
  align-items: center;
  gap: 9px;
}

.pc-step-dot {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  font-weight: 800;
  background: #eef2f7;
  color: #94a3b8;
  border: 1.5px solid #e2e8f0;
  transition: all 0.25s ease;
}

.pc-step.active .pc-step-dot {
  background: linear-gradient(135deg, #3b82f6, #2563eb);
  color: #fff;
  border-color: transparent;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.35);
}

.pc-step.done .pc-step-dot {
  background: #ecfdf5;
  color: #059669;
  border-color: #a7f3d0;
}

.pc-step-label {
  font-size: 13px;
  font-weight: 600;
  color: #8a94a6;
}

.pc-step.active .pc-step-label {
  color: #1f2d3d;
  font-weight: 700;
}

.pc-step.done .pc-step-label {
  color: #059669;
}

.pc-step-line {
  width: 92px;
  height: 2px;
  border-radius: 2px;
  background: #e2e8f0;
}

.pc-step-line.lit {
  background: linear-gradient(90deg, #34d399, #3b82f6);
}

/* 向导第 2 步：当前正在绑定的项目横幅 */
.pc-wz-banner {
  display: flex;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
  gap: 6px;
  max-width: 680px;
  margin: 0 auto;
  padding: 9px 16px;
  border-radius: 12px;
  background: linear-gradient(135deg, #eff6ff, #f0f9ff);
  border: 1px solid #dbeafe;
  color: #334155;
  font-size: 12.5px;
}

.pc-wz-banner-ico {
  font-size: 15px;
}

.pc-wz-banner b {
  color: #1d4ed8;
}

.pc-wz-banner-name {
  margin-left: 2px;
  padding: 1px 8px;
  border-radius: 6px;
  background: #e0ecff;
  color: #1d4ed8;
  font-size: 11.5px;
  font-weight: 600;
}

/* 向导第 1 步：项目信息卡片 */
.pc-wz-card {
  max-width: 640px;
  margin: 0 auto;
  background: #fff;
  border: 1px solid #e6edf5;
  border-radius: 18px;
  padding: 26px 28px 22px;
  box-shadow: 0 6px 24px rgba(15, 30, 48, 0.05);
}

.pc-wz-head {
  display: flex;
  align-items: center;
  gap: 14px;
  padding-bottom: 18px;
  border-bottom: 1px dashed #e8eef7;
  margin-bottom: 20px;
}

.pc-wz-ico {
  width: 44px;
  height: 44px;
  border-radius: 13px;
  background: linear-gradient(135deg, #dbeafe, #eff6ff);
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.pc-wz-ico svg {
  width: 22px;
  height: 22px;
}

.pc-wz-title {
  font-size: 16.5px;
  font-weight: 800;
  color: #0f1e30;
}

.pc-wz-sub {
  margin-top: 3px;
  font-size: 12.5px;
  color: #8a94a6;
}

.pc-wz-body {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.pc-wz-label {
  font-size: 12.5px;
  font-weight: 700;
  color: #334155;
  margin-bottom: 7px;
}

.pc-wz-req {
  color: #ef4444;
}

.pc-wz-input {
  /* border-box：width:100% 必须包含 padding/边框，否则输入框比容器宽约 30px，
     弹窗（编辑项目信息 / 创建向导）出现横向滚动条 */
  box-sizing: border-box;
  width: 100%;
  height: 40px;
  padding: 0 14px;
  border-radius: 11px;
  border: 1px solid #dbe4f0;
  background: #f8fafc;
  font-size: 13px;
  color: #1f2d3d;
  outline: none;
  font-family: inherit;
  transition: border-color 0.18s ease, box-shadow 0.18s ease, background 0.18s ease;
}

.pc-wz-input:focus {
  border-color: #60a5fa;
  background: #fff;
  box-shadow: 0 0 0 3.5px rgba(59, 130, 246, 0.13);
}

.pc-wz-input.err {
  border-color: #f87171;
  background: #fffdff;
}

.pc-wz-input.err:focus {
  box-shadow: 0 0 0 3.5px rgba(239, 68, 68, 0.12);
}

.pc-wz-area {
  height: auto;
  padding: 10px 14px;
  resize: none;
  line-height: 1.6;
}

.pc-wz-tip {
  margin-top: 6px;
  font-size: 11.5px;
  color: #94a3b8;
}

.pc-wz-tip.err {
  color: #ef4444;
  font-weight: 600;
}

.pc-wz-foot {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  margin-top: 22px;
  padding-top: 18px;
  border-top: 1px dashed #e8eef7;
}

.pc-wz-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 40px;
  padding: 0 20px;
  border-radius: 11px;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
  border: 1px solid transparent;
  transition: all 0.18s ease;
}

.pc-wz-btn.ghost {
  background: #fff;
  border-color: #dbe4f0;
  color: #475569;
}

.pc-wz-btn.ghost:hover {
  border-color: #93c5fd;
  color: #2563eb;
  background: #f0f7ff;
  transform: translateY(-1px);
}

.pc-wz-btn.primary {
  background: linear-gradient(135deg, #3b82f6, #2563eb);
  color: #fff;
  box-shadow: 0 4px 14px rgba(37, 99, 235, 0.32);
}

.pc-wz-btn.primary:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 7px 18px rgba(37, 99, 235, 0.4);
}

.pc-wz-btn.primary:disabled {
  opacity: 0.55;
  cursor: not-allowed;
  box-shadow: none;
}

.pc-wz-arrow {
  font-size: 14px;
}

/* ===== 项目列表 ===== */
.pc-projects {
  margin-top: 18px;
}

.pc-prj-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}

.pc-prj-head-main {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}

.pc-prj-head-ico {
  width: 46px;
  height: 46px;
  border-radius: 14px;
  background: linear-gradient(135deg, #eff6ff, #e0f2fe);
  color: #2563eb;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.8), 0 4px 10px rgba(37, 99, 235, 0.1);
}

.pc-prj-head-ico svg {
  width: 23px;
  height: 23px;
}

.pc-prj-title {
  font-size: 17px;
  font-weight: 800;
  color: #0f1e30;
}

.pc-prj-sub {
  margin-top: 2px;
  font-size: 12px;
  color: #8a94a6;
}

.pc-prj-count {
  margin-left: 4px;
  padding: 4px 12px;
  border-radius: 999px;
  background: #f1f5f9;
  border: 1px solid #e2e8f0;
  color: #64748b;
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
}

.pc-prj-count b {
  color: #2563eb;
  font-size: 13px;
  font-weight: 800;
}

.pc-prj-count em {
  font-style: normal;
  color: #b45309;
  font-weight: 700;
}

.pc-prj-create {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 40px;
  padding: 0 20px;
  border-radius: 12px;
  border: none;
  cursor: pointer;
  background: linear-gradient(135deg, #3b82f6, #2563eb);
  color: #fff;
  font-size: 13px;
  font-weight: 700;
  box-shadow: 0 4px 14px rgba(37, 99, 235, 0.32);
  transition: all 0.18s ease;
  flex-shrink: 0;
}

.pc-prj-create:hover {
  transform: translateY(-1px);
  box-shadow: 0 7px 18px rgba(37, 99, 235, 0.42);
}

.pc-prj-create-ico {
  font-size: 15px;
  font-weight: 800;
}

.pc-prj-create.big {
  height: 44px;
  padding: 0 26px;
  font-size: 13.5px;
}

.pc-prj-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(330px, 1fr));
  gap: 16px;
}

/* 项目卡片：主题色（--pg1/--pg2 渐变端点、--psh 辉光影）按项目名散列到 6 组，
   头像 / 顶部色带 / 悬停辉光 / 当前描边共用同一组变量，整套卡片色彩自洽 */
.pc-prj-card.hue-0 { --pg1: #60a5fa; --pg2: #2563eb; --psh: rgba(37, 99, 235, 0.16); }
.pc-prj-card.hue-1 { --pg1: #34d399; --pg2: #059669; --psh: rgba(5, 150, 105, 0.16); }
.pc-prj-card.hue-2 { --pg1: #a78bfa; --pg2: #7c3aed; --psh: rgba(124, 58, 237, 0.16); }
.pc-prj-card.hue-3 { --pg1: #fbbf24; --pg2: #d97706; --psh: rgba(217, 119, 6, 0.18); }
.pc-prj-card.hue-4 { --pg1: #fb7185; --pg2: #e11d48; --psh: rgba(225, 29, 72, 0.15); }
.pc-prj-card.hue-5 { --pg1: #22d3ee; --pg2: #0891b2; --psh: rgba(8, 145, 178, 0.16); }

.pc-prj-card {
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  gap: 10px;
  background: #fff;
  border: 1px solid #e6edf5;
  border-radius: 16px;
  padding: 18px 18px 13px;
  cursor: pointer;
  transition: transform 0.2s ease, border-color 0.2s ease, box-shadow 0.2s ease;
}

/* 顶部主题色带：悬停 / 当前项目时点亮 */
.pc-prj-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
  background: linear-gradient(90deg, var(--pg1), var(--pg2));
  opacity: 0;
  transition: opacity 0.2s ease;
}

/* 右上角色彩光晕装饰 */
.pc-prj-glow {
  position: absolute;
  top: -46px;
  right: -46px;
  width: 132px;
  height: 132px;
  border-radius: 50%;
  background: radial-gradient(closest-side, var(--psh), transparent 72%);
  opacity: 0.5;
  transition: opacity 0.2s ease;
  pointer-events: none;
}

.pc-prj-card:hover {
  transform: translateY(-3px);
  border-color: var(--pg1);
  box-shadow: 0 14px 30px var(--psh), 0 3px 8px rgba(15, 30, 48, 0.04);
}

.pc-prj-card:hover::before {
  opacity: 1;
}

.pc-prj-card:hover .pc-prj-glow {
  opacity: 1;
}

.pc-prj-card.current {
  border-color: var(--pg2);
  background: linear-gradient(180deg, #fbfdff 0%, #fff 45%);
  box-shadow: 0 0 0 3px var(--psh);
}

.pc-prj-card.current::before {
  opacity: 1;
}

.pc-prj-del {
  position: absolute;
  top: 10px;
  right: 10px;
  z-index: 2;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  border: none;
  background: transparent;
  color: #b6c2d4;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  opacity: 0;
  transition: all 0.16s ease;
}

/* 编辑项目信息：悬停浮现，位于删除按钮左侧 */
.pc-prj-edit {
  position: absolute;
  top: 10px;
  right: 42px;
  z-index: 2;
  width: 26px;
  height: 26px;
  border-radius: 8px;
  border: none;
  background: transparent;
  color: #b6c2d4;
  cursor: pointer;
  display: flex;
  align-items: center;
  justify-content: center;
  opacity: 0;
  transition: all 0.16s ease;
}

.pc-prj-card:hover .pc-prj-del,
.pc-prj-card:hover .pc-prj-edit {
  opacity: 1;
}

.pc-prj-edit:hover {
  background: #dbeafe;
  color: #2563eb;
}

.pc-prj-edit svg {
  width: 13px;
  height: 13px;
}

.pc-prj-del:hover {
  background: #fee2e2;
  color: #ef4444;
}

.pc-prj-del svg {
  width: 13px;
  height: 13px;
}

.pc-prj-card-top {
  display: flex;
  align-items: center;
  gap: 12px;
  /* 右上角悬停浮现「编辑 / 删除」两个小按钮，预留其宽度 */
  padding-right: 58px;
}

.pc-prj-avatar {
  width: 46px;
  height: 46px;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #fff;
  font-size: 17px;
  font-weight: 800;
  flex-shrink: 0;
  background: linear-gradient(135deg, var(--pg1), var(--pg2));
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.28), 0 6px 14px var(--psh);
  text-shadow: 0 1px 2px rgba(15, 30, 48, 0.18);
}

.pc-prj-id {
  min-width: 0;
  flex: 1;
}

.pc-prj-alias {
  font-size: 15px;
  font-weight: 800;
  color: #0f1e30;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pc-prj-name {
  margin-top: 2px;
  font-size: 11px;
  color: #94a3b8;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pc-prj-mode {
  flex-shrink: 0;
  padding: 3px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 700;
  white-space: nowrap;
}

.pc-prj-mode.local {
  color: #1d4ed8;
  background: #eff6ff;
  border: 1px solid #dbeafe;
}

.pc-prj-mode.ssh {
  color: #0f766e;
  background: #f0fdfa;
  border: 1px solid #ccfbf1;
}

.pc-prj-mode.none {
  color: #b45309;
  background: #fffbeb;
  border: 1px dashed #fde68a;
}

.pc-prj-remark {
  font-size: 12.5px;
  color: #64748b;
  line-height: 1.55;
  min-height: 20px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.pc-prj-path-row {
  margin-top: auto;
}

/* SSH 地址在目录地址上方：底部留白由先出现的元素吃掉（本地卡无 SSH 行，仍由 path-row 顶底） */
.pc-prj-ssh {
  margin-top: auto;
}

.pc-prj-ssh + .pc-prj-path-row {
  margin-top: 0;
}

.pc-prj-path {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 12px;
  border-radius: 10px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  font-size: 11.5px;
  color: #475569;
  min-width: 0;
}

.pc-prj-path.empty {
  background: #fffbeb;
  border: 1px dashed #fde68a;
  color: #b45309;
}

.pc-prj-path-ico {
  flex-shrink: 0;
  font-size: 13px;
}

.pc-prj-path-text {
  flex: 1;
  min-width: 0;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pc-prj-ssh {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 11px;
  color: #0f766e;
  background: #f0fdfa;
  border: 1px solid #ccfbf1;
  border-radius: 8px;
  padding: 4px 10px;
  width: fit-content;
  max-width: 100%;
  overflow: hidden;
  white-space: nowrap;
}

.pc-prj-ssh svg {
  width: 12px;
  height: 12px;
  flex-shrink: 0;
}

/* 卡片底栏：虚线分隔，右侧悬停浮出「进入控制台 →」邀请动作 */
.pc-prj-meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-top: 2px;
  padding-top: 10px;
  border-top: 1px dashed #edf2f8;
  font-size: 10.5px;
  color: #9aa7b8;
}

.pc-prj-right {
  display: inline-flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}

.pc-prj-current {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: var(--pg2);
  font-weight: 700;
}

.pc-prj-current i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--pg2);
  box-shadow: 0 0 0 3px var(--psh);
}

.pc-prj-enter {
  color: var(--pg2);
  font-weight: 700;
  white-space: nowrap;
  opacity: 0;
  transform: translateX(-4px);
  transition: all 0.2s ease;
}

.pc-prj-card:hover .pc-prj-enter {
  opacity: 1;
  transform: none;
}

/* 项目列表空状态：渐变光环 + 漂浮光斑 */
.pc-prj-empty {
  position: relative;
  overflow: hidden;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 74px 20px 64px;
  text-align: center;
  border: 1.5px dashed #dbe4f0;
  border-radius: 18px;
  background: linear-gradient(180deg, #fbfdff, #f6f9fc);
}

.pc-prj-empty-blob {
  position: absolute;
  border-radius: 50%;
  filter: blur(2px);
  pointer-events: none;
  animation: pc-prj-drift 7s ease-in-out infinite alternate;
}

.pc-prj-empty-blob.b1 {
  width: 120px;
  height: 120px;
  left: 12%;
  bottom: -34px;
  background: radial-gradient(closest-side, rgba(59, 130, 246, 0.1), transparent);
}

.pc-prj-empty-blob.b2 {
  width: 96px;
  height: 96px;
  right: 14%;
  top: -22px;
  background: radial-gradient(closest-side, rgba(167, 139, 250, 0.12), transparent);
  animation-delay: -3.5s;
}

@keyframes pc-prj-drift {
  from { transform: translateY(0) scale(1); }
  to { transform: translateY(-14px) scale(1.06); }
}

.pc-prj-empty-ring {
  width: 110px;
  height: 110px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  margin-bottom: 18px;
  background: radial-gradient(closest-side, rgba(59, 130, 246, 0.14), transparent 75%);
  animation: pc-prj-drift 5.5s ease-in-out infinite alternate;
}

.pc-prj-empty-ico {
  font-size: 46px;
  filter: drop-shadow(0 12px 20px rgba(37, 99, 235, 0.2));
}

.pc-prj-empty-title {
  font-size: 16.5px;
  font-weight: 800;
  color: #1f2d3d;
}

.pc-prj-empty-sub {
  font-size: 12.5px;
  color: #8a94a6;
  margin: 4px 0 18px;
}

.pc-prj-boot-spin {
  width: 26px;
  height: 26px;
  border-width: 3px;
}

.pc-options {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 18px;
  max-width: 680px;
  margin: 22px auto 6px;
}

.pc-option {
  position: relative;
  overflow: hidden;
  background: #f8fafc;
  border: 1px solid #e6edf5;
  border-radius: 16px;
  padding: 26px 22px 20px;
  text-align: center;
  cursor: pointer;
  transition: all 0.2s ease;
}

.pc-option::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
  opacity: 0.5;
  transition: opacity 0.2s ease;
}

.pc-option:nth-child(1)::before {
  background: linear-gradient(90deg, #60a5fa, #2563eb);
}

.pc-option:nth-child(2)::before {
  background: linear-gradient(90deg, #34d399, #059669);
}

.pc-option:hover {
  transform: translateY(-4px);
  border-color: #93c5fd;
  background: #f0f7ff;
  box-shadow: 0 12px 28px rgba(37, 99, 235, 0.14);
}

.pc-option:hover::before {
  opacity: 1;
}

.pc-option-no {
  position: absolute;
  top: 12px;
  right: 16px;
  font-size: 26px;
  font-weight: 800;
  color: #e2eaf4;
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
}

.pc-option-ico {
  width: 54px;
  height: 54px;
  margin: 0 auto 12px;
  border-radius: 15px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 26px;
  color: #fff;
  box-shadow: 0 8px 18px rgba(16, 24, 40, 0.14);
}

.pc-option-ico.dir {
  background: linear-gradient(135deg, #60a5fa, #2563eb);
}

/* ===== SSH 远程连接：深色沉浸式面板 ===== */
.pc-ssh-hero {
  grid-column: 1 / -1;
  position: relative;
  overflow: hidden;
  border-radius: 18px;
  background: linear-gradient(145deg, #0f172a 0%, #1e293b 50%, #0f172a 100%);
  border: 1px solid rgba(148, 163, 184, 0.15);
  box-shadow: 0 8px 32px rgba(15, 23, 42, 0.35);
  padding: 24px;
}

/* 背景网格 */
.pc-ssh-hero-grid {
  position: absolute;
  inset: 0;
  background-image:
    linear-gradient(rgba(148, 163, 184, 0.04) 1px, transparent 1px),
    linear-gradient(90deg, rgba(148, 163, 184, 0.04) 1px, transparent 1px);
  background-size: 24px 24px;
  pointer-events: none;
}

/* 背景光晕 */
.pc-ssh-hero-glow {
  position: absolute;
  top: -80px;
  right: -80px;
  width: 260px;
  height: 260px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(56, 189, 248, 0.12), transparent 70%);
  pointer-events: none;
}

/* 顶部 */
.pc-ssh-hero-top {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 20px;
}

.pc-ssh-hero-left {
  display: flex;
  align-items: center;
  gap: 14px;
}

.pc-ssh-hero-icon {
  width: 48px;
  height: 48px;
  flex-shrink: 0;
  border-radius: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #38bdf8;
  background: rgba(56, 189, 248, 0.1);
  border: 1px solid rgba(56, 189, 248, 0.2);
}

.pc-ssh-hero-icon svg {
  width: 24px;
  height: 24px;
}

.pc-ssh-hero-title {
  font-size: 18px;
  font-weight: 800;
  color: #f1f5f9;
  letter-spacing: -0.3px;
}

.pc-ssh-hero-sub {
  margin-top: 3px;
  font-size: 12px;
  color: #64748b;
}

/* 状态指示 */
.pc-ssh-hero-status {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 5px 14px;
  border-radius: 999px;
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
  font-size: 10.5px;
  font-weight: 700;
  letter-spacing: 1.5px;
  color: #34d399;
  background: rgba(52, 211, 153, 0.08);
  border: 1px solid rgba(52, 211, 153, 0.2);
}

.pc-ssh-hero-status-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: currentColor;
  animation: pc-ssh-dot-pulse 2s ease infinite;
}

.pc-ssh-hero-status.connecting {
  color: #fbbf24;
  background: rgba(251, 191, 36, 0.08);
  border-color: rgba(251, 191, 36, 0.2);
}

.pc-ssh-hero-status.connecting .pc-ssh-hero-status-dot {
  animation-duration: 0.6s;
}

.pc-ssh-hero-status.error {
  color: #f87171;
  background: rgba(248, 113, 113, 0.08);
  border-color: rgba(248, 113, 113, 0.2);
}

@keyframes pc-ssh-dot-pulse {
  0%, 100% { box-shadow: 0 0 0 0 rgba(52, 211, 153, 0.3); }
  50% { box-shadow: 0 0 0 5px rgba(52, 211, 153, 0); }
}

.pc-ssh-hero-status.connecting .pc-ssh-hero-status-dot {
  animation-name: pc-ssh-dot-pulse-amber;
}

@keyframes pc-ssh-dot-pulse-amber {
  0%, 100% { box-shadow: 0 0 0 0 rgba(251, 191, 36, 0.4); }
  50% { box-shadow: 0 0 0 5px rgba(251, 191, 36, 0); }
}

/* 服务器列表 */
.pc-ssh-hero-list {
  position: relative;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

/* 服务器条目：横条 + LED + 信息 */
.pc-ssh-srv {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 13px 16px;
  border-radius: 12px;
  background: rgba(30, 41, 59, 0.5);
  border: 1px solid rgba(148, 163, 184, 0.1);
  cursor: pointer;
  transition: all 0.2s ease;
  backdrop-filter: blur(4px);
}

.pc-ssh-srv:hover {
  background: rgba(51, 65, 85, 0.5);
  border-color: rgba(148, 163, 184, 0.25);
  transform: translateX(4px);
}

.pc-ssh-srv.selected {
  background: rgba(56, 189, 248, 0.08);
  border-color: rgba(56, 189, 248, 0.35);
  box-shadow: 0 0 20px rgba(56, 189, 248, 0.08);
}

.pc-ssh-srv.testing {
  animation: pc-ssh-srv-pulse 1.2s ease infinite;
}

@keyframes pc-ssh-srv-pulse {
  0%, 100% { box-shadow: 0 0 20px rgba(56, 189, 248, 0.08); }
  50% { box-shadow: 0 0 30px rgba(56, 189, 248, 0.15); }
}

/* LED 指示灯 */
.pc-ssh-srv-led {
  width: 10px;
  height: 10px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.pc-ssh-srv-led span {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #334155;
  border: 1.5px solid #475569;
  transition: all 0.25s;
}

.pc-ssh-srv.selected .pc-ssh-srv-led span {
  background: #38bdf8;
  border-color: #38bdf8;
  box-shadow: 0 0 10px rgba(56, 189, 248, 0.6);
}

.pc-ssh-srv-body {
  flex: 1;
  min-width: 0;
}

.pc-ssh-srv-name {
  font-size: 14px;
  font-weight: 700;
  color: #e2e8f0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pc-ssh-srv-addr {
  font-size: 11px;
  color: #64748b;
  margin-top: 2px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pc-ssh-srv-right {
  flex-shrink: 0;
  width: 28px;
  height: 28px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.pc-ssh-srv-check {
  width: 18px;
  height: 18px;
  color: #38bdf8;
}

.pc-ssh-srv-arrow {
  width: 16px;
  height: 16px;
  color: #475569;
  transition: color 0.2s, transform 0.2s;
}

.pc-ssh-srv:hover .pc-ssh-srv-arrow {
  color: #94a3b8;
  transform: translateX(2px);
}

.pc-ssh-srv.selected .pc-ssh-srv-arrow {
  display: none;
}

.pc-ssh-srv-spin {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(56, 189, 248, 0.2);
  border-top-color: #38bdf8;
  border-radius: 50%;
  animation: pc-ssh-rotate 0.7s linear infinite;
}

@keyframes pc-ssh-rotate {
  to { transform: rotate(360deg); }
}

/* 空态 */
.pc-ssh-hero-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 36px 16px;
  text-align: center;
}

.pc-ssh-hero-empty-ico {
  width: 44px;
  height: 44px;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 14px;
  background: rgba(148, 163, 184, 0.06);
  border: 1px solid rgba(148, 163, 184, 0.12);
}

.pc-ssh-hero-empty-ico svg {
  width: 22px;
  height: 22px;
  color: #475569;
}

.pc-ssh-hero-empty-title {
  font-size: 14px;
  font-weight: 600;
  color: #94a3b8;
}

.pc-ssh-hero-empty-sub {
  font-size: 11.5px;
  color: #475569;
}

/* 连接按钮区 */
.pc-ssh-hero-actions {
  position: relative;
  display: flex;
  align-items: center;
  gap: 14px;
  margin-top: 18px;
  padding-top: 18px;
  border-top: 1px solid rgba(148, 163, 184, 0.1);
}

.pc-ssh-connect {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 42px;
  padding: 0 24px;
  border: none;
  border-radius: 12px;
  font-size: 14px;
  font-weight: 700;
  color: #fff;
  background: linear-gradient(135deg, #0ea5e9, #0284c7);
  box-shadow: 0 4px 16px rgba(14, 165, 233, 0.3);
  cursor: pointer;
  transition: all 0.2s ease;
}

.pc-ssh-connect:hover:not(:disabled) {
  filter: brightness(1.1);
  transform: translateY(-1px);
  box-shadow: 0 6px 22px rgba(14, 165, 233, 0.4);
}

.pc-ssh-connect:active:not(:disabled) {
  transform: translateY(0);
}

.pc-ssh-connect:disabled {
  opacity: 0.4;
  cursor: not-allowed;
  box-shadow: none;
}

.pc-ssh-connect-ico {
  width: 16px;
  height: 16px;
}

.pc-ssh-connect-spin {
  width: 16px;
  height: 16px;
  border: 2px solid rgba(255, 255, 255, 0.3);
  border-top-color: #fff;
  border-radius: 50%;
  animation: pc-ssh-rotate 0.7s linear infinite;
}

.pc-ssh-hero-tip {
  font-size: 11px;
  color: #475569;
}

/* 错误 */
.pc-ssh-hero-err {
  position: relative;
  display: flex;
  align-items: flex-start;
  gap: 8px;
  margin-top: 14px;
  padding: 12px 16px;
  border-radius: 12px;
  background: rgba(239, 68, 68, 0.08);
  border: 1px solid rgba(239, 68, 68, 0.2);
  color: #fca5a5;
  font-size: 12.5px;
  line-height: 1.6;
}

.pc-ssh-hero-err svg {
  width: 16px;
  height: 16px;
  flex-shrink: 0;
  margin-top: 1px;
}

.pc-bind-back {
  grid-column: 1 / -1;
  font-size: 12.5px;
  font-weight: 600;
  color: #2563eb;
  cursor: pointer;
  padding: 4px 0;
  transition: color 0.15s;
}

.pc-bind-back:hover {
  color: #1d4ed8;
  text-decoration: underline;
}

.pc-option-ico.ssh {
  background: linear-gradient(135deg, #64748b, #334155);
}

.pc-option-ico.pull {
  background: linear-gradient(135deg, #34d399, #059669);
}

.pc-option-title {
  font-size: 15.5px;
  font-weight: 700;
  color: #1f2d3d;
}

.pc-option-desc {
  margin-top: 7px;
  font-size: 12px;
  color: #8a94a6;
  line-height: 1.7;
}

.pc-option-go {
  margin-top: 14px;
  font-size: 12.5px;
  font-weight: 600;
  color: #2563eb;
  opacity: 0.75;
  transition: opacity 0.2s;
}

.pc-option:hover .pc-option-go {
  opacity: 1;
}

@media (max-width: 760px) {
  .pc-options,
  .pc-stats {
    grid-template-columns: 1fr;
  }
}
</style>

<style>
/* ===== 拉取代码弹窗（append-to-body，全局样式；pc-dlg 为 modal-class） ===== */
.pc-dlg .el-dialog {
  border-radius: 18px;
  overflow: hidden;
  box-shadow: 0 24px 70px rgba(15, 30, 48, 0.3);
  width: min(640px, 94vw) !important;
}

.pc-dlg .el-dialog__header,
.pc-dlg .el-dialog__body,
.pc-dlg .el-dialog__footer {
  padding: 0;
}

.pbc-dlg .el-dialog {
  width: min(430px, 94vw) !important;
}

.pcd-header {
  position: relative;
  overflow: hidden;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 20px 24px;
  background: linear-gradient(135deg, #16283c 0%, #1e3fae 62%, #2563eb 100%);
}

.pcd-deco {
  position: absolute;
  border-radius: 50%;
  border: 1.5px solid rgba(255, 255, 255, 0.1);
  pointer-events: none;
}

.pcd-deco-1 {
  width: 220px;
  height: 220px;
  right: -60px;
  top: -120px;
}

.pcd-deco-2 {
  width: 140px;
  height: 140px;
  right: 110px;
  bottom: -90px;
  border-color: rgba(255, 255, 255, 0.07);
}

.pcd-header-main {
  position: relative;
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
}

.pcd-header-icon {
  width: 46px;
  height: 46px;
  border-radius: 14px;
  background: rgba(255, 255, 255, 0.16);
  border: 1px solid rgba(255, 255, 255, 0.25);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 22px;
  flex-shrink: 0;
}

.pcd-title {
  color: #fff;
  font-size: 17px;
  font-weight: 700;
  letter-spacing: 0.5px;
}

.pcd-subtitle {
  margin-top: 4px;
  color: rgba(255, 255, 255, 0.72);
  font-size: 12px;
}

.pcd-close {
  position: relative;
  width: 32px;
  height: 32px;
  border: none;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.12);
  color: #fff;
  font-size: 13px;
  cursor: pointer;
  flex-shrink: 0;
  transition: background 0.2s;
}

.pcd-close:hover {
  background: rgba(255, 255, 255, 0.26);
}

/* 表单区 */
.pcd-body {
  padding: 20px 24px 8px;
  background: #fff;
}

.pcd-field {
  margin-bottom: 13px;
}

.pcd-label {
  font-size: 12px;
  color: #475569;
  font-weight: 600;
  margin-bottom: 6px;
}

.pcd-req {
  color: #dc2626;
}

.pcd-sec {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 4px 0 11px;
}

.pcd-sec-dest {
  margin-top: 10px;
}

.pcd-sec-ico {
  width: 22px;
  height: 22px;
  border-radius: 7px;
  background: #fff;
  border: 1px solid #e6edf5;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.06);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 12px;
  flex-shrink: 0;
}

.pcd-sec-text {
  font-size: 11.5px;
  color: #64748b;
  letter-spacing: 1px;
  font-weight: 600;
  flex-shrink: 0;
}

.pcd-sec-line {
  flex: 1;
  height: 1px;
  background: linear-gradient(90deg, #e4eaf2, transparent);
}

.pcd-hint {
  margin-top: 6px;
  font-size: 11.5px;
  color: #94a3b8;
}

.pcd-hint.warn {
  color: #d97706;
  background: #fffbeb;
  border: 1px dashed #fcd34d;
  border-radius: 7px;
  padding: 5px 9px;
}

.pcd-dest {
  display: flex;
  gap: 10px;
}

.pcd-pick {
  padding: 0 18px;
  border: 1px solid #dbe2ea;
  border-radius: 10px;
  background: #fff;
  color: #475569;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  flex-shrink: 0;
  transition: all 0.15s;
}

.pcd-pick:hover {
  border-color: #2563eb;
  color: #2563eb;
}

.pc-dlg .el-select {
  width: 100%;
}

.pc-dlg .el-input__wrapper,
.pc-dlg .el-select__wrapper {
  border-radius: 10px;
}

/* git 日志控制台 */
.pcd-log-box {
  margin-top: 4px;
  border: 1px solid #1e293b;
  border-radius: 10px;
  overflow: hidden;
  background: #0b1220;
}

.pcd-log-head {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 7px 12px;
  font-size: 11px;
  color: #7dd3fc;
  letter-spacing: 1px;
  background: rgba(255, 255, 255, 0.03);
  border-bottom: 1px solid #1e293b;
}

.pcd-log-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #475569;
}

.pcd-log-dot.running {
  background: #22d3ee;
  animation: pcd-pulse 1.2s infinite;
}

@keyframes pcd-pulse {
  0% { box-shadow: 0 0 0 0 rgba(34, 211, 238, 0.5); }
  70% { box-shadow: 0 0 0 6px rgba(34, 211, 238, 0); }
  100% { box-shadow: 0 0 0 0 rgba(34, 211, 238, 0); }
}

.pcd-log {
  height: 190px;
  overflow-y: auto;
  padding: 10px 12px;
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
  font-size: 11.5px;
  line-height: 1.75;
  color: #a5f3fc;
}

.pcd-log-line {
  white-space: pre-wrap;
  word-break: break-all;
}

.pcd-log-tall {
  height: 52vh;
}

.pcd-log-empty {
  color: #475569;
}

/* ===== 分段日志（「接口不停机更新」三段式）：可折叠段（启动备份服务 / 主操作 / 关闭备份服务） ===== */
/* 不设 overflow:hidden —— 否则段头 sticky 吸附在不可滚动的段内滚动口上，吸顶失效 */
.pcd-phase {
  margin: 6px 0;
  border: 1px solid rgba(34, 211, 238, 0.18);
  border-radius: 8px;
  background: rgba(34, 211, 238, 0.04);
}

.pcd-phase-head {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 5px 10px;
  border: none;
  border-bottom: 1px solid rgba(34, 211, 238, 0.15);
  border-radius: 8px 8px 0 0;
  /* 吸顶：展开段内滚动查看日志时段头始终钉在日志区顶部（不透明底 = 面板 #0b1220 叠分段 4% 青）。
   * top 负偏移抵消 .pcd-log 的 padding-top(10px)：sticky 以内容区顶为基准，top:0 会在段头上方
   * 留出 10px 缝隙漏出滚过的日志行——改动 .pcd-log 内边距时需同步此处 */
  position: sticky;
  top: -10px;
  z-index: 2;
  background: #0c1a28;
  cursor: pointer;
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
  font-size: 11.5px;
  color: #67e8f9;
  text-align: left;
}

/* hover 同样用不透明色：吸顶状态下悬停也不能透出滚过的日志行 */
.pcd-phase-head:hover {
  background: #0e2938;
}

/* 收起态箭头旋转为朝右（交互语言同 pc-collapse-ico） */
.pcd-phase-arrow {
  font-size: 9px;
  color: #22d3ee;
  transition: transform 0.25s ease;
}

.pcd-phase-arrow.folded {
  transform: rotate(-90deg);
}

.pcd-phase-title {
  font-weight: 600;
  letter-spacing: 0.5px;
}

.pcd-phase-meta {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

/* 状态 / 耗时 / 行数 三列固定槽位：各段头纵向对齐（无徽标时段也占位，不挤压后两列） */
.pcd-phase-status {
  min-width: 58px;
  display: inline-flex;
  justify-content: flex-end;
  flex-shrink: 0;
}

.pcd-phase-count {
  color: #64748b;
  font-size: 10px;
  min-width: 44px;
  text-align: right;
  white-space: nowrap;
  flex-shrink: 0;
}

/* 分段耗时：运行中随心跳跳动，结束后定格（配色同日志面板状态文字） */
.pcd-phase-dur {
  color: #94a3b8;
  font-size: 10px;
  letter-spacing: 0.3px;
  min-width: 64px;
  text-align: right;
  white-space: nowrap;
  flex-shrink: 0;
}

/* 段状态徽标：配色与会话历史徽标（pcd-sess-st）一致 */
.pcd-phase-st {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 10px;
  font-weight: 600;
  padding: 1px 7px;
  border-radius: 999px;
}

.pcd-phase-st.live {
  background: rgba(37, 99, 235, 0.22);
  color: #93c5fd;
}

.pcd-phase-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
  animation: pcd-pulse 1.2s infinite;
}

.pcd-phase-st.ok {
  background: rgba(16, 185, 129, 0.16);
  color: #6ee7b7;
}

.pcd-phase-st.fail {
  background: rgba(239, 68, 68, 0.16);
  color: #fca5a5;
}

.pcd-phase-body {
  padding: 4px 10px 8px 24px;
  animation: pc-collapse-in 0.25s ease;
}

.pcd-log-status {
  margin-left: auto;
  color: #94a3b8;
  letter-spacing: 0.5px;
}

/** 服务日志查询弹窗：控制条（浅灰面板 + 白底控件分组） */
.pc-log-toolbar {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  padding: 10px;
  margin-bottom: 14px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  border-radius: 14px;
}

/* 数据源组：服务 + 行数 */
.pc-log-src {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.pc-log-svc {
  flex: 0 0 auto;
  width: 188px !important;
}

/* 行数分段控件：100 / 500 / 1k / 2k */
.pc-log-lines {
  display: inline-flex;
  gap: 2px;
  padding: 3px;
  background: #fff;
  border: 1px solid #dfe6ee;
  border-radius: 10px;
  flex-shrink: 0;
}

.pc-log-line-btn {
  height: 24px;
  min-width: 34px;
  padding: 0 9px;
  border: none;
  border-radius: 7px;
  background: transparent;
  color: #64748b;
  font-size: 11px;
  font-weight: 700;
  cursor: pointer;
  transition: all 0.15s ease;
}

.pc-log-line-btn:hover {
  color: #2563eb;
  background: #f0f7ff;
}

.pc-log-line-btn.active {
  background: linear-gradient(135deg, #3b82f6, #1d4ed8);
  color: #fff;
  box-shadow: 0 2px 8px rgba(37, 99, 235, 0.32);
}

/* 分组分隔线 */
.pc-log-sep {
  width: 1px;
  height: 22px;
  background: #e2e8f0;
  flex-shrink: 0;
}

.pc-log-filter {
  flex: 1;
  min-width: 200px;
}

/* 灰面板上的控件统一白底 */
.pc-log-toolbar .el-input__wrapper,
.pc-log-toolbar .el-select__wrapper {
  background: #fff;
}

.pc-log-filter-ico {
  width: 13px;
  height: 13px;
}

.pc-log-toolbar-ops {
  margin-left: auto;
  display: flex;
  gap: 8px;
  flex-shrink: 0;
}

/* 工具按钮：白底描边，悬停蓝色 */
.pc-log-tool {
  height: 32px;
  padding: 0 14px;
  border: 1px solid #dbe4f0;
  border-radius: 10px;
  background: #fff;
  color: #475569;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
  cursor: pointer;
  transition: all 0.15s ease;
}

.pc-log-tool:hover:not(:disabled) {
  border-color: #93c5fd;
  color: #2563eb;
  background: #f0f7ff;
}

.pc-log-tool:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

/* 跟踪进行中：蓝色实心 */
.pc-log-tool.follow.on {
  border-color: transparent;
  background: linear-gradient(135deg, #3b82f6, #1d4ed8);
  color: #fff;
  box-shadow: 0 3px 10px rgba(37, 99, 235, 0.35);
}

.pc-log-view {
  height: 460px;
  padding-top: 12px;
}

.pc-log-cmd {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ===== 远程服务器绑定弹窗（pssh-）===== */
.pssh-dlg .el-dialog {
  width: min(620px, 94vw) !important;
}

.pssh-header {
  background: linear-gradient(135deg, #475569 0%, #334155 60%, #1e293b 100%) !important;
}

.pssh-conn-row {
  display: flex;
  gap: 10px;
  margin-bottom: 12px;
}

.pssh-sel {
  flex: 1;
}

.pssh-hint {
  font-size: 12px;
  color: #8a94a6;
  padding: 8px 12px;
  border-radius: 10px;
  background: #f8fafc;
}

.pssh-hint.warn {
  color: #b45309;
  background: #fffbeb;
  border: 1px dashed #fde68a;
}

.pssh-browser {
  border: 1px solid #e2e8f0;
  border-radius: 12px;
  overflow: hidden;
}

.pssh-path-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px 12px;
  background: #f1f5f9;
  border-bottom: 1px solid #e2e8f0;
}

.pssh-up {
  width: 28px;
  height: 28px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  font-size: 14px;
  color: #475569;
}

.pssh-path {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  color: #475569;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pssh-mkdir {
  margin-left: auto;
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 28px;
  padding: 0 10px;
  border: 1px solid #cbd5e1;
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
  font-size: 12px;
  color: #475569;
  white-space: nowrap;
}

.pssh-mkdir svg {
  width: 13px;
  height: 13px;
}

.pssh-mkdir:hover:not(:disabled) {
  border-color: #94a3b8;
  color: #1e293b;
}

.pssh-mkdir:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.pssh-list {
  max-height: 280px;
  overflow-y: auto;
  padding: 6px;
}

.pssh-dir {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 7px 10px;
  border-radius: 8px;
  font-size: 12.5px;
  color: #334155;
  cursor: pointer;
  transition: background 0.12s;
}

.pssh-dir:hover {
  background: #f0f7ff;
}

.pssh-loading,
.pssh-empty {
  padding: 20px;
  text-align: center;
  font-size: 12px;
  color: #94a3b8;
}

.pssh-foot-hint {
  margin-right: auto;
  font-size: 11px;
  color: #7c8aa0;
  max-width: 280px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* ===== 解绑项目确认弹窗（pub-）===== */
.pub-dlg .el-dialog {
  width: min(480px, 94vw) !important;
}

/* 头部：暖灰渐变 */
.pub-header {
  background: linear-gradient(135deg, #64748b 0%, #475569 60%, #334155 100%) !important;
}

.pub-content {
  display: flex;
  align-items: flex-start;
  gap: 16px;
  padding: 4px 2px;
}

.pub-icon {
  width: 52px;
  height: 52px;
  flex-shrink: 0;
  border-radius: 16px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #64748b;
  background: #f1f5f9;
  border: 1px solid #e2e8f0;
}

.pub-icon svg {
  width: 24px;
  height: 24px;
}

.pub-text {
  flex: 1;
  min-width: 0;
}

.pub-title {
  font-size: 15px;
  font-weight: 700;
  color: #1f2d3d;
  margin-bottom: 10px;
}

.pub-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.pub-item {
  font-size: 12px;
  line-height: 1.6;
  display: flex;
  align-items: flex-start;
  gap: 6px;
}

.pub-item.ok {
  color: #059669;
}

.pub-item.warn {
  color: #b45309;
}

.pub-hint {
  margin-top: 12px;
  font-size: 11px;
  color: #94a3b8;
}

/* 确认按钮：暖灰渐变 */
.pub-confirm {
  background: linear-gradient(135deg, #64748b, #475569);
  color: #fff;
  box-shadow: 0 4px 14px rgba(71, 85, 105, 0.3);
}

.pub-confirm:hover {
  filter: brightness(1.08);
  transform: translateY(-1px);
  box-shadow: 0 6px 18px rgba(71, 85, 105, 0.4);
}

/* ===== 全链路日志查询弹窗（ptq-）===== */
/* 与服务日志弹窗（plg-dlg）同宽：覆盖 pc-dlg 的 640px 通用上限；
 * 另覆盖 styles.css 全局弹窗 84vh 上限与 8vh 边距（对方带 !important，这里须更高优先级才能生效） */
.ptq-dlg .el-dialog:not(.is-fullscreen) {
  width: min(960px, 94vw) !important;
  max-height: 92vh;
  margin-top: 4vh !important;
  margin-bottom: 16px !important;
}

/* 关键：覆盖 styles.css「弹窗体内部滚动」（overflow-y:auto 即外层滚动条来源）。
 * 本弹窗弹窗体禁滚，改为 flex 纵向布局，把剩余高度全部分给日志区 —— 全弹窗只有日志区一个滚动条 */
.ptq-dlg .el-dialog:not(.is-fullscreen) .el-dialog__body {
  overflow: hidden;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

/* 遮罩滚动容器禁滚：外层滚动条彻底不出现，只有日志区可滚 */
.ptq-dlg .el-overlay-dialog {
  overflow: hidden;
}

/* 头部：青色渐变（区别于其他弹窗） */
.ptq-header {
  background: linear-gradient(135deg, #06b6d4 0%, #0891b2 60%, #0e7490 100%) !important;
}

/* 搜索栏 */
.ptq-search-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 14px;
}

.ptq-input {
  flex: 1;
}

.ptq-input .el-input__wrapper {
  border-radius: 10px;
  box-shadow: 0 0 0 1px #bfdbfe inset;
}

.ptq-input .el-input__wrapper.is-focus {
  box-shadow: 0 0 0 1px #2563eb inset, 0 0 0 3px rgba(37, 99, 235, 0.12);
}

/* 汇总 */
.ptq-summary {
  font-size: 12px;
  color: #64748b;
  padding: 8px 12px;
  border-radius: 10px;
  background: #f8fafc;
  border: 1px solid #eef2f7;
  margin-bottom: 10px;
}

/* 弹窗体 flex 纵向布局：搜索栏/汇总自然高度，日志区占据并受限于剩余空间 */
.ptq-dlg .pcd-body {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}

/* 日志结果区：自然高度（条数少时不高撑），空间不足时收缩，由内部 .ptq-lines 滚动 */
.ptq-dlg .pcd-log-box {
  display: flex;
  flex-direction: column;
  flex: 0 1 auto;
  min-height: 0;
}

/* 结果区：每条日志 = 首行 + 异常堆栈；与服务日志控制台（.pc-log-view）同为 460px 高，
 * flex 允许在矮视口下收缩 —— 弹窗体禁滚，仅此日志区内部滚动 */
.ptq-lines {
  height: 460px;
  flex: 0 1 auto;
  min-height: 0;
  padding-top: 8px;
  /* 与日志弹窗同款深色控制台 */
  background: #0b1220;
  border: 1px solid #1e293b;
  border-radius: 10px;
}

/* 命中很多条时跳过屏外日志的渲染（高度按上次渲染尺寸记忆） */
.ptq-entry {
  content-visibility: auto;
  contain-intrinsic-size: auto 34px;
}

/* 首行：服务标签 + 原始日志首行 + 操作按钮 */
.ptq-head-row {
  padding-top: 4px;
  padding-bottom: 4px;
}

/* 固定宽度 + 居中：跨服务（oauth / gateway …）名长不同时正文起始列仍对齐，超长名截断省略（title 提示全名） */
.ptq-svc {
  flex-shrink: 0;
  width: 72px;
  text-align: center;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  padding: 0 7px;
  box-sizing: border-box;
  border-radius: 5px;
  background: rgba(45, 212, 191, 0.12);
  color: #5eead4;
  font-size: 10.5px;
  line-height: 18px;
}

/* 首行右侧操作按钮组：纵排（复制在上、展开/收起堆栈在下面），贴右对齐；
   行内基线对齐会使按钮组贴到行顶，这里整体在行内垂直居中 */
.ptq-acts {
  flex-shrink: 0;
  align-self: center;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
}

/* 深色控制台内的小操作按钮（展开/收起堆栈、复制、全部展开/收起） */
.ptq-act {
  flex-shrink: 0;
  align-self: center;
  height: 22px;
  padding: 0 8px;
  border: 1px solid #26364d;
  border-radius: 6px;
  background: rgba(148, 163, 184, 0.06);
  color: #8ea2bd;
  font-size: 11px;
  white-space: nowrap;
  cursor: pointer;
  transition: all 0.15s ease;
}

/* 纵排组内的按钮取消行内垂直居中（align-self 会覆盖组的右对齐），改为贴右 */
.ptq-acts .ptq-act {
  align-self: flex-end;
}

/* 堆栈已展开时的开关按钮：与悬停同款高亮指示展开状态（尺寸不变，仍与复制按钮一致） */
.ptq-acts .ptq-act.is-open {
  color: #7dd3fc;
  border-color: #3b82f6;
  background: rgba(59, 130, 246, 0.16);
}

.ptq-act:hover {
  color: #e2e8f0;
  border-color: #3b82f6;
  background: rgba(59, 130, 246, 0.16);
}

/* 异常堆栈 / 多行消息正文：缩进到首行文本下方，左侧竖线标明归属上一行日志 */
.ptq-stack {
  margin: 0 12px 8px 44px;
  padding: 4px 8px;
  border-left: 2px solid #1e3a5f;
  border-radius: 0 6px 6px 0;
  background: rgba(148, 163, 184, 0.04);
  font-size: 11px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;
}

.ptq-l {
  color: #9fb1c9;
}

.ptq-l.is-frame {
  color: #6f829c;
}

/* 项目自身代码的堆栈帧 */
.ptq-l.is-frame.is-own {
  color: #7dd3fc;
  font-weight: 600;
}

/* 异常首行 */
.ptq-l.is-ex {
  color: #e2e8f0;
  font-weight: 600;
}

/* Caused by / Suppressed：真正的根因 */
.ptq-l.is-cause {
  color: #fcd34d;
  font-weight: 700;
}

.ptq-l.is-more {
  color: #55688a;
  font-style: italic;
}

.ptq-l.is-note {
  color: #fcd34d;
}

/* 底部信息 */
.ptq-foot-info {
  margin-right: auto;
  font-size: 11.5px;
  color: #7c8aa0;
}

/* ===== 互斥切换确认弹窗（pmx-）===== */
.pmx-dlg .el-dialog {
  width: min(560px, 94vw) !important;
}

/* 头部：琥珀警示渐变 */
.pmx-header {
  background: linear-gradient(135deg, #f59e0b 0%, #d97706 70%, #b45309 100%) !important;
}

.pmx-desc {
  font-size: 13px;
  line-height: 1.8;
  color: #334155;
  padding: 2px 2px 0;
}

/* 左右卡 + 中间箭头 */
.pmx-flow {
  display: flex;
  align-items: stretch;
  gap: 10px;
  margin-top: 14px;
}

.pmx-card {
  flex: 1;
  min-width: 0;
  border-radius: 13px;
  padding: 12px 13px;
  border: 1px solid transparent;
}

.pmx-card.stop {
  background: #fef5f3;
  border-color: #f8d9d2;
}

.pmx-card.start {
  background: #f1faf6;
  border-color: #cdeee0;
}

.pmx-card-head {
  display: flex;
  align-items: center;
  gap: 7px;
  flex-wrap: wrap;
}

.pmx-card-title {
  font-size: 12.5px;
  font-weight: 700;
  color: #1f2d3d;
}

.pmx-card-tag {
  margin-left: auto;
  font-size: 10px;
  font-weight: 600;
  padding: 1px 8px;
  border-radius: 999px;
  white-space: nowrap;
}

.pmx-card.stop .pmx-card-tag {
  color: #b91c1c;
  background: #fee2e2;
}

.pmx-card.start .pmx-card-tag {
  color: #047857;
  background: #d1fae5;
}

.pmx-card-dot {
  width: 22px;
  height: 22px;
  flex-shrink: 0;
  border-radius: 7px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.pmx-card-dot.stop {
  background: #fee2e2;
  color: #dc2626;
}

.pmx-card-dot.start {
  background: #d1fae5;
  color: #059669;
}

.pmx-card-dot i {
  display: none;
}

/* 将被关闭的服务清单 */
.pmx-list {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.pmx-item {
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 5px 9px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.75);
  font-size: 12px;
  color: #7c2d2d;
  border: 1px solid rgba(248, 217, 210, 0.7);
}

.pmx-item-dot {
  width: 6px;
  height: 6px;
  flex-shrink: 0;
  border-radius: 50%;
  background: #ef4444;
  box-shadow: 0 0 0 3px rgba(239, 68, 68, 0.15);
}

.pmx-item-dot.run {
  background: #10b981;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.16);
}

/* 即将启动的目标 */
.pmx-start-name {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 7px;
  padding: 7px 9px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.75);
  font-size: 12.5px;
  font-weight: 700;
  color: #065f46;
  border: 1px solid rgba(205, 238, 224, 0.9);
}

/* 中间箭头 */
.pmx-arrow {
  align-self: center;
  flex-shrink: 0;
  width: 34px;
  height: 34px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #d97706;
  background: #fffbeb;
  border: 1px solid #fde68a;
  box-shadow: 0 2px 8px rgba(217, 119, 6, 0.18);
}

.pmx-arrow svg {
  width: 16px;
  height: 16px;
}

.pmx-hint {
  margin-top: 12px;
  font-size: 10.5px;
  color: #94a3b8;
  text-align: center;
}

/* 确认按钮：琥珀渐变 */
.pmx-confirm {
  background: linear-gradient(135deg, #fbbf24, #d97706);
  color: #fff;
  box-shadow: 0 4px 14px rgba(217, 119, 6, 0.35);
}

.pmx-confirm:hover {
  filter: brightness(1.05);
  transform: translateY(-1px);
  box-shadow: 0 6px 18px rgba(217, 119, 6, 0.45);
}

/* 窄窗：左右卡纵向排列，箭头旋转 */
@media (max-width: 620px) {
  .pmx-flow {
    flex-direction: column;
  }

  .pmx-arrow {
    transform: rotate(90deg);
    align-self: center;
  }
}

/* ===== 面板收起/展开 ===== */
.pc-collapse-btn {
  flex-shrink: 0;
}

.pc-collapse-ico {
  width: 15px;
  height: 15px;
  transition: transform 0.25s ease;
}

/* 展开态箭头朝下；收起后旋转变为朝右 */
.pc-collapse-ico.folded {
  transform: rotate(-90deg);
}

/* 展开时内容轻微下滑淡入 */
.pc-collapse-body {
  animation: pc-collapse-in 0.25s ease;
}

@keyframes pc-collapse-in {
  from {
    opacity: 0;
    transform: translateY(-4px);
  }
  to {
    opacity: 1;
    transform: none;
  }
}

/* 注册 --p（环形仪表弧长百分比），使 conic-gradient 里的 var(--p) 可参与 transition 动画 */
@property --p {
  syntax: '<number>';
  inherits: false;
  initial-value: 0;
}

/* ===== 服务日志弹窗（plg-）：品牌头部 + 等级着色控制台 ===== */
/* 日志弹窗加宽（覆盖 pc-dlg 的 640px 通用上限；控制条单行所需）；
 * 另覆盖 styles.css 全局弹窗 84vh 上限与 8vh 边距（对方带 !important，这里须更高优先级才能生效），
 * 与全链路日志弹窗（ptq-dlg）同规格 */
.plg-dlg .el-dialog:not(.is-fullscreen) {
  width: min(960px, 94vw) !important;
  max-height: 92vh;
  margin-top: 4vh !important;
  margin-bottom: 16px !important;
}

/* 关键：覆盖 styles.css「弹窗体内部滚动」（overflow-y:auto 即外层滚动条来源）。
 * 本弹窗弹窗体禁滚，改为 flex 纵向布局 —— 全弹窗只有日志控制台一个滚动条 */
.plg-dlg .el-dialog:not(.is-fullscreen) .el-dialog__body {
  overflow: hidden;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

/* 遮罩滚动容器禁滚：外层滚动条彻底不出现 */
.plg-dlg .el-overlay-dialog {
  overflow: hidden;
}

/* 弹窗体 flex 纵向布局：控制条自然高度，日志结果区占据并受限于剩余空间 */
.plg-dlg .pcd-body {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-height: 0;
}

.plg-dlg .pcd-log-box {
  display: flex;
  flex-direction: column;
  flex: 0 1 auto;
  min-height: 0;
}

/* 日志控制台：固定 460px，矮视口下随弹窗收缩，仅自身内部滚动 */
.plg-dlg .pc-log-view {
  height: 460px;
  flex: 0 1 auto;
  min-height: 0;
}

/* 服务下拉：选中项前的品牌色圆点（el-select prefix） */
.pc-log-toolbar .el-select__prefix {
  display: inline-flex;
  align-items: center;
}

.plg-sel-dot {
  display: inline-block;
  width: 9px;
  height: 9px;
  border-radius: 50%;
  margin-right: 3px;
  box-shadow: 0 0 0 2px rgba(255, 255, 255, 0.55);
}

/* 服务下拉选项：品牌圆点 + 名称 + 运行状态（popper 挂 body，走全局样式） */
.plg-svc-popper .el-select-dropdown__item {
  display: flex;
  align-items: center;
}

.plg-opt {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  min-width: 0;
}

.plg-opt-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex-shrink: 0;
  box-shadow: 0 0 0 2px rgba(255, 255, 255, 0.6);
}

.plg-opt .mono-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.plg-opt em {
  margin-left: auto;
  font-style: normal;
  font-size: 10px;
  font-weight: 600;
  color: #94a3b8;
  flex-shrink: 0;
  padding-left: 12px;
}

.plg-opt em.run {
  color: #059669;
}

/* 品牌化头部：背景色来自 logHeaderStyle 内联（服务卡片同款渐变） */
.plg-header {
  box-shadow: inset 0 -1px 0 rgba(255, 255, 255, 0.14);
}

/* LIVE 徽标（跟踪中呼吸闪烁） */
.plg-live {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  flex-shrink: 0;
  padding: 1.5px 9px;
  border-radius: 999px;
  background: rgba(34, 211, 238, 0.13);
  border: 1px solid rgba(34, 211, 238, 0.38);
  color: #67e8f9;
  font-size: 10px;
  font-weight: 800;
  letter-spacing: 1.5px;
}

.plg-live i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #22d3ee;
  animation: plg-pulse 1.4s ease infinite;
}

@keyframes plg-pulse {
  0%,
  100% {
    box-shadow: 0 0 0 0 rgba(34, 211, 238, 0.55);
  }
  60% {
    box-shadow: 0 0 0 5px rgba(34, 211, 238, 0);
  }
}

/* 等级统计条：可点击的等级快捷过滤 */
.plg-levels {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  padding: 7px 12px;
  background: rgba(255, 255, 255, 0.02);
  border-bottom: 1px solid #1e293b;
}

.plg-chip {
  padding: 2.5px 10px;
  border-radius: 999px;
  border: 1px solid transparent;
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.5px;
  cursor: pointer;
  transition: all 0.15s ease;
}

.plg-chip.err {
  color: #fda4af;
  background: rgba(244, 63, 94, 0.1);
  border-color: rgba(244, 63, 94, 0.32);
}

.plg-chip.err:hover,
.plg-chip.err.active {
  background: #f43f5e;
  border-color: #f43f5e;
  color: #fff;
  box-shadow: 0 0 14px rgba(244, 63, 94, 0.45);
}

.plg-chip.warn {
  color: #fcd34d;
  background: rgba(245, 158, 11, 0.1);
  border-color: rgba(245, 158, 11, 0.32);
}

.plg-chip.warn:hover,
.plg-chip.warn.active {
  background: #f59e0b;
  border-color: #f59e0b;
  color: #fff;
  box-shadow: 0 0 14px rgba(245, 158, 11, 0.45);
}

.plg-chip.info {
  color: #7dd3fc;
  background: rgba(14, 165, 233, 0.1);
  border-color: rgba(14, 165, 233, 0.32);
}

.plg-chip.info:hover,
.plg-chip.info.active {
  background: #0ea5e9;
  border-color: #0ea5e9;
  color: #fff;
  box-shadow: 0 0 14px rgba(14, 165, 233, 0.45);
}

.plg-chip.debug {
  color: #a9b7cc;
  background: rgba(148, 163, 184, 0.14);
  border-color: rgba(148, 163, 184, 0.42);
}

.plg-chip.debug:hover,
.plg-chip.debug.active {
  background: #64748b;
  border-color: #64748b;
  color: #fff;
  box-shadow: 0 0 14px rgba(100, 116, 139, 0.45);
}

.plg-levels-hint {
  margin-left: auto;
  font-size: 10px;
  color: #475569;
  white-space: nowrap;
}

/* 日志行：行号 + 容器前缀 + 等级着色正文 */
.plg-row {
  display: flex;
  align-items: baseline;
  gap: 10px;
  padding: 2px 12px 2px 0;
  border-radius: 6px;
  transition: background 0.12s ease;
}

.plg-row:hover {
  background: rgba(148, 163, 184, 0.09);
}

.plg-row.has-error {
  background: rgba(244, 63, 94, 0.06);
}

.plg-row.has-error:hover {
  background: rgba(244, 63, 94, 0.11);
}

.plg-no {
  flex-shrink: 0;
  width: 44px;
  text-align: right;
  color: #33415a;
  font-size: 10.5px;
  user-select: none;
}

.plg-prefix {
  flex-shrink: 0;
  max-width: 170px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  color: #55688a;
}

.plg-text {
  flex: 1;
  min-width: 0;
  white-space: pre-wrap;
  word-break: break-all;
  color: #b6c5d9;
}

/* 关键字命中高亮 */
.plg-hit {
  background: rgba(250, 204, 21, 0.22);
  color: #fde047;
  border-radius: 2px;
  padding: 0 2px;
  font-weight: 700;
}

.plg-text.lv-error {
  color: #fda4af;
}

.plg-text.lv-warn {
  color: #fcd34d;
}

.plg-text.lv-info {
  color: #7dd3fc;
}

.plg-text.lv-debug {
  color: #7f91ab;
}

/* 深色控制台滚动条 */
.pc-log-view::-webkit-scrollbar {
  width: 10px;
  height: 10px;
}

.pc-log-view::-webkit-scrollbar-thumb {
  background: #2c3a58;
  border-radius: 8px;
  border: 2px solid #0b1220;
}

.pc-log-view::-webkit-scrollbar-thumb:hover {
  background: #41537a;
}

.pc-log-view::-webkit-scrollbar-track,
.pc-log-view::-webkit-scrollbar-corner {
  background: transparent;
}

/* 空态 / 加载态 / 错误态 */
.plg-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 10px;
  height: 100%;
  min-height: 180px;
  color: #546a8a;
  font-size: 12px;
}

.plg-empty-ico {
  width: 32px;
  height: 32px;
  opacity: 0.45;
}

.plg-error {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  margin: 12px;
  padding: 14px 16px;
  border-radius: 12px;
  background: rgba(244, 63, 94, 0.08);
  border: 1px solid rgba(244, 63, 94, 0.28);
  color: #fda4af;
  font-size: 12.5px;
  line-height: 1.7;
}

.plg-error svg {
  width: 17px;
  height: 17px;
  flex-shrink: 0;
  margin-top: 1px;
}

/* 页脚：左侧说明 + 右侧关闭 */
.plg-footer {
  justify-content: space-between;
  align-items: center;
}

.plg-foot-hint {
  font-size: 11.5px;
  color: #7c8aa0;
  letter-spacing: 0.3px;
}

/** 环境设置弹窗（pev-）：进度总览 + 搜索筛选 + 分组卡片 */
/* 加载/错误/空状态 */
.pev-state {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 9px;
  padding: 44px 0;
  color: #8a94a6;
  font-size: 13px;
}

.pev-state.error {
  color: #dc2626;
}

.pev-state-ico {
  font-size: 17px;
}

/* 旋转指示（日志弹窗空态也复用） */
.pc-env-spin,
.pc-env-act-spin {
  width: 15px;
  height: 15px;
  flex-shrink: 0;
  border-radius: 50%;
  border: 2px solid rgba(37, 99, 235, 0.18);
  border-top-color: #2563eb;
  animation: pc-env-rotate 0.7s linear infinite;
}

.pc-env-act-spin {
  width: 13px;
  height: 13px;
  border-color: rgba(255, 255, 255, 0.35);
  border-top-color: #fff;
}

@keyframes pc-env-rotate {
  to {
    transform: rotate(360deg);
  }
}

/* 弹窗加宽（覆盖 pc-dlg 的 640px 通用上限） */
.pev-dlg .el-dialog {
  width: min(780px, 94vw) !important;
}

/* ===== 分节 Tab：environment_variable.json 一级属性切换 ===== */
/* ===== 初始化镜像弹窗（pim-）：镜像行 + 存在状态 + 构建按钮 ===== */
.pim-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.pim-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 14px;
  border: 1px solid #eef2f7;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 1px 2px rgba(31, 45, 61, 0.03);
}

.pim-row.miss,
.pim-row:not(.ok) {
  background: #fffdf7;
  border-color: #f1e5c0;
  border-style: dashed;
}

.pim-row.ok {
  background: #f8fdf9;
  border-color: #d3f0dd;
}

.pim-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.pim-name {
  font-size: 13px;
  font-weight: 700;
  color: #1f2d3d;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pim-dir {
  font-size: 11px;
  color: #94a3b8;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pim-tag {
  flex-shrink: 0;
  padding: 2px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
}

.pim-tag.ok {
  color: #059669;
  background: #ecfdf5;
}

.pim-tag.miss {
  color: #d97706;
  background: #fffbeb;
}

.pim-build {
  flex-shrink: 0;
  height: 30px;
  padding: 0 14px;
  border: none;
  border-radius: 9px;
  background: linear-gradient(135deg, #fbbf24, #d97706);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(217, 119, 6, 0.28);
  transition: all 0.15s ease;
}

.pim-build:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 4px 10px rgba(217, 119, 6, 0.4);
}

.pim-build:disabled {
  opacity: 0.6;
  cursor: default;
}

/* 强制重新构建按钮：镜像已存在时展示，绿色区分于首次构建的琥珀色 */
.pim-build.force {
  background: linear-gradient(135deg, #34d399, #059669);
  box-shadow: 0 2px 8px rgba(5, 150, 105, 0.28);
}

.pim-build.force:hover:not(:disabled) {
  box-shadow: 0 4px 10px rgba(5, 150, 105, 0.4);
}

/* ===== Maven 配置弹窗：信息横幅 + 代码编辑器卡（行号 / XML 校验 / 状态栏） ===== */
.pmc-banner {
  display: flex;
  flex-direction: column;
  gap: 7px;
  padding: 11px 14px;
  border-radius: 12px;
  background: linear-gradient(135deg, #eff6ff 0%, #f0f9ff 100%);
  border: 1px solid #dbeafe;
  margin-bottom: 12px;
}

.pmc-banner-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  min-width: 0;
}

.pmc-ver {
  padding: 4px 12px;
  border-radius: 999px;
  background: #fff;
  border: 1px solid #dbeafe;
  color: #1d4ed8;
  font-size: 11.5px;
  font-weight: 700;
  white-space: nowrap;
  box-shadow: 0 1px 3px rgba(37, 99, 235, 0.1);
}

/* Docker 弹窗：运行平台胶囊 */
.pmc-plat {
  padding: 4px 12px;
  border-radius: 999px;
  background: #eff6ff;
  border: 1px solid #dbeafe;
  color: #475569;
  font-size: 11px;
  font-weight: 600;
  white-space: nowrap;
}

.pmc-home {
  min-width: 0;
  flex: 1 1 200px;
  padding: 4px 10px;
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.75);
  border: 1px solid #e3edfb;
  color: #475569;
  font-size: 11.5px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pmc-file {
  min-width: 0;
  flex: 1 1 200px;
  padding: 4px 10px;
  border-radius: 8px;
  background: #f0fdfa;
  border: 1px solid #ccfbf1;
  color: #0f766e;
  font-size: 11px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pmc-miss {
  padding: 3px 10px;
  border-radius: 999px;
  background: #fffbeb;
  border: 1px dashed #fde68a;
  color: #b45309;
  font-size: 10.5px;
  font-weight: 600;
  white-space: nowrap;
}

/* 编辑器卡 */
.pmc-editor-card {
  border: 1px solid #dbe4f0;
  border-radius: 13px;
  overflow: hidden;
  background: #fff;
  box-shadow: 0 3px 12px rgba(15, 30, 48, 0.05);
}

.pmc-editor-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 13px;
  background: linear-gradient(180deg, #f8fafc, #f1f5f9);
  border-bottom: 1px solid #e6edf5;
}

.pmc-dots {
  display: inline-flex;
  gap: 6px;
  flex-shrink: 0;
}

.pmc-dots i {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}

.pmc-dots i:nth-child(1) { background: #f87171; }
.pmc-dots i:nth-child(2) { background: #fbbf24; }
.pmc-dots i:nth-child(3) { background: #34d399; }

.pmc-editor-file {
  font-size: 12px;
  font-weight: 700;
  color: #334155;
}

.pmc-check {
  margin-left: auto;
  padding: 2px 10px;
  border-radius: 999px;
  font-size: 10.5px;
  font-weight: 700;
  white-space: nowrap;
}

.pmc-check.ok {
  color: #059669;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
}

.pmc-check.bad {
  color: #dc2626;
  background: #fef2f2;
  border: 1px solid #fecaca;
}

/* 行号槽 + 编辑区：行高严格一致（20px）保证对齐 */
.pmc-editor-wrap {
  display: flex;
  height: 44vh;
  min-height: 260px;
  max-height: 420px;
}

.pmc-gutter {
  width: 46px;
  flex-shrink: 0;
  overflow: hidden;
  padding: 10px 0;
  text-align: right;
  background: #f8fafc;
  border-right: 1px solid #eef2f7;
  color: #a8b6c8;
  font-size: 11.5px;
  line-height: 20px;
  user-select: none;
}

.pmc-gutter span {
  display: block;
  padding-right: 12px;
}

.pmc-area {
  flex: 1;
  min-width: 0;
  padding: 10px 14px;
  border: none;
  outline: none;
  resize: none;
  background: #fff;
  color: #1f2d3d;
  font-size: 12px;
  line-height: 20px;
  white-space: pre;
  overflow: auto;
  tab-size: 2;
}

.pmc-area::placeholder {
  color: #b6c2d4;
}

.pmc-status {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  flex-wrap: wrap;
  padding: 7px 13px;
  background: #f8fafc;
  border-top: 1px solid #eef2f7;
  color: #94a3b8;
  font-size: 10.5px;
}

/* ===== JVM 参数调优弹窗 ===== */
/* 弹窗体：比常规配置弹窗更宽，参数卡描述更从容；顶部一抹蓝调渐变 */
.pjvm-dlg .el-dialog {
  width: min(860px, 94vw) !important;
  margin-top: 4vh !important;
  margin-bottom: 4vh !important;
}

/* 92vh 高度上限：提升特异性压过全局 styles.css 的 .el-dialog:not(.is-fullscreen){max-height:84vh} */
.el-overlay.pjvm-dlg .el-dialog {
  max-height: 92vh;
}

.pjvm-dlg .pcd-body {
  background: linear-gradient(180deg, #fafcff 0%, #ffffff 180px);
}

.pjvm-dlg .pcd-header {
  padding: 13px 20px;
}

.pjvm-dlg .pcd-header-icon {
  width: 40px;
  height: 40px;
  border-radius: 12px;
  font-size: 19px;
}

.pjvm-dlg .pcd-body {
  padding: 12px 20px 7px;
}

/* 仪表盘横幅：白卡 + 光斑装饰 + 构成环形图 + 图例 */
.pjvm-hero {
  position: relative;
  display: flex;
  align-items: center;
  gap: 15px;
  padding: 12px 16px;
  border-radius: 15px;
  background: linear-gradient(135deg, #ffffff 0%, #f5f8ff 55%, #eef4ff 100%);
  border: 1px solid #e2eaf6;
  box-shadow: 0 2px 10px rgba(15, 30, 48, 0.05), inset 0 1px 0 #fff;
  margin-bottom: 11px;
  overflow: hidden;
}

.pjvm-hero-glow {
  position: absolute;
  border-radius: 50%;
  filter: blur(28px);
  pointer-events: none;
}

.pjvm-hero-glow.g1 {
  width: 150px;
  height: 150px;
  right: -34px;
  top: -64px;
  background: rgba(96, 165, 250, 0.22);
}

.pjvm-hero-glow.g2 {
  width: 120px;
  height: 120px;
  left: 108px;
  bottom: -70px;
  background: rgba(167, 139, 250, 0.16);
}

.pjvm-donut {
  width: 78px;
  height: 78px;
  flex-shrink: 0;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 8px 22px -8px rgba(37, 99, 235, 0.45), 0 0 0 4px rgba(255, 255, 255, 0.7);
}

.pjvm-donut-core {
  width: 56px;
  height: 56px;
  border-radius: 50%;
  background: #fff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  box-shadow: inset 0 1px 3px rgba(16, 24, 40, 0.08);
}

.pjvm-donut-val {
  font-size: 13.5px;
  font-weight: 800;
  color: #0f1e30;
  letter-spacing: -0.4px;
  line-height: 1.1;
}

.pjvm-donut-cap {
  font-size: 9px;
  font-weight: 600;
  color: #8a94a6;
  margin-top: 1px;
}

.pjvm-hero-main {
  position: relative;
  min-width: 0;
  flex: 1;
}

.pjvm-hero-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13.5px;
  font-weight: 800;
  color: #1f2d3d;
  margin-bottom: 6px;
}

.pjvm-tag {
  display: inline-flex;
  align-items: center;
  padding: 2px 11px;
  border-radius: 999px;
  background: #ecfdf5;
  border: 1px solid #bbf7d0;
  color: #059669;
  font-size: 10.5px;
  font-weight: 700;
  white-space: nowrap;
}

.pjvm-tag.bad {
  background: #fef2f2;
  border-color: #fecaca;
  color: #b91c1c;
  animation: pjvm-pulse 1.4s ease infinite;
}

@keyframes pjvm-pulse {
  0%, 100% { box-shadow: 0 0 0 0 rgba(239, 68, 68, 0.25); }
  50% { box-shadow: 0 0 0 5px rgba(239, 68, 68, 0); }
}

/* 图例：彩色圆点 + 名称 + 取值 + 占比 */
.pjvm-legend {
  display: flex;
  align-items: center;
  gap: 6px 10px;
  flex-wrap: wrap;
  margin-bottom: 5px;
}

.pjvm-legend-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 10.5px;
  font-weight: 600;
  color: #475569;
  white-space: nowrap;
}

.pjvm-legend-item b {
  font-size: 11.5px;
  font-weight: 800;
  color: #1f2d3d;
}

.pjvm-legend-item em {
  font-style: normal;
  font-size: 9.5px;
  font-weight: 600;
  color: #8a94a6;
}

.pjvm-legend-dot {
  width: 9px;
  height: 9px;
  border-radius: 3px;
  flex-shrink: 0;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.2);
}

/* 线程栈图例：内联线程数输入，实时按 线程数 × Xss 预估 */
.pjvm-legend-threads {
  gap: 5px;
}

.pjvm-threads-input {
  width: 46px;
  height: 21px;
  padding: 0 6px;
  border: 1px solid #d6dfeb;
  border-radius: 7px;
  background: #fff;
  font-size: 11px;
  font-weight: 700;
  color: #0f172a;
  text-align: right;
  outline: none;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.pjvm-threads-input:focus {
  border-color: #60a5fa;
  box-shadow: 0 0 0 3px rgba(96, 165, 250, 0.18);
}

.pjvm-threads-input::placeholder {
  color: #b6c2d4;
  font-weight: 500;
}

.pjvm-threads-input::-webkit-outer-spin-button,
.pjvm-threads-input::-webkit-inner-spin-button {
  -webkit-appearance: none;
  margin: 0;
}

.pjvm-threads-input[type='number'] {
  -moz-appearance: textfield;
  appearance: textfield;
}

.pjvm-hero-sub {
  font-size: 10.8px;
  color: #76839a;
  line-height: 1.55;
}

/* 推荐方案：一键套用模板 */
.pjvm-presets {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 8px;
}

.pjvm-presets-label {
  font-size: 11.5px;
  font-weight: 700;
  color: #94a3b8;
  letter-spacing: 0.5px;
  white-space: nowrap;
}

.pjvm-presets-row {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}

.pjvm-preset {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 13px;
  border-radius: 999px;
  border: 1px solid #dbe4f0;
  background: #fff;
  font-size: 12px;
  font-weight: 600;
  color: #475569;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.16s ease;
}

.pjvm-preset em {
  font-style: normal;
  padding: 1px 7px;
  border-radius: 999px;
  background: #f1f5f9;
  font-size: 10.5px;
  font-weight: 700;
  color: #64748b;
  transition: all 0.16s ease;
}

.pjvm-preset:hover {
  transform: translateY(-1px);
  border-color: #93c5fd;
  color: #2563eb;
  background: #f0f7ff;
  box-shadow: 0 4px 10px rgba(37, 99, 235, 0.12);
}

.pjvm-preset.active {
  border-color: #2563eb;
  color: #1d4ed8;
  background: linear-gradient(135deg, #eff6ff, #dbeafe);
  box-shadow: 0 3px 9px rgba(37, 99, 235, 0.18);
}

.pjvm-preset.active em {
  background: #2563eb;
  color: #fff;
}

/* 参数清单：两列卡片网格，GC 行横跨，逐卡入场 */
.pjvm-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
  margin-bottom: 8px;
}

.pjvm-item {
  display: flex;
  flex-direction: column;
  padding: 8px 12px 7px;
  border: 1px solid #dbe4f0;
  border-radius: 14px;
  background: #fff;
  box-shadow: 0 2px 8px rgba(15, 30, 48, 0.04);
  transition: border-color 0.16s ease, box-shadow 0.16s ease, transform 0.16s ease, opacity 0.16s ease;
  animation: pjvm-in 0.35s cubic-bezier(0.25, 0.8, 0.35, 1) both;
}

@keyframes pjvm-in {
  from {
    opacity: 0;
    transform: translateY(8px) scale(0.985);
  }
  to {
    opacity: 1;
    transform: none;
  }
}

.pjvm-item:hover {
  transform: translateY(-2px);
  border-color: #93c5fd;
  box-shadow: 0 8px 20px -6px rgba(37, 99, 235, 0.18);
}

.pjvm-item.off {
  opacity: 0.55;
}

.pjvm-item.off .pjvm-ico {
  filter: grayscale(1);
}

.pjvm-item.off:hover {
  transform: none;
  border-color: #dbe4f0;
  box-shadow: 0 2px 8px rgba(15, 30, 48, 0.04);
}

/* Xms 大于 Xmx：对应卡片红色描边提醒 */
.pjvm-item.warn {
  border-color: #fca5a5;
  box-shadow: 0 0 0 3px rgba(239, 68, 68, 0.08);
}

.pjvm-item-top {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.pjvm-ico {
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  border-radius: 11px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 16px;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.8), 0 2px 5px rgba(15, 30, 48, 0.08);
}

.pjvm-item-name {
  flex-shrink: 0;
  font-size: 12.5px;
  font-weight: 800;
  color: #1e293b;
  line-height: 1.25;
  white-space: nowrap;
}

.pjvm-pause-warn {
  display: inline-block;
  padding: 1px 9px;
  border-radius: 7px;
  background: #fff7ed;
  border: 1px dashed #fdba74;
  color: #c2410c;
  font-size: 10.5px;
  font-weight: 700;
}

.pjvm-item-flag {
  display: inline-block;
  margin-right: 6px;
  padding: 0.5px 7px;
  border-radius: 6px;
  background: #eff6ff;
  border: 1px solid #dbeafe;
  color: #1d4ed8;
  font-size: 10px;
  font-weight: 600;
  white-space: nowrap;
  vertical-align: 1px;
}

.pjvm-item-desc {
  margin-top: 5px;
  min-height: 33px;
  font-size: 10.8px;
  color: #64748b;
  line-height: 1.48;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* 开关：原生 checkbox 藏起来，滑块自己画 */
.pjvm-item-switch {
  flex-shrink: 0;
  display: inline-flex;
  cursor: pointer;
  padding: 4px;
  /* -4px 外扩点击热区；左 auto 把开关统一推到行尾（含无输入控件的内存预触卡） */
  margin: -4px;
  margin-left: auto;
  border-radius: 999px;
}

.pjvm-item-switch input {
  position: absolute;
  opacity: 0;
  pointer-events: none;
}

.pjvm-item-switch input:focus-visible + .pjvm-switch-track {
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.25);
}

.pjvm-switch-track {
  display: block;
  width: 34px;
  height: 19px;
  border-radius: 999px;
  background: #cbd5e1;
  position: relative;
  transition: background 0.16s ease;
}

.pjvm-switch-dot {
  position: absolute;
  top: 2px;
  left: 2px;
  width: 15px;
  height: 15px;
  border-radius: 50%;
  background: #fff;
  box-shadow: 0 1px 3px rgba(15, 30, 48, 0.3);
  transition: transform 0.16s ease;
}

.pjvm-item-switch input:checked + .pjvm-switch-track {
  background: linear-gradient(135deg, #34d399, #10b981);
  box-shadow: 0 2px 6px rgba(16, 185, 129, 0.35);
}

.pjvm-item-switch input:checked + .pjvm-switch-track .pjvm-switch-dot {
  transform: translateX(15px);
}

/* 数值 + 单位融合组合框（名称行内右侧，margin-left:auto 右贴开关前） */
.pjvm-inputgrp {
  display: flex;
  align-items: stretch;
  flex: 0 1 168px;
  min-width: 132px;
  border: 1px solid #d6dfeb;
  border-radius: 11px;
  background: #f8fafc;
  overflow: hidden;
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}

.pjvm-inputgrp:focus-within {
  border-color: #60a5fa;
  background: #fff;
  box-shadow: 0 0 0 3px rgba(96, 165, 250, 0.18);
}

.pjvm-num {
  flex: 1 1 auto;
  width: 100%;
  min-width: 0;
  padding: 6px 9px;
  border: none;
  background: transparent;
  font-size: 13.5px;
  font-weight: 800;
  color: #0f172a;
  text-align: right;
  outline: none;
}

.pjvm-num:disabled {
  opacity: 0.55;
}

.pjvm-num::-webkit-outer-spin-button,
.pjvm-num::-webkit-inner-spin-button {
  -webkit-appearance: none;
  margin: 0;
}

.pjvm-num[type='number'] {
  -moz-appearance: textfield;
  appearance: textfield;
}

/* 组合框内的单位下拉定宽：提升特异性压过全局 .pc-dlg .el-select { width:100% } */
.pjvm-inputgrp .pjvm-unit-sel {
  flex: 0 0 60px;
  width: 60px;
}

/* 毫秒参数（GC 停顿目标）的固定单位后缀 */
.pjvm-unit-fix {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  padding: 0 10px;
  background: #eef2f7;
  border-left: 1px solid #e2e8f0;
  font-size: 11px;
  font-weight: 800;
  color: #64748b;
}

.pjvm-unit-sel .el-select__wrapper {
  box-shadow: none;
  border-radius: 0;
  background: #eef2f7;
  min-height: 32px;
  font-weight: 800;
  font-size: 12px;
}

.pjvm-unit-sel .el-select__wrapper.is-disabled {
  background: #eef2f7;
}

.pjvm-unit-sel .el-select__caret {
  color: #94a3b8;
}

/* GC 选择器：占满名称与开关之间的剩余宽度 */
.pjvm-sel {
  flex: 1 1 auto;
  min-width: 0;
  margin-left: 2px;
}

.pjvm-sel .el-select__wrapper {
  border-radius: 11px;
  background: #f8fafc;
  min-height: 33px;
}

/* 生成结果卡：终端风代码区 + 操作行 */
.pjvm-result {
  border: 1px solid #c7d7f5;
  border-radius: 14px;
  overflow: hidden;
  background: #fff;
  box-shadow: 0 6px 20px -6px rgba(37, 99, 235, 0.16);
}

.pjvm-result-head {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 13px;
  background: linear-gradient(180deg, #f8fafc, #f1f5f9);
  border-bottom: 1px solid #e6edf5;
}

.pjvm-dots {
  display: inline-flex;
  gap: 6px;
  flex-shrink: 0;
}

.pjvm-dots i {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}

.pjvm-dots i:nth-child(1) { background: #f87171; }
.pjvm-dots i:nth-child(2) { background: #fbbf24; }
.pjvm-dots i:nth-child(3) { background: #34d399; }

.pjvm-result-file {
  font-size: 12px;
  font-weight: 800;
  color: #334155;
  letter-spacing: 0.8px;
}

.pjvm-result-note {
  margin-left: auto;
  font-size: 10.5px;
  color: #94a3b8;
}

.pjvm-result-box {
  padding: 9px 14px;
  background:
    radial-gradient(120% 140% at 85% -20%, rgba(56, 189, 248, 0.14) 0%, transparent 55%),
    linear-gradient(180deg, #0b1220 0%, #101a30 100%);
  color: #7dd3fc;
  font-size: 12.5px;
  font-weight: 600;
  letter-spacing: 0.2px;
  line-height: 1.6;
  word-break: break-all;
  min-height: 40px;
  cursor: text;
  user-select: all;
  transition: color 0.16s ease;
}

.pjvm-result-box:hover {
  color: #bae6fd;
}

.pjvm-result-ops {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 8px 13px;
  background: #f8fafc;
  border-top: 1px solid #eef2f7;
}

.pjvm-result-hint {
  margin-right: auto;
  font-size: 10.5px;
  color: #94a3b8;
}

.pjvm-dlg .pcd-btn {
  padding: 7px 18px;
  font-size: 12.5px;
}

.pcd-btn.pjvm-copy:hover {
  transform: translateY(-1px);
}

/* 窄屏：单列 + 仪表盘纵排 */
@media (max-width: 760px) {
  .pjvm-grid {
    grid-template-columns: 1fr;
  }

  .pjvm-hero {
    flex-direction: column;
    text-align: center;
  }

  .pjvm-hero-title {
    justify-content: center;
  }

  .pjvm-legend {
    justify-content: center;
  }

}

.pev-tabs {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 14px;
  padding: 4px;
  background: #f1f5f9;
  border-radius: 11px;
}

.pev-tab {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 7px 16px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #64748b;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  flex-shrink: 0;
  cursor: pointer;
  transition: background 0.15s ease, color 0.15s ease, box-shadow 0.15s ease;
}

.pev-tab em {
  padding: 1px 7px;
  border-radius: 999px;
  background: rgba(100, 116, 139, 0.14);
  font-size: 11px;
  font-style: normal;
}

.pev-tab.active {
  background: #fff;
  color: #1f2d3d;
  box-shadow: 0 1px 4px rgba(15, 23, 42, 0.1);
}

.pev-tab.active em {
  background: rgba(37, 99, 235, 0.12);
  color: #2563eb;
}

.pev-tabs-note {
  margin-left: auto;
  min-width: 0;
  flex: 0 1 auto;
  padding-right: 6px;
  color: #94a3b8;
  font-size: 11.5px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

/* ===== 进度总览卡：环形就绪度仪表 + 状态徽标 ===== */
.pev-hero {
  display: flex;
  align-items: center;
  gap: 16px;
  padding: 16px 18px;
  border-radius: 14px;
  background: #fff;
  border: 1px solid #e8eef6;
  box-shadow: 0 1px 3px rgba(16, 24, 40, 0.04);
}

.pev-hero.done {
  background: linear-gradient(135deg, #f2fdf8 0%, #ffffff 70%);
  border-color: #cdeee0;
}

/* 环形仪表（--p 已由全局 @property 注册，支持弧长过渡动画） */
.pev-ring {
  --p: 0;
  --c1: #60a5fa;
  --c2: #2563eb;
  width: 64px;
  height: 64px;
  flex-shrink: 0;
  border-radius: 50%;
  background: conic-gradient(
    from -90deg,
    var(--c1) 0%,
    var(--c2) calc(var(--p) * 1%),
    #e8eef6 calc(var(--p) * 1%) 100%
  );
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: 0 6px 16px -6px var(--c2);
  transition: --p 0.9s cubic-bezier(0.25, 0.8, 0.35, 1);
}

.pev-ring-core {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  background: #fff;
  display: flex;
  align-items: center;
  justify-content: center;
  box-shadow: inset 0 1px 2px rgba(16, 24, 40, 0.05);
}

.pev-ring-val {
  font-size: 13px;
  font-weight: 800;
  color: #0f1e30;
  letter-spacing: -0.3px;
}

.pev-ring-val em {
  font-style: normal;
  font-size: 9px;
  font-weight: 600;
  color: #8a94a6;
}

.pev-hero-text {
  flex: 1;
  min-width: 0;
}

.pev-hero-title {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 14px;
  font-weight: 700;
  color: #1f2d3d;
}

.pev-done-badge {
  font-size: 10.5px;
  font-weight: 600;
  color: #059669;
  background: #ecfdf5;
  border: 1px solid #a7f3d0;
  padding: 1px 9px;
  border-radius: 999px;
  white-space: nowrap;
}

.pev-hero-sub {
  margin-top: 3px;
  font-size: 11px;
  color: #8a94a6;
}

.pev-hero-chips {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
  margin-top: 9px;
}

.pev-stat {
  font-size: 10.5px;
  font-weight: 600;
  padding: 2.5px 10px;
  border-radius: 999px;
  border: 1px solid transparent;
  white-space: nowrap;
}

.pev-stat.ok {
  color: #059669;
  background: #ecfdf5;
  border-color: #d1fae5;
}

.pev-stat.warn {
  color: #b45309;
  background: #fffbeb;
  border-color: #fde68a;
}

.pev-stat.off {
  color: #94a3b8;
  background: #f8fafc;
  border-color: #eef2f7;
}

/* ===== 控制条：搜索 + 状态筛选 ===== */
.pev-ctrl {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
  margin: 14px 0 4px;
}

.pev-search {
  position: relative;
  flex: 1;
  min-width: 200px;
}

.pev-search-ico {
  position: absolute;
  left: 10px;
  top: 50%;
  transform: translateY(-50%);
  width: 13px;
  height: 13px;
  color: #94a3b8;
  pointer-events: none;
}

.pev-search input {
  box-sizing: border-box;
  width: 100%;
  height: 32px;
  padding: 0 28px 0 31px;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  background: #fff;
  font-size: 12px;
  color: #1f2d3d;
  outline: none;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.pev-search input::placeholder {
  color: #aab4c4;
}

.pev-search input:focus {
  border-color: #93c5fd;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.1);
}

.pev-search-clear {
  position: absolute;
  right: 6px;
  top: 50%;
  transform: translateY(-50%);
  width: 18px;
  height: 18px;
  display: flex;
  align-items: center;
  justify-content: center;
  border: none;
  border-radius: 50%;
  background: transparent;
  color: #94a3b8;
  cursor: pointer;
  transition: all 0.14s ease;
}

.pev-search-clear svg {
  width: 10px;
  height: 10px;
}

.pev-search-clear:hover {
  background: #eef2f7;
  color: #475569;
}

.pev-filters {
  display: inline-flex;
  gap: 4px;
  padding: 3px;
  background: #eef2f7;
  border-radius: 11px;
}

.pev-filter {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 28px;
  padding: 0 12px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: #64748b;
  font-size: 11.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.18s ease;
}

.pev-filter em {
  font-style: normal;
  font-size: 10px;
  font-weight: 700;
  padding: 0 6px;
  border-radius: 999px;
  background: rgba(100, 116, 139, 0.12);
  color: #64748b;
  transition: all 0.18s ease;
}

.pev-filter:hover {
  color: #1f2d3d;
}

.pev-filter.active {
  background: #fff;
  color: #0f1e30;
  box-shadow: 0 1px 4px rgba(16, 24, 40, 0.1);
}

.pev-filter.miss em {
  background: rgba(217, 119, 6, 0.14);
  color: #b45309;
}

.pev-filter.off em {
  background: rgba(100, 116, 139, 0.14);
  color: #8a94a6;
}

.pev-filter.miss.active {
  color: #b45309;
}

.pev-filter.off.active {
  color: #475569;
}

/* ===== 分组标题：渐变徽章 + 渐隐分隔线 ===== */
.pev-group-name {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 16px 2px 9px;
}

.pev-group-badge {
  width: 22px;
  height: 22px;
  flex-shrink: 0;
  border-radius: 7px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11.5px;
  font-weight: 700;
  color: #fff;
  box-shadow: 0 2px 6px rgba(16, 24, 40, 0.18);
}

.pev-group-title {
  font-size: 13px;
  font-weight: 700;
  color: #1f2d3d;
  letter-spacing: 0.3px;
}

.pev-group-count {
  font-size: 10.5px;
  color: #94a3b8;
}

.pev-group-line {
  flex: 1;
  height: 1px;
  background: linear-gradient(90deg, #dbe4f0, rgba(219, 228, 240, 0));
}

/* 分组容器：浅蓝灰底面板，行卡片浮于其上 */
.pev-group-body {
  padding: 8px;
  background: #f6f9fd;
  border: 1px solid #edf2f9;
  border-radius: 14px;
}

.pev-group-body .pev-item {
  box-shadow: none;
}

.pev-group-body .pev-item + .pev-item {
  margin-top: 6px;
}

/* 悬停浮现次要信息与行内操作，保持静止时表面干净 */
.pev-src,
.pev-ghost-btn {
  opacity: 0;
}

.pev-src {
  transition: opacity 0.18s ease;
}

.pev-item:hover .pev-src,
.pev-item:hover .pev-ghost-btn,
.pev-item:focus-within .pev-src,
.pev-item:focus-within .pev-ghost-btn,
.pev-item.editing .pev-src {
  opacity: 1;
}

/* 弹窗体：顶部一抹极浅的蓝调渐变 */
.pev-dlg .pcd-body {
  background: linear-gradient(180deg, #fafcff 0%, #ffffff 180px);
}

/* ===== 变量行卡片 ===== */
.pev-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  padding: 11px 14px;
  border: 1px solid #eef2f7;
  border-radius: 12px;
  background: #fff;
  box-shadow: 0 1px 2px rgba(31, 45, 61, 0.03);
  transition: border-color 0.18s ease, background-color 0.18s ease, box-shadow 0.18s ease,
    transform 0.18s ease;
  animation: pev-in 0.3s ease both;
}

.pev-item + .pev-item {
  margin-top: 8px;
}

@keyframes pev-in {
  from {
    opacity: 0;
    transform: translateY(5px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.pev-item:hover {
  border-color: #c7d7f5;
  background: #f8fbff;
  box-shadow: 0 4px 12px rgba(37, 99, 235, 0.08);
  transform: translateY(-1px);
}

/* 编辑态：蓝框聚焦光环 */
.pev-item.editing,
.pev-item.editing:hover {
  border-color: #93c5fd;
  background: #f0f7ff;
  box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.1);
  transform: none;
}

/* 未设置：琥珀虚线 */
.pev-item.missing {
  background: #fffdf7;
  border-color: #f1e5c0;
  border-style: dashed;
}

.pev-item.missing:hover {
  background: #fffbeb;
  border-color: #fde68a;
  box-shadow: 0 4px 12px rgba(217, 119, 6, 0.08);
}

/* 已禁用：整体弱化 */
.pev-item.off {
  background: #fcfdfe;
}

.pev-item-main {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.pev-item-label {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 600;
  color: #1f2d3d;
}

.pev-dot {
  width: 7px;
  height: 7px;
  flex-shrink: 0;
  border-radius: 50%;
  background: #cbd5e1;
}

.pev-item.ok .pev-dot {
  background: #10b981;
  box-shadow: 0 0 0 3px rgba(16, 185, 129, 0.16);
}

.pev-item.missing .pev-dot {
  background: #f59e0b;
  box-shadow: 0 0 0 3px rgba(245, 158, 11, 0.16);
}

.pev-secret {
  font-size: 10px;
  opacity: 0.8;
}

/* 变量名 key 芯片 */
.pev-key {
  align-self: flex-start;
  padding: 1px 8px;
  border-radius: 6px;
  background: #f1f5f9;
  border: 1px solid #e6edf5;
  font-size: 10.5px;
  color: #64748b;
  max-width: 280px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pev-item-side {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 7px;
  flex-shrink: 0;
  max-width: 56%;
  flex-wrap: wrap;
}

.pev-src {
  font-size: 10.5px;
  color: #b6c0cf;
  white-space: nowrap;
}

/* 值芯片 */
.pev-value {
  display: inline-block;
  max-width: 220px;
  padding: 3px 10px;
  border-radius: 8px;
  border: 1px solid #e6edf5;
  background: #f8fafc;
  font-size: 12.5px;
  color: #334155;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

/* 被禁用行的值：置灰 + 删除线 */
.pev-value.disabled {
  color: #94a3b8;
  background: #fbfcfd;
  text-decoration: line-through;
  text-decoration-color: rgba(148, 163, 184, 0.6);
}

/* 行内幽灵操作按钮 */
.pev-ghost-btn {
  min-width: 26px;
  height: 26px;
  padding: 0 5px;
  border: none;
  background: transparent;
  border-radius: 8px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 13px;
  color: #94a3b8;
  cursor: pointer;
  white-space: nowrap;
  transition: all 0.15s ease;
}

.pev-ghost-btn:hover {
  background: #eef4ff;
  color: #2563eb;
  transform: translateY(-1px);
}

/* 状态标签 */
.pev-tag {
  font-size: 10.5px;
  padding: 2.5px 10px;
  border-radius: 999px;
  font-weight: 600;
  white-space: nowrap;
}

.pev-tag.missing {
  background: #fffbeb;
  border: 1px solid #fde68a;
  color: #b45309;
}

.pev-tag.off {
  background: #f8fafc;
  border: 1px solid #eef2f7;
  color: #94a3b8;
}

/* 未设置项的「设置值」按钮 */
.pev-set {
  height: 26px;
  padding: 0 13px;
  border: 1px solid #c7d7f5;
  border-radius: 999px;
  font-size: 11.5px;
  font-weight: 600;
  color: #2563eb;
  background: #fff;
  cursor: pointer;
  transition: all 0.16s ease;
  white-space: nowrap;
}

.pev-set:hover {
  background: linear-gradient(135deg, #60a5fa, #2563eb);
  border-color: transparent;
  color: #fff;
  box-shadow: 0 3px 10px rgba(37, 99, 235, 0.3);
}

/* 编辑态输入框与保存/取消 */
.pev-input {
  width: 250px;
}

/* 编辑态展开区：整行变纵向布局，长值在多行文本域里完整可见 */
.pev-edit {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.pev-edit-head {
  display: flex;
  align-items: center;
  gap: 7px;
  font-size: 13px;
  font-weight: 600;
  color: #1f2d3d;
}

.pev-edit-head .pev-key {
  font-size: 11.5px;
}

.pev-edit-ops {
  display: flex;
  align-items: center;
  gap: 8px;
}

.pev-edit-hint {
  margin-left: auto;
  color: #94a3b8;
  font-size: 11.5px;
}

.pev-input-lg .el-textarea__inner {
  border-radius: 9px;
  background: #fff;
  box-shadow: 0 0 0 1px #bfdbfe inset;
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
  font-size: 12.5px;
  line-height: 1.6;
  transition: box-shadow 0.18s ease;
}

.pev-input-lg .el-textarea__inner:focus {
  box-shadow: 0 0 0 1px #2563eb inset, 0 0 0 3px rgba(37, 99, 235, 0.12);
}

.pev-input .el-input__wrapper {
  border-radius: 9px;
  background: #fff;
  box-shadow: 0 0 0 1px #bfdbfe inset;
  transition: box-shadow 0.18s ease;
}

.pev-input .el-input__wrapper.is-focus {
  box-shadow: 0 0 0 1px #2563eb inset, 0 0 0 3px rgba(37, 99, 235, 0.12);
}

.pev-save {
  height: 32px;
  padding: 0 14px;
  border: none;
  border-radius: 9px;
  background: linear-gradient(135deg, #34d399, #059669);
  color: #fff;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  box-shadow: 0 2px 8px rgba(5, 150, 105, 0.28);
  transition: all 0.15s ease;
  white-space: nowrap;
}

.pev-save:hover:not(:disabled) {
  transform: translateY(-1px);
  box-shadow: 0 4px 10px rgba(5, 150, 105, 0.4);
}

.pev-save:disabled {
  opacity: 0.75;
  cursor: default;
}

.pev-cancel {
  height: 32px;
  padding: 0 13px;
  border: none;
  border-radius: 9px;
  background: #f1f5f9;
  color: #64748b;
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.15s ease;
}

.pev-cancel:hover:not(:disabled) {
  background: #e2e8f0;
  color: #334155;
}

/* 筛选无结果 */
.pev-none {
  padding: 30px 16px;
  text-align: center;
  font-size: 12.5px;
  color: #8a94a6;
  background: #f8fafc;
  border: 1px dashed #dbe4ee;
  border-radius: 12px;
  margin-top: 10px;
}

/* 页脚 */
/** 执行日志按钮：固定在操作区最左侧；核心圆点按 运行中/成功/失败 切换配色 */
.pc-log-btn {
  margin-right: auto;
  display: inline-flex;
  align-items: center;
  gap: 10px;
  height: 48px;
  padding: 0 20px 0 5px;
  border: 1px solid #dbe4f0;
  border-radius: 999px;
  background: linear-gradient(180deg, #ffffff, #f7fafd);
  cursor: pointer;
  transition: border-color 0.2s ease, box-shadow 0.2s ease, transform 0.18s ease;
  animation: pc-log-btn-in 0.35s cubic-bezier(0.3, 1.2, 0.45, 1) both;
}

@keyframes pc-log-btn-in {
  from {
    opacity: 0;
    transform: translateY(6px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.pc-log-btn:hover {
  transform: translateY(-1px);
  border-color: #b8cdf1;
  box-shadow: 0 8px 18px rgba(37, 99, 235, 0.16);
}

.pc-log-btn:active {
  transform: translateY(0);
}

/* 核心圆点：随状态切换渐变色 */
.pc-log-btn-core {
  position: relative;
  width: 38px;
  height: 38px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: linear-gradient(135deg, #64748b, #475569);
  transition: background 0.25s ease;
}

.pc-log-btn.running .pc-log-btn-core {
  background: linear-gradient(135deg, #16283c 0%, #1e3fae 68%, #2563eb 100%);
}

.pc-log-btn.ok .pc-log-btn-core {
  background: linear-gradient(135deg, #34d399, #059669);
}

.pc-log-btn.fail .pc-log-btn-core {
  background: linear-gradient(135deg, #f87171, #dc2626);
}

.pc-log-btn-ico {
  position: relative;
  font-size: 17px;
  line-height: 1;
  z-index: 1;
}

/* 运行中：外圈旋转虚线光环 */
.pc-log-btn-ring {
  position: absolute;
  inset: -4px;
  border-radius: 50%;
  border: 2px dashed rgba(37, 99, 235, 0.5);
  opacity: 0;
  transition: opacity 0.3s ease;
}

.pc-log-btn.running .pc-log-btn-ring {
  opacity: 1;
  animation: pc-log-btn-spin 3.2s linear infinite;
}

@keyframes pc-log-btn-spin {
  to {
    transform: rotate(360deg);
  }
}

/* 运行任务数角标 */
.pc-log-btn-badge {
  position: absolute;
  top: -3px;
  right: -5px;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 10px;
  background: #ef4444;
  border: 2px solid #fff;
  color: #fff;
  font-size: 10px;
  font-weight: 700;
  display: flex;
  align-items: center;
  justify-content: center;
  box-sizing: border-box;
  z-index: 2;
  animation: pc-log-btn-pulse 1.6s ease infinite;
}

@keyframes pc-log-btn-pulse {
  0%,
  100% {
    box-shadow: 0 0 0 0 rgba(239, 68, 68, 0.45);
  }
  50% {
    box-shadow: 0 0 0 6px rgba(239, 68, 68, 0);
  }
}

.pc-log-btn-text {
  display: flex;
  flex-direction: column;
  gap: 1px;
  white-space: nowrap;
}

.pc-log-btn-title {
  font-size: 13px;
  font-weight: 700;
  letter-spacing: 0.5px;
  color: #1f2d3d;
  text-align: left;
}

.pc-log-btn-sub {
  font-size: 11px;
  color: #8a94a6;
  text-align: left;
  transition: color 0.25s ease;
}

.pc-log-btn.running .pc-log-btn-sub {
  color: #2563eb;
}

.pc-log-btn.ok .pc-log-btn-sub {
  color: #059669;
}

.pc-log-btn.fail .pc-log-btn-sub {
  color: #dc2626;
}

/** 执行历史列表（左栏）+ 日志详情（右栏）双栏布局 */
/* 执行日志弹窗专属（pc-slg-dlg）：pc-dlg 统一规则把宽度 !important 钉死在 min(640px, 94vw)，
   width 属性设置无效——用双类名更高优先级覆盖，按窗口自适应放大并放宽高度限制 */
.pc-slg-dlg.pc-dlg .el-dialog {
  width: min(920px, 76vw) !important;
  max-height: 92vh;
  margin-top: 4vh !important;
  margin-bottom: 4vh !important;
}

.pcd-sess-wrap {
  display: flex;
  gap: 14px;
  align-items: stretch;
}

.pcd-sess-wrap .pcd-log-box {
  flex: 1;
  min-width: 0;
  margin-top: 0;
  display: flex;
  flex-direction: column;
}

.pcd-sess-wrap .pcd-log {
  /* 固定高度 40vh：flex:1 的基准(0)会覆盖 height，日志随内容撑高导致滚动条外溢到弹窗 body */
  flex: none;
}

.pcd-sess-list {
  width: 300px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  border: 1px solid #1e293b;
  border-radius: 12px;
  background: #0b1220;
  overflow: hidden;
}

.pcd-sess-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-bottom: 1px solid #1e293b;
  background: rgba(255, 255, 255, 0.03);
}

.pcd-sess-head-title {
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 2px;
  color: #7dd3fc;
}

.pcd-sess-head-info {
  display: flex;
  align-items: center;
  gap: 8px;
}

.pcd-sess-head-run {
  font-size: 10px;
  font-weight: 600;
  color: #93c5fd;
  background: rgba(37, 99, 235, 0.22);
  padding: 2px 8px;
  border-radius: 999px;
}

.pcd-sess-clear {
  border: 1px solid rgba(125, 211, 252, 0.22);
  background: transparent;
  color: #64748b;
  font-size: 10px;
  padding: 2px 8px;
  border-radius: 6px;
  cursor: pointer;
  transition: all 0.15s ease;
}

.pcd-sess-clear:hover {
  color: #fca5a5;
  border-color: rgba(252, 165, 165, 0.4);
  background: rgba(239, 68, 68, 0.08);
}

.pcd-sess-rows {
  flex: 1;
  overflow-y: auto;
  max-height: calc(52vh + 32px);
  padding: 6px;
}

.pcd-sess-rows::-webkit-scrollbar {
  width: 5px;
}

.pcd-sess-rows::-webkit-scrollbar-thumb {
  background: #1e3a5f;
  border-radius: 3px;
}

.pcd-sess-rows::-webkit-scrollbar-thumb:hover {
  background: #2d4f7f;
}

.pcd-sess-rows::-webkit-scrollbar-track {
  background: transparent;
}

.pcd-sess-row {
  position: relative;
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 9px 10px;
  margin-bottom: 4px;
  border: 1px solid transparent;
  border-radius: 10px;
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition:
    background 0.18s ease,
    border-color 0.18s ease;
}

.pcd-sess-row:hover {
  background: rgba(56, 189, 248, 0.07);
  border-color: rgba(56, 189, 248, 0.14);
}

.pcd-sess-row.active {
  background: linear-gradient(135deg, rgba(37, 99, 235, 0.18), rgba(56, 189, 248, 0.08));
  border-color: rgba(56, 189, 248, 0.35);
}

.pcd-sess-row.active::before {
  content: '';
  position: absolute;
  left: -1px;
  top: 8px;
  bottom: 8px;
  width: 3px;
  border-radius: 2px;
  background: linear-gradient(180deg, #38bdf8, #2563eb);
}

.pcd-sess-ico {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 10px;
  font-size: 16px;
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid rgba(255, 255, 255, 0.08);
  flex-shrink: 0;
}

.pcd-sess-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.pcd-sess-name {
  font-size: 12.5px;
  font-weight: 600;
  color: #e2e8f0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pcd-sess-meta {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

.pcd-sess-st {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 10px;
  font-weight: 600;
  padding: 1.5px 7px;
  border-radius: 999px;
  background: rgba(148, 163, 184, 0.14);
  color: #94a3b8;
  flex-shrink: 0;
}

.pcd-sess-st-dot {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: currentColor;
  flex-shrink: 0;
}

.pcd-sess-st.running {
  background: rgba(37, 99, 235, 0.22);
  color: #93c5fd;
}

.pcd-sess-st.running .pcd-sess-st-dot {
  animation: pcd-sess-pulse 1.1s ease infinite;
}

.pcd-sess-st.ok {
  background: rgba(16, 185, 129, 0.16);
  color: #6ee7b7;
}

.pcd-sess-st.fail {
  background: rgba(239, 68, 68, 0.16);
  color: #fca5a5;
}

@keyframes pcd-sess-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.35;
  }
}

.pcd-sess-start {
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
  font-size: 10px;
  color: #64748b;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pcd-sess-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 3px;
  flex-shrink: 0;
}

.pcd-sess-dur {
  font-family: 'SF Mono', Menlo, Monaco, Consolas, monospace;
  font-size: 11px;
  color: #94a3b8;
}

.pcd-sess-dur.run {
  color: #38bdf8;
}

.pcd-sess-x {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 15px;
  height: 15px;
  border-radius: 50%;
  font-size: 10px;
  color: #475569;
  transition: all 0.15s ease;
}

.pcd-sess-x:hover {
  background: rgba(239, 68, 68, 0.15);
  color: #fca5a5;
}

.pcd-sess-empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 30px 0;
}

.pcd-sess-empty-ico {
  font-size: 22px;
  opacity: 0.7;
}

.pcd-sess-empty-text {
  font-size: 12px;
  color: #475569;
}

.pcd-sess-empty-tip {
  font-size: 10px;
  color: #334155;
}

.pcd-footer {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
  padding: 14px 24px;
  background: #f8fafc;
  border-top: 1px solid #eef2f7;
}

.pcd-btn {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 9px 22px;
  border-radius: 10px;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition: all 0.18s ease;
  border: 1px solid transparent;
}

.pcd-btn.ghost {
  background: #fff;
  border-color: #dbe2ea;
  color: #475569;
}

.pcd-btn.ghost:hover {
  border-color: #b9c4d2;
  color: #1f2d3d;
}

.pcd-btn.primary {
  background: linear-gradient(135deg, #2563eb, #1e3fae);
  color: #fff;
  box-shadow: 0 4px 14px rgba(37, 99, 235, 0.35);
}

.pcd-btn.primary:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 18px rgba(37, 99, 235, 0.45);
}

.pcd-btn.danger {
  background: linear-gradient(135deg, #f43f5e, #be123c);
  color: #fff;
  box-shadow: 0 4px 14px rgba(190, 18, 60, 0.35);
}

.pcd-btn.danger:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 18px rgba(190, 18, 60, 0.45);
}

.pcd-btn.primary:disabled {
  opacity: 0.65;
  cursor: not-allowed;
  transform: none;
}

.pcd-spin {
  width: 12px;
  height: 12px;
  border: 2px solid rgba(255, 255, 255, 0.4);
  border-top-color: #fff;
  border-radius: 50%;
  animation: pcd-rotate 0.8s linear infinite;
}

@keyframes pcd-rotate {
  to { transform: rotate(360deg); }
}
</style>
