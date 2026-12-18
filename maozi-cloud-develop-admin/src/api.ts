/**
 * 渲染进程对 preload 暴露能力的类型化封装
 */
import type {
    EnvFile,
    EnvSaveParams,
    EnvVarEntry,
    HostsEntry,
    LaunchctlParams,
    PlatformResult
} from '../electron/platform/types'
import type {
    DevToolInfo,
    GpuInfo,
    JdkDownloadProgress,
    JdkEntry,
    NetInterface,
    ProxyInfo,
    PublicIPInfo,
    SysDynamicInfo,
    SysStaticInfo
} from '../electron/system/sysinfo'
import type {Bookmark, PageMeta} from '../electron/bookmarks/types'
import type {AuthType, ConfigEntry, ConfigType, ToolAvailability} from '../electron/configs/types'
import type {RenameOptions, RenameProgress, RenameRule, RenameStats} from '../electron/rename/types'
import type {
    AppServiceEntry,
    ComposeServiceStats,
    EnvSettingGroup,
    EnvSettingItem,
    EnvSettingSection,
    ProjectBinding,
    ProjectEntry,
    TraceLogEntry
} from '../electron/projects/types'

export type { EnvFile, EnvVarEntry, EnvSaveParams, LaunchctlParams, HostsEntry, PlatformResult }
export type { SysStaticInfo, SysDynamicInfo, NetInterface, ProxyInfo, PublicIPInfo, GpuInfo, DevToolInfo, JdkEntry, JdkDownloadProgress }
export type {
  Bookmark,
  PageMeta,
  ConfigEntry,
  ConfigType,
  AuthType,
  ToolAvailability,
  ProjectBinding,
  ProjectEntry,
  EnvSettingGroup,
  EnvSettingItem,
  EnvSettingSection,
  ComposeServiceStats,
  AppServiceEntry,
  TraceLogEntry,
  RenameRule,
  RenameOptions,
  RenameStats,
  RenameProgress
}

/** IPC 通用返回结构 */
export interface IpcResult<T> {
  ok: boolean
  /** 失败原因 */
  error?: string
  /** 成功时的返回数据 */
  data?: T
}

/** preload 通过 contextBridge 暴露的 window.api 结构 */
export interface ElectronApi {
  app: {
    info: () => Promise<{ platform: string; hostsPath: string }>
  }
  env: {
    list: () => Promise<{ files: EnvFile[]; vars: EnvVarEntry[] }>
    save: (params: EnvSaveParams) => Promise<PlatformResult>
    /** launchctl setenv / unsetenv：同步到图形应用环境（仅 macOS） */
    launchctl: (params: LaunchctlParams) => Promise<PlatformResult>
  }
  hosts: {
    list: () => Promise<{ ok: boolean; error?: string; entries: HostsEntry[] }>
    save: (entries: HostsEntry[]) => Promise<PlatformResult>
    flushDns: () => Promise<PlatformResult>
    /** 读取 hosts 原始文本（源文件编辑） */
    readRaw: () => Promise<IpcResult<string>>
    /** 按原始文本整体覆盖写入 hosts */
    saveRaw: (text: string) => Promise<PlatformResult>
  }
  sysinfo: {
    static: () => Promise<IpcResult<SysStaticInfo>>
    dynamic: () => Promise<IpcResult<SysDynamicInfo>>
    network: () => Promise<IpcResult<{ interfaces: NetInterface[]; primaryIP: string; proxy: ProxyInfo }>>
    publicIP: () => Promise<IpcResult<PublicIPInfo>>
    devtools: () => Promise<IpcResult<DevToolInfo[]>>
    /** JDK 列表（macOS，含系统位置 / SDKMAN / Homebrew openjdk）与当前 JAVA_HOME */
    jdkList: () => Promise<IpcResult<{ list: JdkEntry[]; current: string; arch: 'aarch64' | 'x64' }>>
    /** 切换 JDK：JAVA_HOME 写 ~/.zshrc 托管区块（已打开终端经钩子实时生效） */
    jdkSwitch: (home: string) => Promise<IpcResult<null>>
    /** 卸载 JDK（危险操作，前端先经用户确认） */
    jdkUninstall: (home: string) => Promise<IpcResult<null>>
    /** 下载安装 JDK（Adoptium / Corretto 官方源，装到用户级 JavaVirtualMachines），进度经 onJdkDownloadProgress */
    jdkDownload: (version: string, vendor: 'adoptium' | 'corretto') => Promise<IpcResult<null>>
    /** 取消进行中的 JDK 下载 */
    jdkDownloadCancel: () => Promise<IpcResult<null>>
    /** 订阅 JDK 下载进度；返回取消订阅函数 */
    onJdkDownloadProgress: (cb: (payload: JdkDownloadProgress) => void) => () => void
  }
  bookmarks: {
    list: () => Promise<IpcResult<Bookmark[]>>
    /** 新增或更新书签（带 id 视为更新） */
    save: (input: Partial<Bookmark>) => Promise<IpcResult<Bookmark>>
    remove: (id: string) => Promise<PlatformResult>
    /** 抓取网页标题 / 描述 / 图标 */
    fetchMeta: (url: string) => Promise<IpcResult<PageMeta>>
    /** 拖拽排序：按 id 顺序重排 */
    reorder: (ids: string[]) => Promise<PlatformResult>
  }
  projects: {
    /** 当前激活项目的绑定（未激活 / 未绑定为 null） */
    state: () => Promise<IpcResult<ProjectBinding | null>>
    /** 项目列表（含绑定信息与当前激活项 id） */
    projectsList: () => Promise<IpcResult<{ projects: ProjectEntry[]; activeId: string | null }>>
    /** 创建项目（名称不允许中文，仅字母数字与 . _ -），创建后即激活并进入选择绑定方式 */
    projectCreate: (name: string, alias: string, remark: string) => Promise<IpcResult<ProjectEntry>>
    /** 激活项目：已绑定返回绑定信息，待绑定返回 null */
    projectActivate: (id: string) => Promise<IpcResult<ProjectBinding | null>>
    /** 更新项目信息（名称/别名/备注），名称校验同创建 */
    projectUpdate: (id: string, name: string, alias: string, remark: string) => Promise<IpcResult<ProjectEntry>>
    /** 返回项目列表：清空激活项（绑定保留在项目记录中） */
    projectDeactivate: () => Promise<IpcResult<null>>
    /** 删除项目（含其绑定信息） */
    projectRemove: (id: string) => Promise<IpcResult<null>>
    /** 系统目录选择框；取消返回 null */
    pickDir: () => Promise<IpcResult<string | null>>
    /** 绑定本地目录（读取其中的 maozi-cloud-config.json） */
    bindDir: (dir: string) => Promise<IpcResult<ProjectBinding>>
    /** 用 Git 密钥克隆仓库到 destDir/maozi-cloud 并绑定，日志经 onCloneLog */
    clone: (secretId: string, destDir: string) => Promise<IpcResult<ProjectBinding>>
    /** 解绑当前项目（项目记录保留） */
    unbind: () => Promise<PlatformResult>
    /** 执行项目内部署脚本（key 见主进程 DEPLOY_SCRIPTS：微服务按需/全量、后台、单体、容器磁盘清除），日志经 onScriptLog 推送 */
    runScript: (key: string, sid?: string) => Promise<PlatformResult>
    /** 基础服务 compose 服务名列表 */
    composeServices: () => Promise<IpcResult<string[]>>
    /** Grafana 预置面板清单（maozi-cloud-grafana-dashboards-utils 下 JSON 文件名去 .json = 面板 uid；监控按钮按服务同名文件是否存在显隐） */
    dashboardServices: () => Promise<IpcResult<string[]>>
    /** 基础服务操作：start / stop / restart / rebuild（service 传 all 为全部） */
    composeAction: (service: string, action: string, sid?: string) => Promise<PlatformResult>
    /** 基础服务运行状态（服务名 → State） */
    composeStatus: () => Promise<IpcResult<Record<string, string>>>
    /** 监控采集 exporter 运行状态（基础服务名 → State，按 '-exporter' 规则映射；容器被移除记 none） */
    exporterStatus: () => Promise<IpcResult<Record<string, string>>>
    /** 监控采集开关：start / stop 对应服务的 exporter 容器（up -d / stop + rm） */
    exporterAction: (service: string, action: string, sid?: string) => Promise<PlatformResult>
    /** 基础服务实时资源占用（CPU/内存，按服务名索引；hostMemTotal 为物理内存，未设配额时作分母）。preferCache=首屏命中启动预取快照 */
    composeStats: (preferCache?: boolean) => Promise<IpcResult<{ stats: Record<string, ComposeServiceStats>; cpuCount: number; hostMemTotal: number } | null>>
    /**
     * 服务日志查询：最近 tail 行。ctx 为 compose 上下文 —— 'basics'（默认，基础服务）
     * 或 '<monomer|distributeds>:<admin|services|nginx>'（应用服务，-f 指定 compose 文件）
     */
    composeLogs: (service: string, tail?: number, ctx?: string) => Promise<IpcResult<string[]>>
    /** 服务日志实时跟踪（ctx 同 composeLogs；行经 onComposeLog 推送，停止复用 stopScript） */
    composeLogsFollow: (service: string, tail: number, sid?: string, ctx?: string) => Promise<PlatformResult>
    /** 应用服务清单（variant: monomer 单体 / distributeds 微服务） */
    appServices: (variant: string) => Promise<IpcResult<{ services: AppServiceEntry[]; env?: { ENVIRONMENT: string; VERSION: string } }>>
    /** 应用服务运行状态：states 服务名 → State，healths 服务名 → 健康检查状态 */
    appServicesStatus: (
      variant: string
    ) => Promise<IpcResult<{ states: Record<string, string>; healths: Record<string, string> }>>
    /** 应用服务实时资源占用（两变体一次性快照，按服务名索引）。preferCache=首屏命中启动预取快照 */
    appServicesStats: (preferCache?: boolean) => Promise<
      IpcResult<{ stats: Record<'monomer' | 'distributeds', Record<string, ComposeServiceStats>>; cpuCount: number; hostMemTotal: number } | null>
    >
    /** 应用服务单服务操作（start/stop/restart；start/restart 前后端自动互斥关闭另一变体） */
    appServiceAction: (
      variant: string,
      file: string,
      service: string,
      action: string,
      sid?: string
    ) => Promise<PlatformResult>
    /** 应用服务全量启动/关闭（start 前自动互斥关闭另一变体） */
    appServiceAll: (variant: string, action: string, sid?: string, opts?: { foreground?: boolean }) => Promise<PlatformResult>
    /** 监控查看：解析服务的 Grafana 面板地址（kind：nginx/basic 按服务名预置面板 / service 业务服务面板按 application+环境+实例 变量过滤，ip 为容器 IP；域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana） */
    appServiceMonitorUrl: (service: string, kind: 'nginx' | 'service' | 'basic', ip?: string) => Promise<IpcResult<string>>
    /** 全链路日志查询：按链路 ID 检索指定变体（单体/微服务，缺省微服务）所有运行中服务容器的日志，每条命中日志含异常堆栈 / 多行消息 */
    traceLogQuery: (
      traceId: string,
      tail?: number,
      variant?: string
    ) => Promise<IpcResult<{ entries: TraceLogEntry[]; message: string }>>
    /** 链路查询：解析 Grafana Explore 的 Tempo TraceQL 跳转地址（域名取环境变量 APPLICATION_GRAFANA_SERVER，缺省 http://localhost/grafana） */
    traceExploreUrl: (traceId: string) => Promise<IpcResult<string>>
    /** 远程服务器（SSH）：可用 Linux 密钥列表 */
    sshConfigs: () => Promise<IpcResult<Array<{ id: string; name: string; address: string }>>>
    /** SSH 连接测试 */
    sshTest: (configId: string) => Promise<IpcResult<string | null>>
    /** 远程目录列表（一级子目录） */
    sshListDir: (
      configId: string,
      path: string
    ) => Promise<IpcResult<{ path: string; items: Array<{ name: string; isDir: boolean }> }>>
    /** 在远程目录下创建子目录（选择目录页新建） */
    sshMkdir: (configId: string, parentDir: string, name: string) => Promise<IpcResult<null>>
    /** 远程绑定：读取远程 maozi-cloud-config.json 完成绑定 */
    sshBindDir: (configId: string, path: string) => Promise<IpcResult<ProjectBinding>>
    /** 检查远程是否安装 git */
    sshCheckGit: (configId: string) => Promise<IpcResult<boolean>>
    /** 远程拉取代码（SSH git clone），日志走 onScriptLog */
    sshClone: (configId: string, gitSecretId: string, destDir: string, sid?: string) => Promise<IpcResult<ProjectBinding>>
    /** 远程环境变量保存：写入远程 shell 配置 / 实时环境文件 */
    sshEnvSave: (params: { key: string; value: string; fileId: string }) => Promise<PlatformResult>
    /** UI 状态（Tab 选中 等）：.ui-state.json 持久化 */
    uiStateGet: () => Promise<IpcResult<Record<string, unknown>>>
    uiStateSave: (patch: Record<string, unknown>) => Promise<PlatformResult>
    /** 订阅服务日志跟踪输出（composeLogsFollow）；返回取消订阅函数 */
    onComposeLog: (
      cb: (payload: { kind: 'line' | 'update'; text: string; sid?: string }) => void
    ) => () => void
    /** 后台前端容器状态：none（未创建）/ running / exited / unknown */
    adminContainerStatus: () => Promise<IpcResult<string>>
    /** 后台前端容器启动 / 关闭（compose up -d / down） */
    adminContainerAction: (action: string, sid?: string) => Promise<PlatformResult>
    /** 初始化 Hosts 状态：项目 init_hosts.json 中尚未写入系统 hosts 的映射数 */
    hostsInitStatus: () => Promise<IpcResult<{ total: number; missing: number; initialized: boolean } | null>>
    /** 初始化 Hosts：项目 maozi-cloud-utils/init_hosts.json 追加进系统 /etc/hosts（远程绑定写远端），已设置的忽略 */
    hostsInit: (sid?: string) => Promise<PlatformResult>
    /** 容器网络：解析 compose 的 networks.default.external.name 并检查 docker 中是否已存在 */
    networkStatus: () => Promise<IpcResult<{ name: string; exists: boolean }>>
    /** 创建容器网络（docker network create，已存在则幂等成功） */
    networkCreate: (sid?: string) => Promise<PlatformResult>
    /** 数据库初始化状态：init_mysql_db.json（JSON 数组脚本路径）是否已执行过标记（count=0 表示未定义，隐藏按钮） */
    dbInitStatus: () => Promise<IpcResult<{ count: number; initialized: boolean; missing: number }>>
    /** 初始化数据库：按需启动 mysql、逐个导入 SQL 脚本 */
    dbInit: (sid?: string) => Promise<PlatformResult>
    /** 环境设置：解析项目 environment_variable.json 并实时读取环境变量当前值 */
    envSettings: () => Promise<IpcResult<{ sections: EnvSettingSection[]; files: EnvFile[]; defaultFileId: string; remote?: boolean } | null>>
    /** 环境设置 .env 分节保存：本地原位更新或末尾追加 key=value 行；远程先删旧行再追加 */
    envFileSave: (input: { key: string; value: string }) => Promise<PlatformResult>
    /** Maven 配置：mvn -v 解析安装目录与版本，定位 conf/settings.xml */
    mavenInfo: () => Promise<IpcResult<{ version: string; home: string; settingsFile: string; exists: boolean }>>
    /** 读取 Maven settings.xml 内容 */
    mavenConfigRead: () => Promise<IpcResult<{ content: string }>>
    /** 保存 Maven settings.xml（直接覆盖保存，不备份） */
    mavenConfigSave: (content: string) => Promise<IpcResult<void>>
    /** 读取项目 .git/config（非 Git 仓库时报错） */
    gitConfigRead: () => Promise<IpcResult<{ content: string; file: string }>>
    /** 保存项目 .git/config（直接覆盖保存，不备份） */
    gitConfigSave: (content: string) => Promise<IpcResult<void>>
    /** Docker 配置：版本 + daemon.json 按平台解析（mac/Windows=~/.docker，Linux=/etc/docker 优先，远程按 Linux） */
    dockerInfo: () => Promise<IpcResult<{ version: string; platform: string; configFile: string; exists: boolean }>>
    /** 读取 Docker daemon.json 内容 */
    dockerConfigRead: () => Promise<IpcResult<{ content: string }>>
    /** 保存 Docker daemon.json（直接覆盖保存，不备份；修改后需重启 Docker 生效） */
    dockerConfigSave: (content: string) => Promise<IpcResult<void>>
    /** 重启 Docker（Docker Desktop 安装用 docker desktop restart，直装用 systemctl）；进度实时推送执行日志会话 */
    dockerRestart: (sid?: string) => Promise<IpcResult<void>>
    /** 应用服务配置：按服务名匹配 docker_variable.json 一级属性，条目值读业务 .env；未匹配返回 data:null */
    serviceConfig: (
      service: string,
      base?: string
    ) => Promise<IpcResult<{ section: string; groups: EnvSettingGroup[]; file: string } | null>>
    /** 应用服务「接口不停机更新」开关（variant = monomer | distributeds）：开启生成热备 yml，关闭删除热备文件（不动容器）；微服务同步写入 / 移除 .env 的 GRACEFUL_UPDATE；状态持久化 */
    hotSwap: (
      variant: string,
      enable: boolean,
      sid?: string
    ) => Promise<{ ok: boolean; error?: string; data?: boolean }>
    /** 应用服务「代码检测」开关（单体/微服务共用）：开启写业务 .env CHECK_CODE=true，关闭移除；编译启动完成（热备回收后）自动执行 SonarQube 质量门禁扫描；状态持久化 */
    checkCode: (enable: boolean, sid?: string) => Promise<{ ok: boolean; error?: string; data?: boolean }>
    /** 应用服务「接口全流程回归测试」开关（单体/微服务共用）：开启写业务 .env REGRESSION_TEST=true，关闭移除；编译启动完成（热备回收、代码检测之后）最后执行 Apifox 回归测试；状态持久化 */
    regressionTest: (enable: boolean, sid?: string) => Promise<{ ok: boolean; error?: string; data?: boolean }>
    /** 初始化镜像列表：解析 init_base_image.json 并对照 docker images 返回存在状态 */
    initImages: () => Promise<IpcResult<{ images: Array<{ name: string; dir: string; exists: boolean }> }>>
    /** 构建初始化镜像：进入定义目录 docker buildx build -f Dockerfile -t <name> .（日志走会话） */
    initImageBuild: (name: string, sid?: string) => Promise<PlatformResult>
    /** 探针更新：mvn 编译 maozi-cloud-agent-opentelemetry，产物 jar 覆盖到 business-jdk 镜像目录（日志走会话） */
    agentUpdate: (sid?: string) => Promise<PlatformResult>
    /** 中断当前正在执行的脚本（进程组 SIGINT/SIGKILL） */
    stopScript: (sid?: string) => Promise<PlatformResult>
    /** 订阅脚本 / 命令执行日志；返回取消订阅函数 */
    onScriptLog: (
      cb: (payload: { kind: 'line' | 'update'; text: string; sid?: string }) => void
    ) => () => void
    /** 用系统文件管理器打开项目目录 */
    openDir: () => Promise<PlatformResult>
    /** 项目 git 管理：仓库检测（含当前分支与本地最后一次提交短 sha/时间） */
    gitInfo: () => Promise<IpcResult<{ isRepo: boolean; branch: string; lastSha: string; lastTime: string }>>
    /** 定时检测远程新提交：fetch 后统计本地落后/领先上游的提交数（双向均有即分叉）；附带本地最后一次提交短 sha 与时间 */
    gitRemoteCheck: () => Promise<IpcResult<{ isRepo: boolean; branch: string; behind: number; ahead: number; lastSha: string; lastTime: string }>>
    /** 分支列表：locals 本地分支（离线）+ branches 远程分支（需网络；获取失败时 remoteError 携带原因并降级仅本地） */
    gitBranches: () => Promise<IpcResult<{ branches: string[]; locals: string[]; remoteError?: string }>>
    /** 拉取代码（git pull；mode：缺省普通 / rebase 变基 / merge 合并 / reset 硬重置到远程），日志走 onScriptLog */
    gitPull: (mode?: string, sid?: string) => Promise<PlatformResult>
    /** 切换分支，日志走 onScriptLog */
    gitCheckout: (branch: string, sid?: string) => Promise<PlatformResult>
    /** 订阅 git clone 实时日志；返回取消订阅函数 */
    onCloneLog: (cb: (payload: { kind: 'line' | 'update'; text: string }) => void) => () => void
    /** 订阅绑定元信息变化（主进程监听本地 maozi-cloud-config.json，name/version 被外部修改时推送）；返回取消订阅函数 */
    onBindingChanged: (cb: (payload: ProjectBinding) => void) => () => void
  }
  configs: {
    /** 密钥列表与本机 CLI 可用性 */
    list: () => Promise<IpcResult<{ configs: ConfigEntry[]; tools: ToolAvailability }>>
    save: (input: Partial<ConfigEntry>) => Promise<IpcResult<ConfigEntry>>
    remove: (id: string) => Promise<PlatformResult>
    /** 一键登录（docker login / helm registry login），返回 CLI 输出 */
    login: (id: string) => Promise<IpcResult<string>>
  }
  rename: {
    /** 批量重命名项目：目录/文件名 + 文件内容 + 根目录名替换（多组规则，无限深度，worker 线程池并行） */
    run: (input: {
      root: string
      rules: RenameRule[]
      options?: RenameOptions
    }) => Promise<IpcResult<{ stats: RenameStats; newRoot: string }>>
    /** 请求取消进行中的重命名 */
    cancel: () => Promise<PlatformResult>
    /** 订阅重命名进度；返回取消订阅函数 */
    onRenameProgress: (cb: (payload: RenameProgress) => void) => () => void
  }
  util: {
    /** 写入系统剪贴板 */
    copy: (text: string) => Promise<PlatformResult>
    /** 用默认浏览器打开链接（仅 http/https） */
    openUrl: (url: string) => Promise<PlatformResult>
  }
}

/**
 * Electron preload 注入的桥。__apiStub 仅浏览器调试用（可加载后任意时刻注入，
 * 按调用时取值路由）；Electron 内恒走 window.api，代理分支不生效
 */
const lazyStubApi = (): ElectronApi =>
  new Proxy({} as ElectronApi, {
    get: (_t, section) =>
      new Proxy(
        {},
        {
          get: (_s, method) =>
            (...args: unknown[]) => {
              const root = (window as unknown as Record<string, unknown>)[`__apiStub_${String(section)}`] as
                | Record<string, unknown>
                | undefined
              const fn = root?.[String(method)]
              if (typeof fn === 'function') return (fn as (...a: unknown[]) => unknown)(...args)
              return Promise.resolve({ ok: true, data: null })
            }
        }
      )
  })
/** 渲染进程统一入口：Electron 内为 window.api，浏览器调试时回退到桩代理 */
export const api: ElectronApi = window.api ?? lazyStubApi()
