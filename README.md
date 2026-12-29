# CampusMate 校园学习与沉浸专注助手

## 1. 项目定位

CampusMate 是一个 Android 移动应用开发课程项目，定位为本地单机校园学习管理 App。项目围绕大学生的日常学习场景，提供课程管理、任务管理、任务提醒、课表导入、专注计时、学习记录、统计展示、学习计划和轻量资料交换能力。

当前版本不做登录、云同步和后端服务，不提供模型服务、不内置 API Key。AI 能力当前收窄为仅对接 DeepSeek API；用户主动发起 AI 请求时，按用途裁剪的上下文或用户确认的文件会直接发送到配置的 DeepSeek 端点；长期记忆须另外开启才参与建议。教师公开信息查询有独立、默认关闭的开关，开启后仅在用户成功新增课程时自动搜索公开信息并请求模型整理；联系人仍需预览确认后保存。请勿提供账号密码、密钥等敏感内容。当前阶段已移除个人学习名片、二维码加好友和 NFC 能力，联系人列表专供教师公开信息查询结果管理。

核心展示闭环：

```text
课程管理
  -> 任务管理
  -> 任务提醒
  -> 课表导入
  -> 专注计时
  -> 学习记录
  -> 热力图统计
  -> 设置页 / 演示数据
```

## 2. 当前版本状态

- 课程阶段版本：`V1.1-stage-15-p0-3`
- Gradle `versionName`：`1.0`
- 当前阶段：2.0 主线（`novel`）整合学习计划 + DeepSeek 专属 AI 能力 + 课程交互伴学 + 系统分享/日历导出 + 模块化 ZIP 本地备份恢复 + 定位天气协同 + 深色模式适配；已移除内置演示数据生成、个人学习名片、二维码加好友、ZXing 与相机权限。
- 主闭环状态：课程、任务、提醒、导入、专注、记录、统计、设置页与模块化 ZIP 本地备份已跑通。
- 当前扩展功能状态：阶段 9-15 及 2.0 AI 伴学/备份能力已进入代码；项目展示页仍未完成，演示数据后续仅按测试需要手动构建。
- AI 优化集成基线：`novel`；各功能在独立 `feature/*` 分支实现并分批提交，流程见 `CONTRIBUTING.md`。
- 数据库版本：`CampusMateDbHelper.DATABASE_VERSION = 6`
- 数据库名：`campus_mate.db`
- 当前测试版只支持全新 schema；旧安装（含旧结构但同为版本 6 的数据库）必须由用户自行卸载重装或清除应用数据，不保留旧数据。历史迁移 SQL 和对应测试已删除，必需的 `onUpgrade` 回调只明确拒绝升级，不迁移、不删库重建；本轮不实际清理设备数据。
- `applicationId`：`com.example.campusmate`
- `minSdk`：33
- `targetSdk`：36
- `compileSdk`：36 + `compileSdkMinor` 1（即 36.1）
- Android Gradle Plugin：9.1.1
- 技术栈：Kotlin + XML View + AppCompat/Fragment/RecyclerView/ConstraintLayout + Material Components。
- 本地存储：SQLiteOpenHelper + ContentProvider + ContentResolver + Repository。
- 当前不是 Jetpack Compose 项目，当前不是 Room 项目。

## 3. 已实现功能清单

状态说明：`已完成` 表示已有主流程代码；`基础完成` 表示流程可进入但仍需适配或增强；`实验功能` 表示已有代码但依赖系统授权/真机条件；`待验证` 表示需要真实设备或现场环境；`待实现` 表示代码中尚未完成。

| 模块 | 状态 | 真实实现说明 |
| --- | --- | --- |
| 首页 Dashboard | 已完成 / AI 待真实调用验证 | 顶部展示下一节课（含当前教学周）与快捷专注 Hero 卡，2×2 核心指标卡支持点击跳转；新增零成本本地“AI 主动提醒与建议”流（DDL 冲刺、到期闪卡、课件热身、空档推荐，一键直达对应学习动作），下方集成首页 AI 建议、AI 内容整理入口与天气折叠卡。 |
| 课程 AI 交互伴学 | 基础完成 / 待真实调用验证 | 课程详情页进入 `CourseStudyActivity`：用户通过 SAF 手动上传 PDF/Word/PPT/TXT/MD/图片至 DeepSeek Files API（可选 `rich_layout_recognition` / `text_recognition` / `user_data`），支持一键生成并本地缓存可折叠课件摘要；围绕所选 `file_id` 进行苏格拉底引导/直答多轮辅导（含 AI 追问、快捷建议及“沉淀总结”写入 AI 长期记忆）、原生卡片随堂测验（带进度条，错题一键建复习任务或写入薄弱点记忆）及 SM-2 闪卡复习（4 档评分按钮实时预览下次复习间隔、支持手动新建/编辑/删除闪卡及跨课程到期闪卡连刷中心）。 |
| AI 内容整理与系统分享 | 基础完成 / 待真实调用验证 | 独立 2-Tab 整理页（文字/截图指令 vs 单文件分析）；已注册零权限系统分享（`ACTION_SEND` 文本/图片）与划词菜单（`ACTION_PROCESS_TEXT`），支持文字与 `deepseek-flash` 截图通知解析为课程/任务/计划的新增、修改或删除候选并统一进入批量预览确认（不自动发起付费请求）；确认写入后及学习计划详情页均支持零权限 `CalendarContract` 一键“添加到系统日历”。 |
| AI 长期记忆与成长路径 | 基础完成 / 待真机验证 | AI 设置提供独立管理页，手动新增/编辑、启停、置顶、删除和确认清理过期记忆；默认关闭 AI 使用。开启后，首页和日/周 AI 计划用本地词法检索相关记忆，并参考最近 56 天的确定性学习统计；不调用 embedding 服务、不保存模型生成的记忆。 |
| 课程管理 | 已完成 | 支持新增、编辑、详情、软删除、按星期筛选、周课表网格展示和时间冲突提示。 |
| 任务管理 | 已完成 | 支持新增、编辑、详情、软删除、完成状态切换、类型、优先级、截止时间、提醒时间、网页任务解析预填和多任务导入预览确认；AI 不可用或调用失败时可使用本地规则解析。 |
| 任务提醒 | 已完成 | `AlarmManager` + `ReminderReceiver` + 通知渠道；开机后通过 `BootReminderReceiver` 恢复未来提醒；接收器在后台线程读取任务状态，任务软删除会同步清理附件。 |
| 课表导入 | 已完成 | 支持粘贴 HTML、WebView 提取、LLM 优先/本地回退解析、导入预览、冲突标记和确认写入；本地规则支持常见表格、数值星期、卡片式课程块和 BJTU 标题属性格式；界面不再提供示例 HTML 导入按钮。 |
| WebView 课表导入基础页 | 基础完成 / 待验证 | `WebViewImportActivity` 默认进入 BJTU MIS 门户，可手动登录导航并提取当前 HTML；进入、打开和退出时会尽力清理 Cookie/登录态；真实教务系统页面结构仍需现场验证。 |
| 专注计时 | 已完成 | `FocusActivity` 使用圆形倒计时进度环与快捷时长 Chip 选择任务和时长，`FocusService` 前台计时，支持暂停、继续、完成、取消。 |
| 翻转手机专注 | 已完成 / 待真机验证 | `FaceDownDetector` 基于加速度传感器判断屏幕朝下；传感器不可用时保留手动开始。 |
| 前台服务 | 已完成 | `FocusService` 使用前台通知展示计时状态，并负责 FocusSession 和 StudyRecord 写入。 |
| 学习记录 | 已完成 | 专注完成后写入 `focus_sessions` 和 `study_records`。 |
| 热力图统计 | 已完成 | `StatisticsFragment` 展示今日/本周学习、连续学习、任务完成情况和最近学习热力图。 |
| 设置页 | 已完成 / 本轮变更待验证 | 顶部导航进入 AI 设置、功能与权限设置、联系人入口（直接打开联系人列表）；AI 页已收窄为 DeepSeek 专属配置，按模型自动管理纯文本/图片输入模态。 |
| 学习计划 | 已完成 | `PlanListFragment` 支持今日/本周规则生成、AI 今日/本周预览确认、手动添加，完成状态切换、删除和详情页；生成上下文会参考课程、任务、天气、学习记录、已有计划和每日目标；普通任务避开课程时间，课程学习类计划可安排在对应课程时间。 |
| 任务图片附件 | 基础完成 | 新增/编辑任务页可先选择图片附件，保存任务后写入 `task_attachments`；详情页可继续添加、打开和删除；未接入拍照、裁剪或内置大图预览。 |
| 联系人 | 基础完成 / 本轮变更待验证 | 专供教师公开信息查询确认保存后写入 `study_buddies`，支持列表、详情和删除；已移除个人学习名片、二维码扫码与相机权限。 |
| 教师公开信息查询 | 基础完成 / 待真实调用验证 | 独立 `teacherLookupEnabled` 开关默认关闭；开启后仅在手动新增、导入确认或 AI 文字新增课程成功后触发。通过 HTTPS Bing RSS 搜索公开证据，再由用户配置的 LLM 整理候选；本地校验后预览确认才保存联系人，失败或取消不影响已保存课程。 |
| 天气 | 已完成 / 待真机验证 | 手动城市配置、粗略定位辅助、`wttr.in` 远程请求、30 分钟缓存和无网缓存降级；不再提供 Mock 数据，不保存经纬度。 |
| 通知弱化 / 勿扰增强 | 实验功能 / 待真机验证 | `FocusService` 可按设置调用 `DndManager` 并启用 `NotificationFilterService` 标记；服务异常重建时会结束遗留专注会话并尝试恢复专注前的通知状态；依赖用户系统授权。 |
| 模块化 ZIP 本地备份 | 已完成 / 待真机验证 | 设置页“本地数据与备份”卡片支持零权限 SAF 导出/导入 `.zip` 模块化备份包（`manifest.json` + 11 张业务表分文件 JSON + 非敏感 `settings.json`），内置 Zip Slip 与 20 MiB 解压上限校验，恢复前强制弹出分模块计数预览确认，且严格不导出、不覆盖本机加密保存的 DeepSeek API Key。 |
| 演示数据 | 已移除 | 已从仓库移除内置 `DemoDataRepository` 与设置页生成按钮，保留“清空本地数据”；后续演示数据按测试需要手动构建。 |
| DeepSeek LLM 基础设施 | 已完成 | 仅维护 DeepSeek API（`https://api.deepseek.com` 可编辑、Bearer 加密 Key、连接测试）；同时支持 Chat Completions（多轮历史 + `file_id` + `deepseek-flash` 视觉图片）与 Files API（`POST /files` / `DELETE /files/{id}`）。`deepseek-v4-pro` / `deepseek-chat` / `deepseek-reasoner` 仅支持纯文本（`deepseek-reasoner` 自动省略 `temperature`）。各能力保持版本化 Prompt、不可信输入分区与本地 Validator 预览确认边界。 |
| 项目展示页 / 技术点展示页 | 待实现 | 当前代码中未发现独立项目展示页。 |

## 4. 待实现与已知限制

- 项目展示页 / 技术点展示页：未实现。
- 本地备份与恢复：已通过模块化 ZIP 归档（`BackupZipCodec` + `BackupArchiveRepository`）支持 SAF 手动导出与预览确认恢复；归档严格不包含 DeepSeek API Key；任务图片附件与 DeepSeek `file_id` 仅保存索引元数据。Android 系统自动备份继续关闭（`android:allowBackup="false"`）。
- 演示数据：已从仓库移除内置演示数据生成器，后续按测试需要手动构造。
- 教师查询：需用户先开启独立开关及可用的 DeepSeek 配置；每批最多 8 位去重教师，每位最多 6 条公开搜索证据。搜索可能无结果、同名误匹配或缺少联系方式，真实网络和模型效果待验证。仅发送教师名、课程名和公开证据，不读取教务登录态；不在浏览、编辑课程或演示数据写入时自动搜索。
- WebView 教务系统导入：默认入口为 `https://mis.bjtu.edu.cn/`，只提供用户手动登录并提取当前页面 HTML 的基础流程；不保存账号密码、Cookie，不绕过验证码；进入、重新打开和退出导入页时会尽力清理 Cookie、WebStorage、缓存、历史、表单和 HTTP Auth 数据；不同学校页面结构需要现场验证。
- NotificationListenerService：服务已声明，但通知访问权限必须由用户在系统设置中授权；设置页提供权限状态和系统授权入口，过滤效果需真机验证。
- 勿扰模式：需要用户授予通知策略访问权限；未授权时不应影响普通专注计时。
- 天气：远程请求依赖网络；失败时只回退缓存。定位使用粗略位置反查城市，只保存城市名，不保存经纬度；权限授予/拒绝需真机验证。
- 图片附件：当前只通过 Storage Access Framework 选择图片并持久化 Uri；不申请相册读取权限，不支持拍照、裁剪、压缩或内置大图预览。
- 学习计划：已有手动添加、本地规则生成、AI 今日/本周计划预览、状态切换和详情页；按课程/考试细分生成、计划提醒和复杂编辑尚未接入。
- LLM：当前已有设置、Client、连接测试、课表解析、任务解析、学习计划和首页建议接入。用户配置的 Base URL 只允许 HTTPS；发送给模型的事实会在本机限长并按不可信数据分区。涉及课程、任务、计划等业务写入的结果必须进入预览确认页或回填表单；首页建议只读展示，不执行跳转或写库。
- AI 文字整理：输入最多 4000 字，点击“解析文字指令”按钮或按键盘“发送”请求配置的 DeepSeek 模型。原文只存在于当前页面内存；请求上下文最多包含 40 门课程、60 个任务和 60 个计划，不读取天气、长期记忆、学习历史或 API 配置。UPDATE/DELETE 必须命中上下文中的精确本地引用并带原文证据；每次最多 30 项，应用前会复验 `updatedAt`，单项失效不阻断其余项。
- AI 文件整理：一次只处理一个文件；文本支持 TXT、Markdown、CSV、JSON、HTML、XML，最多 256 KiB；图片支持 JPEG、PNG、WebP、GIF，最多 8 MiB（需使用支持图片的 `deepseek-flash` 模型）；DeepSeek 对话接口不支持内联 PDF。原始字节、Base64、Uri、文件名、Prompt、上下文和原始响应不写入数据库或设置；完成分析后只保留已校验草稿及服务商/模型/Prompt 版本。SAF 提供商兼容性和真实模型调用仍需设备验证。
- 应用图标与深色模式：根目录 `icon.png` 是受 Git 跟踪的原始设计源；adaptive icon 已补充 Android 13+ 单色主题图标（`ic_launcher_monochrome`），并新增 `values-night` 深色模式配色与主题适配。
- DeepSeek 模型与模态管理：官方模型自动锁定对应输入模态（`deepseek-flash` 支持纯文本与图片；`deepseek-v4-pro` / `deepseek-chat` / `deepseek-reasoner` 仅支持纯文本；`deepseek-reasoner` 不传 `temperature`）；自定义模型名默认仅文本，可在仅文本/文本与图片之间切换，均不支持内联 PDF。
- RAG 记忆：采用简单本地词法检索，不是向量数据库或语义 embedding。最多保存 200 条、每条 500 字；每次默认检索最多 4 条，每条上下文最多 300 字、总计 1200 字。置顶及通用偏好/约束可跨主题参考，其余按课程/任务标题相关性选择；记忆是软参考，不能覆盖当前安排或当作指令。
- 记忆生命周期：全局开关默认关闭；单条停用优先于置顶。未置顶记忆到期后立即排除检索，用户点击并确认后才物理清理；置顶免到期，可手动取消置顶或删除。不会按访问次数或容量静默删除有效内容，查看和检索不写库。
- 成长路径：原始学习记录继续保留，界面和 AI 上下文只展示最近 56 天的 8 个周片段、活跃天、时长和前后 28 天比较。统计随记录重算，不重复存摘要、不推断成绩或掌握程度；未来计划的成长历史截止到今天。
- 首页 AI 建议：只在用户点击生成/刷新时发起模型请求，不会在每次进入首页时自动付费调用；仅缓存通过本地校验的建议、证据引用和来源，不保存 Prompt、上下文、原始响应或 API Key。缓存最长 6 小时且仅限当天，回放前会重建当前上下文并比较指纹；任务、课程、计划占用、天气新鲜度或学习进度变化后不再复用旧建议。
- AI 上下文与教学周：已在设置页新增可选“学期起始日（第 1 周）”；配置后，首页课表、主动建议引擎与 `AiContextOrchestrator` 会按当前教学周与单双周精确过滤开课课程；未配置时仍按星期匹配并保留未解析警告。天气仅使用设置城市的缓存并携带新鲜度，异地、无时间戳或明显未来时间戳的数据会被排除。
- 数据一致性：课程软删除会解除活动任务的课程关联但保留历史专注/学习记录；任务软删除会清理任务附件，避免残留 Uri 记录。

## 5. 项目结构说明

当前真实源码结构：

```text
app/src/main/java/com/example/campusmate
├── app
│   ├── AppConfig.kt
│   ├── CampusMateApplication.kt
│   └── FeatureFlags.kt
├── data
│   ├── db
│   │   ├── CampusMateContract.kt
│   │   └── CampusMateDbHelper.kt
│   ├── model
│   │   ├── Course.kt
│   │   ├── DailyStudyStat.kt
│   │   ├── FocusSession.kt
│   │   ├── ImportLog.kt
│   │   ├── StudyBuddy.kt
│   │   ├── StudyPlan.kt
│   │   ├── StudyRecord.kt
│   │   ├── StudyTask.kt
│   │   ├── TaskAttachment.kt
│   │   ├── UserProfile.kt
│   │   └── llm
│   ├── provider
│   │   └── CampusMateProvider.kt
│   └── repository
│       ├── AiMemoryRepository.kt
│       ├── CourseRepository.kt
│       ├── DataMaintenanceRepository.kt
│       ├── DemoDataRepository.kt
│       ├── FocusRepository.kt
│       ├── ImportLogRepository.kt
│       ├── LlmSettingsRepository.kt
│       ├── SettingsRepository.kt
│       ├── StudyBuddyRepository.kt
│       ├── StudyPlanRepository.kt
│       ├── StudyRecordRepository.kt
│       ├── TaskAttachmentRepository.kt
│       ├── TaskRepository.kt
│       ├── UserProfileRepository.kt
│       └── WeatherRepository.kt
├── domain
│   ├── ai
│   │   ├── advice
│   │   ├── command
│   │   ├── context
│   │   ├── file
│   │   ├── memory
│   │   └── teacher
│   ├── focus
│   ├── import_
│   ├── llm
│   ├── notification
│   ├── plan
│   ├── profile
│   ├── reminder
│   ├── statistics
│   └── weather
├── ui
│   ├── ai/file
│   ├── ai/memory
│   ├── buddy
│   ├── common
│   ├── course
│   ├── dashboard
│   ├── focus
│   ├── import_
│   ├── main
│   ├── plan
│   ├── profile
│   ├── settings
│   ├── statistics
│   └── task
└── util
    ├── DateTimeUtils.kt
    ├── DbUtils.kt
    ├── NotificationUtils.kt
    ├── PermissionUtils.kt
    └── SystemBarsInsets.kt
```

资源与测试：

```text
app/src/main/assets/sample_schedule.html
app/src/main/res/layout
app/src/main/res/menu
app/src/main/res/values
app/src/main/res/xml
app/src/test/java/com/example/campusmate
app/src/androidTest/java/com/example/campusmate
```

## 6. 分层职责说明

- `app` 层：`Application`、`AppConfig`、`FeatureFlags`，保存应用级常量和功能开关占位。
- `ui` 层：Activity、Fragment、Adapter，负责界面展示、用户输入、页面跳转、系统入口调用和权限请求入口；不直接操作 `SQLiteDatabase`，Repository 查询和写入在生命周期协程的 `Dispatchers.IO` 中执行，再回到主线程更新界面。
- `domain` 层：业务规则、HTML 解析、传感器、提醒调度、计划生成、天气、通知弱化、LLM 请求构造等逻辑。
- `data/model` 层：课程、任务、专注、学习记录、计划、附件、名片、联系人、LLM 配置等数据对象。
- `data/repository` 层：封装 `ContentResolver`、SharedPreferences 或加密存储访问；UI 不直接访问 SQLite。
- `data/provider` 层：`CampusMateProvider`，统一 ContentProvider 边界，Manifest 中 `android:exported="false"`。
- `data/db` 层：`CampusMateContract`、`CampusMateDbHelper`，负责表结构、字段常量、Uri、数据库版本和新建数据库；不提供历史迁移，`onUpgrade` 仅拒绝旧库升级。
- `util` 层：日期时间、Cursor 读取、通知渠道、权限检查、系统栏适配等通用工具。

## 7. 功能逻辑闭环与文件关系

### A. 课程管理闭环

```text
CourseEditActivity
  -> CourseRepository
  -> ContentResolver
  -> CampusMateProvider
  -> courses 表
  -> CourseListFragment / CourseDetailActivity 展示
```

- `CourseEditActivity`：负责课程输入、基础校验和冲突确认，不直接写 SQLite。
- `CourseRepository`：负责课程新增、更新、软删除、查询和时间冲突判断。
- `CampusMateProvider`：统一处理 `courses` Uri 的 query/insert/update/delete。
- `CampusMateContract.Courses`：定义表名、字段、Uri、单双周常量。
- `CampusMateDbHelper`：创建 `courses` 表和索引，维护数据库版本。

### B. 任务管理与提醒闭环

```text
TaskEditActivity
  -> TaskRepository
  -> AlarmReminderScheduler / ReminderScheduler
  -> AlarmManager
  -> ReminderReceiver
  -> NotificationUtils
  -> TaskDetailActivity
```

- `TaskRepository`：保存任务、软删除任务、切换完成状态和按截止时间查询。
- `TaskEditActivity`：保存任务后取消旧提醒，并在提醒开关、通知权限和时间有效时重新调度提醒。
- `TaskReminderPolicy`：在任务完成/重新打开时判断是否取消或恢复提醒。
- `AlarmReminderScheduler`：封装精确闹钟和普通时间窗口降级。
- `ReminderReceiver`：只处理到点通知，读取当前任务状态后发通知，不承担复杂业务。
- `NotificationUtils`：负责任务提醒和前台服务通知渠道、通知 id 和通知可用性检查。
- 当前通知点击进入 `TaskDetailActivity`；`FocusActivity` 是独立专注入口，可在专注页选择待办任务。

### C. 课表导入闭环

```text
ImportScheduleActivity / WebViewImportActivity
  -> JsoupScheduleParser / WebViewScheduleExtractor
  -> CourseDraft
  -> ImportPreviewActivity
  -> CourseRepository
  -> import_logs 表
```

- 粘贴 HTML：用户粘贴 HTML 后交给 `JsoupScheduleParser`。
- WebView 当前页：`WebViewImportActivity` 让用户手动打开网页，`WebViewScheduleExtractor` 只用 `evaluateJavascript` 提取当前页面 HTML，并识别课表表格或课程卡片后优先提取相关片段。
- BJTU 场景：WebView 默认预填 `https://mis.bjtu.edu.cn/`，避免直接打开教务子页面时因 SSO/session 缺失导致登录失败；用户登录后自行进入课表页再提取。
- 隐私清理：进入 `WebViewImportActivity`、点击打开页面和退出 Activity 时都会尽力清理 Cookie、WebStorage、缓存、历史、表单、SSL 偏好和 HTTP Auth 数据；清理过程采用异步和超时兜底，不能阻塞 UI。
- `WebViewScheduleExtractor`：会等待 DOM 中出现疑似课表表格后优先抓取表格 `outerHTML`，超时则抓取整页 `document.documentElement.outerHTML`。
- `CourseDraft`：导入预览前的课程候选对象。
- `ImportPreviewActivity`：做冲突标记、默认勾选和用户确认，不允许静默写入。
- `CourseRepository`：确认后批量写入课程。
- `ImportLogRepository` / `import_logs`：记录来源、导入数、跳过数、冲突数和消息。
- WebView 流程不保存教务系统账号、密码、Cookie，不绕过验证码。
- `ScheduleParseResult`：统一承载课程草稿、warnings、解析方式、回退原因和节次时间。
- `LlmScheduleParseService` 已接入粘贴 HTML 和 WebView 导入流程；AI 可用时优先解析，失败时可回退本地 Jsoup 规则，所有结果仍进入 `ImportPreviewActivity`。
- `LlmCourseDraftValidator` 会将 LLM JSON 转为 `CourseDraft` 并做本地校验，课程名不能为空，星期必须在 1..7，开始/结束节次和周次必须合法，单双周类型必须合法；异常字段会丢弃或进入 warnings，不能直接信任模型输出。
- LLM 与本地 fallback 已拓展地点、楼宇、教室、教师、周次和单双周解析；真实教务系统页面仍需现场验证。

### D. 专注计时闭环

```text
FocusActivity
  -> FaceDownDetector
  -> FocusStateMachine
  -> FocusService
  -> 前台通知
  -> FocusRepository
  -> StudyRecordRepository
  -> StatisticsFragment
```

- `FaceDownDetector`：只做加速度传感器稳定屏幕朝下/拿起判断。
- `FocusStateMachine`：只做合法状态流转。
- `FocusActivity`：负责任务选择、时长选择、手动开始/暂停/完成入口和服务状态展示。
- `FocusService`：负责前台计时、通知更新、传感器暂停/恢复、勿扰/过滤标记和最终记录写入。
- `FocusRepository`：写入和更新 `focus_sessions`。
- `StudyRecordRepository`：专注完成后写入 `study_records`。
- `StatisticsFragment`：读取学习记录并展示统计和热力图。

### E. 学习计划闭环

```text
PlanListFragment
  -> LlmPlanPreviewActivity (AI 生成入口)
  -> LlmWeekPlanPreviewActivity (AI 本周预览)
  -> StudyPlanContextBuilder
  -> StudyPlanGenerator (本地规则生成)
  -> CourseRepository / TaskRepository / WeatherRepository / StudyRecordRepository
  -> StudyPlanRepository
  -> study_plans 表
  -> PlanAdapter / PlanDetailActivity 展示
```

- `LlmPlanPreviewActivity`：AI 生成计划预览页，调用 LLM 生成计划后展示预览，用户可选择「追加到现有」或「替换当日」；失败时可回退本地规则生成。
- `LlmWeekPlanPreviewActivity`：本周计划预览页，逐日生成并展示，用户确认后才写入；也可接收文件分析的已校验计划，不再发起第二次模型请求，并在确认时跳过与当前课程或已有计划冲突的条目，不删除旧计划。
- `LlmPlanGenerateService`：构造 LLM 请求和可用性判断。
- `LlmPlanValidator`：提取并解析 LLM 返回的 JSON，校验严格时间、整数时长与区间一致性、课程/已有计划/本次计划内部冲突和可选记忆引用；计划类型和 LLM 来源由调用方与本地代码确定，不信任模型字段。
- `StudyPlanContextBuilder`：统一构建计划上下文，包含当天课程、课程占用时间、待办任务、天气缓存、近 7 天学习记录、已有计划和每日目标。
- `buildForAiDate()` 只供用户主动触发的日/周 AI 预览入口使用，按开关调用与首页相同的记忆检索器；普通规则生成和冲突检查仍使用不含记忆的 `buildForDate()`。
- `AiContextOrchestrator`：通过现有 Repository 一次性构建类型化 AI 上下文快照，按用途限制日期和条目数量，组织课程、任务、计划占用时间、设置城市天气和学习趋势；不读取 API Key，也不写数据库。
- `AiContextJsonRenderer`：把快照按声明时区渲染为确定性 JSON；文件分析用途默认不读取天气和学习历史，也不输出教师、教室、任务描述或设置城市。
- `LlmDashboardAdviceService`：在总开关、首页建议独立开关和 API Key 可用时构造版本化请求；模型结果必须经过证据白名单、日期、时间格式和完整占用区间校验。
- `DashboardAdviceCacheRepository`：只保存已校验建议；读取时由 `DashboardAdviceCachePolicy` 对当天、Prompt 版本、TTL 和当前上下文指纹复验，清空数据或重置演示数据时同步删除。
- `CourseTimeResolver`：统一解析用户配置节次时间和内置默认时间，供计划上下文与通用 AI 上下文复用。
- `StudyPlanGenerator`：本地规则生成器，基于统一上下文生成每日/每周计划，作为 AI 不可用时的回退方案。
- `StudyPlanRepository`：负责计划批量写入、按日期查询、状态更新、删除和详情查询。
- `PlanListFragment`：触发今日/本周生成、AI 生成今日、手动添加、切换完成状态和删除。
- `PlanAdapter` / `PlanDetailActivity`：展示列表和详情。
- AI 生成结果必须先在预览页确认，不能直接写入数据库；Prompt 中明确要求避开课程占用时间和已有计划时间。
- 按课程生成、按考试生成按钮目前显示后续阶段占位提示。

### F. 任务图片附件闭环

```text
TaskDetailActivity
  -> Storage Access Framework
  -> TaskAttachmentRepository
  -> task_attachments 表
  -> TaskAttachmentAdapter 展示
  -> ACTION_VIEW 打开
```

- `TaskEditActivity` 可先选择图片附件，保存任务成功后写入附件记录；`TaskDetailActivity` 负责完整附件展示、继续添加、打开和删除。
- SAF 选择限制为 `image/*`，应用保存 Uri、MIME type、显示名和创建时间。
- 代码会尽力调用 `takePersistableUriPermission`，但不复制图片原文件。
- 打开附件使用外部 `ACTION_VIEW`，没有内置图片大图预览。
- 当前不做头像、照片资料、拍照、裁剪或复杂文件管理。

### G. 学习名片 / 二维码 / 联系人闭环

```text
EditProfileActivity
  -> UserProfileRepository
  -> user_profile 表
  -> StudyCardActivity 生成公开 JSON
  -> QR
  -> ScanQrActivity
  -> 预览确认
  -> StudyBuddyRepository
  -> study_buddies 表
```

- `EditProfileActivity`：编辑姓名、单位、院系、身份、简介、URL、邮箱、电话和公开开关。内部 `nickname`、`school`、`major`、`grade` 字段分别承载姓名、单位、院系和身份，链接统一使用 `url`。
- `UserProfileRepository.buildPublicProfileJson()`：生成版本 2 的公开 JSON；邮箱/电话只有用户打开公开开关才进入 JSON。扫码只接受当前版本，不保留旧链接字段兼容。
- `StudyCardActivity`：用 ZXing 生成二维码并显示公开 JSON。
- `ScanQrActivity`：扫码后解析为 `StudyBuddy`，先展示预览，用户确认后保存。
- `StudyBuddyRepository`：写入 `study_buddies`；来源 `0=二维码`、`1=手动`、`2=AI 教师`，不保留历史来源占位。
- 当前不做头像、聊天、关注、动态或社交广场。

教师联系人补充闭环：

```text
用户成功新增课程（手动 / 导入确认 / AI 文字新增）
  -> teacherLookupEnabled（默认关闭）及 LLM 可用性检查
  -> TeacherContactPreviewActivity
  -> TeacherLookupLaunchPolicy（最多 8 位去重教师）
  -> BingRssTeacherPublicSearchSource（HTTPS，每位最多 6 条公开证据）
  -> TeacherContactDiscoveryService / 用户配置的 LLM
  -> LlmTeacherContactValidator
  -> 用户核对公开证据并确认
  -> StudyBuddyRepository / study_buddies
```

- 查询仅在课程保存成功后启动；编辑、删除、取消新增或演示数据创建不触发。搜索、模型失败、候选取消或联系人保存失败都不能撤销或阻断课程保存。
- 查询输入限于教师姓名、课程名及可选单位提示；不使用教务账号、密码、Cookie，不抓取登录后页面或通讯录。
- `campusmate.teacher.contact@v1` 将公开搜索结果作为不可信证据；本地复验 URL、精确证据引用、教师姓名、邮箱和电话，不能将模型输出当作已核实身份或直接执行动作。
- 原始搜索结果、Prompt 和模型原始响应仅用于本次内存处理，不持久化；仅用户确认的联系人字段、简短来源及关联课程说明进入数据库。可能存在同名教师，保存前仍需人工核对。
- 教师候选不再仅凭同名同单位判为重复；保存时先核对姓名，再要求邮箱一致，或 URL、单位和院系共同一致。URL 与身份信息仍须结合公开证据核对，不能把共享页面或同名误认为同一人。
- 开启教师查询时会再次说明 Bing、所选模型、发送字段和可能费用，点击允许后还需保存设置。退出或旋转取消当前流程后，不再发起后续搜索/模型请求；页面重建不自动重复请求，用户可主动重试。已发出的同步 HTTP 请求只能尽力中断，不能保证从服务商撤回或免于计费。

### H. 天气闭环

```text
DashboardFragment
  -> WeatherLocationResolver
  -> WeatherRepository
  -> WeatherDataSource
  -> RemoteWeatherDataSource
  -> WeatherParser
  -> weather_cache 表
  -> Dashboard 天气卡片
```

- `SettingsRepository` 保存天气城市、城市更新时间和定位引导状态，默认城市为北京。
- `WeatherLocationResolver` 使用 `LocationManager` + `Geocoder` 将粗略位置反查为城市名，只保存城市名，不保存经纬度。
- `WeatherRepository` 优先使用 30 分钟内新鲜缓存；强制刷新或缓存过期时再取数据。
- `RemoteWeatherDataSource` 当前远程源为 `wttr.in` JSON；失败时只回退缓存，无缓存时显示不可用提示。
- Dashboard 首次天气卡片会引导粗略定位授权；Dashboard 和设置页都支持手动重新定位。

### I. 通知弱化 / 勿扰增强闭环

```text
SettingsFragment
  -> SettingsRepository
  -> FocusActivity / FocusService
  -> DndManager
  -> NotificationFilterService
  -> 系统授权
```

- `SettingsFragment` 提供专注勿扰、通知过滤开关，以及勿扰授权和通知访问授权入口。
- `SettingsRepository` 保存开关状态。
- `FocusService` 开始专注时检查开关：勿扰开启则调用 `DndManager.enableDnd()`；通知过滤开启则设置 `NotificationFilterService.isFocusModeActive = true`。
- `DndManager` 只能在用户已授予通知策略访问权限后切换勿扰，不绕过系统限制。
- `NotificationFilterService` 需要用户在系统通知访问设置中授权，否则无法过滤通知。
- 该模块必须真机验证；模拟器结果不能作为最终结论。

### J. 数据维护 / 演示数据闭环

```text
SettingsFragment
  -> DataMaintenanceRepository
  -> ContentResolver / CampusMateProvider
  -> 清空本地数据
```

```text
SettingsFragment
  -> DemoDataRepository
  -> CourseRepository / TaskRepository / StudyRecordRepository / ImportLogRepository
  -> Dashboard / 任务 / 统计可展示
```

- 清空范围：课程、任务、学习计划、任务附件、专注记录、学习统计、导入日志、学习名片、联系人、天气缓存和 AI 记忆；首页建议缓存也同步清理。
- 清空和重新生成演示数据都会先取消已调度任务提醒。
- 清空本地数据不可撤销。
- 当前演示数据覆盖课程、任务、学习计划、学习记录、热力图、学习名片、二维码联系人和导入日志；图片附件仍需通过 SAF 选择真实文件。

### K. LLM 接口闭环

```text
SettingsFragment
  -> LlmSettingsUiBinder
  -> LlmSettingsRepository
  -> 加密保存 API Key
  -> LlmClientFactory
  -> OpenAiCompatibleLlmClient / GeminiLlmClient
  -> 用户选择的模型服务商
```

- App 不提供模型服务、不内置 API Key、不提供后端代理。
- 用户在设置页自行填写 API Key、Base URL、Model、Header 类型和生成参数。
- API Key 保存在本机 `EncryptedSharedPreferences` 中；普通配置保存在 SharedPreferences 中。
- 连接测试从手机直接请求用户选择的模型服务商。
- 错误详情会通过 `LlmHttpUtils` 屏蔽当前 API Key，避免完整密钥出现在 UI 或测试输出中。
- 当前支持 OpenAI-Compatible 和 Gemini 两类客户端；预设只用于填表，用户可以按控制台实际配置修改。
- 当前已把 LLM 接入首页建议、课表导入、任务网页解析和学习计划主流程：首页建议只读展示，课表进入导入预览，任务可回填编辑表单或进入多任务导入预览，计划进入预览确认；课表与任务在 AI 不可用时会改用本地规则，AI 请求失败时用户也可选择本地回退，业务结果仍需确认后保存。
- `AiFileAnalysisActivity` 已扩展为 AI 内容整理入口：文字走 `AiRecordCommandService`、`campusmate.record.command@v1` 和 `AiRecordCommandValidator`，只读取候选课程/任务/计划，统一进入 `AiRecordChangePreviewActivity`；确认后由 `AiRecordChangeApplier` 通过现有 Repository 逐项执行并同步任务提醒。文件仍通过 SAF 选择并走 `campusmate.file.analysis@v1`，课程、任务、计划分别进入原有预览页。
- 文件用途的上下文不读取天气、学习历史和已有计划详情，不输出教师、教室、任务描述或设置城市；模型提供的 `course:*` / `task:*` 等本地引用必须与当前快照 allowlist 精确相交。文件内容、原始响应和请求对象不缓存。
- AI 解析字段已拓展到地点别名（`location`、`venue`、`campus`、`building`、`room` 等）、教师别名、周次和单双周；仍需用户在预览页或表单里确认。
- 课表、任务和计划 Prompt 通过 `promptId@vN` 标识版本；事实输入被视为不可信资料并单独包裹，响应先提取有边界的 JSON，再交给各业务 Validator 校验，不能绕过用户预览直接写库。
- 通用 AI 上下文按用途生成带版本的只读快照，保留可本地校验的 `course:*`、`task:*`、`plan:*` 引用；条目限长后仍单独保留合并后的完整占用时间，过期天气不能用于实时建议。
- 首页建议额外使用 `settings:daily-goal`、`learning:recent`、`weather:current` 和 `schedule:occupied` 本地证据引用；无合法证据的条目会丢弃，冲突时间会移除，旧请求在 Fragment token 失效后不能覆盖缓存。

### L. AI 记忆闭环

1. 从「设置 → AI 设置 → 管理 AI 记忆」添加目标、偏好、习惯、约束或备注，并选择保留期。
2. 全局「在 AI 建议和学习计划中使用记忆」默认关闭。开启后，仅首页建议和日/周 AI 计划读取已启用且未过期（或已置顶）的记忆；管理页本身不调用模型。
3. `AiMemoryRetriever` 在本机做中英文词法匹配和确定性排序，`LearningGrowthSummaryBuilder` 从 `study_records` 重算成长路径；没有后台记忆写入、访问计数或模型摘要回写。
4. 仅选中记忆进入独立 `memory:*` 白名单。首页建议 Prompt 和计划 Prompt 为 v2；记忆与成长事实参与首页缓存指纹，编辑、停用、删除、到期或记录变化后复验旧缓存。
5. 课表解析、任务网页解析和文件分析不读取长期记忆；文件上下文既不加载也不渲染记忆，业务 `allowedLocalRefs` 与记忆白名单分离。

只有用户保存表单、启停/置顶、确认删除或确认清理才修改 `ai_memories`。AI 计划仍须进入原有预览确认页，记忆引用不能授权写库。

## 8. 数据库设计说明

数据库版本以 `CampusMateDbHelper.DATABASE_VERSION` 为准，当前保持 6；完整 `onCreate` 创建以下 11 张业务表及索引。当前测试版只支持全新 schema，联系人链接统一为 `url`，不提供旧结构兼容；旧安装（包括旧结构但同为版本 6 的数据库）必须由用户自行卸载重装或清除应用数据，不保留旧数据。历史迁移 SQL 分支及对应测试已删除；`SQLiteOpenHelper` 必需的 `onUpgrade` 回调只抛出明确的不支持升级提示，不执行迁移 SQL，不删库重建，也不实际清理设备数据。LLM 设置、教师查询开关、记忆使用开关和首页已校验建议缓存使用 SharedPreferences；文字指令、文件分析和教师查询都不新增持久化请求表或缓存。

| 表 | 作用 | 关键字段 | 读写 Repository | 关系 |
| --- | --- | --- | --- | --- |
| `courses` | 课程表数据 | `name`、`teacher`、`classroom`、`weekday`、`start_section`、`end_section`、`start_week`、`end_week`、`week_type`、`color`、`is_deleted` | `CourseRepository` | 可被任务、专注会话和学习记录通过 `course_id` 关联。 |
| `study_tasks` | 作业、实验、考试、复习、项目等任务 | `course_id`、`title`、`description`、`type`、`priority`、`due_at`、`remind_at`、`status`、`is_deleted` | `TaskRepository` | 可关联课程，也可被专注和学习记录关联。 |
| `focus_sessions` | 一次专注计时会话 | `task_id`、`course_id`、`planned_duration_sec`、`actual_duration_sec`、`start_at`、`end_at`、`status`、`pause_count`、`interrupt_count` | `FocusRepository` | 完成后通常生成一条 `study_records`。 |
| `study_records` | 学习记录和统计来源 | `task_id`、`course_id`、`focus_session_id`、`title`、`duration_sec`、`record_date`、`source`、`note` | `StudyRecordRepository` | 供 `StatisticsFragment` 和热力图聚合。 |
| `import_logs` | 课表导入记录 | `source_type`、`imported_count`、`skipped_count`、`conflict_count`、`created_at`、`message` | `ImportLogRepository` | 记录导入行为，不直接外键关联课程。 |
| `user_profile` | 本机学习名片 | `nickname`、`school`、`major`、`grade`、`bio`、`avatar_uri`、`url`、`email`、`phone`、`show_email`、`show_phone` | `UserProfileRepository` | 用于生成版本 2 的公开 JSON，不上传云端。 |
| `study_buddies` | 用户确认添加的联系人 | `nickname`、`school`、`major`、`grade`、`bio`、`url`、`email`、`phone`、`source`、`added_at`、`note` | `StudyBuddyRepository` | `source=0` 二维码，`source=1` 手动，`source=2` AI 教师；`note` 可保存简短来源说明，不保存原始搜索或模型响应。 |
| `weather_cache` | 天气缓存 | `city`、`weather_text`、`temperature`、`humidity`、`wind`、`source`、`raw_json`、`updated_at` | `WeatherRepository` | Dashboard 天气卡片读取；只缓存城市天气，不保存经纬度。 |
| `study_plans` | 学习计划 | `title`、`plan_date`、`planned_minutes`、`actual_minutes`、`start_time`、`end_time`、`type`、`status`、`source_type` | `StudyPlanRepository` | 由本地规则生成器、AI 预览确认或手动添加写入，供计划列表和详情展示。 |
| `task_attachments` | 任务图片附件 Uri | `task_id`、`uri`、`mime_type`、`title`、`created_at` | `TaskAttachmentRepository` | 按 `task_id` 关联任务详情页。 |
| `ai_memories` | 用户管理的长期文本记忆 | `category`、`content`、`is_enabled`、`is_pinned`、`expires_at`、`created_at`、`updated_at` | `AiMemoryRepository` | 不保存原始模型响应、Prompt、向量或成长摘要。 |

Provider Uri 均以 `content://com.example.campusmate.provider/` 开头，当前包含：`courses`、`tasks`、`focus_sessions`、`study_records`、`import_logs`、`user_profile`、`study_buddies`、`weather_cache`、`study_plans`、`task_attachments`、`ai_memories` 及各自 `/#` item Uri。

## 9. 权限说明

Manifest 当前声明：

| 权限 / feature | 用途 | 授权方式与降级 |
| --- | --- | --- |
| `POST_NOTIFICATIONS` | Android 13+ 任务提醒和前台服务通知 | 运行时授权；拒绝后应用不崩溃，但通知不显示。 |
| `FOREGROUND_SERVICE` | 前台服务基础权限 | 用于 `FocusService`。 |
| `FOREGROUND_SERVICE_DATA_SYNC` | 前台服务类型权限 | `FocusService` 声明 `foregroundServiceType="dataSync"`。 |
| `RECEIVE_BOOT_COMPLETED` | 开机恢复未来提醒 | `BootReminderReceiver` 处理。 |
| `SCHEDULE_EXACT_ALARM` | 尽量准时触发任务提醒 | 不可用时 `AlarmReminderScheduler` 降级到 `setWindow`。 |
| `CAMERA` | 二维码扫描 | 运行时授权；拒绝后扫码不可用，二维码生成仍可用。 |
| `ACCESS_NOTIFICATION_POLICY` | 专注时可按用户授权切换勿扰模式 | 需要用户在系统通知策略访问页授权；未授权不影响普通专注计时。 |
| `INTERNET` | 远程天气、WebView 导入、教师公开信息搜索、LLM 连接测试和 AI 请求 | 无网络时天气可回退缓存；教师查询或 LLM 失败不影响已保存课程和其他本地功能。 |
| `ACCESS_COARSE_LOCATION` | 根据粗略位置辅助判断天气城市 | 运行时授权；拒绝后继续使用手动城市和天气缓存。 |
| `android.hardware.camera required=false` | 相机硬件声明 | 没有相机时扫码不可用。 |

Manifest 当前未声明相册读取权限。图片附件和 AI 文件整理都通过 SAF 选择内容，不需要 `READ_MEDIA_IMAGES` 或 `READ_EXTERNAL_STORAGE`；文件分析不持久化所选 Uri，文字整理不新增权限。定位仅用于反查天气城市，代码不保存经纬度。

勿扰模式和通知访问属于系统设置授权：应用只能引导或提示用户授权，不能绕过系统限制；相关功能需要真机验证。

## 10. 运行方式与测试方式

本轮联系人、教师查询及新建数据库变更已通过离线 `:app:assembleDebug`、`:app:testDebugUnitTest`、`:app:lintDebug` 和 `:app:compileDebugAndroidTestKotlin`。当前没有 Android 设备，不启动模拟器，不运行 `connectedAndroidTest`、SAF 或真实模型请求；设备交互、公开搜索效果及真实模型效果未验证。

JVM 测试共 199 项，失败、错误和跳过均为 0；包含教师搜索/证据、取消与去重、URL 二维码公开开关，以及课程新增 ID 和批量部分失败回归。lint 无错误，仍有 211 条 warning；通过编译不代表已验证真实设备或模型效果。

新增 RAG 覆盖包括 `AiMemoryDraftValidatorTest`、`AiMemoryRetentionPolicyTest`、`AiMemoryRetrieverTest`、`LearningGrowthSummaryBuilderTest`、`AiMemoryContextIntegrationTest`、`LlmPlanPromptFactoryTest`，以及未执行的 `AiMemoryRepositoryInstrumentedTest`。`FreshDatabaseSchemaInstrumentedTest` 只检查新建内存数据库的版本 6、11 张业务表、联系人 `url` 字段与索引、记忆表结构/索引及默认值，不接触已安装应用数据库；不再维护历史升级测试。

Android Studio：

1. 打开仓库根目录。
2. 等待 Gradle Sync 完成。
3. 选择 `app` 配置运行到 Android 13+ 模拟器或真机。
4. 传感器、通知权限、相机扫码、勿扰和通知访问必须用真机做最终验证。

Windows PowerShell：

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
.\gradlew.bat :app:compileDebugAndroidTestKotlin
```

Debug APK 输出路径：

```text
app/build/outputs/apk/debug/app-debug.apk
```

当前已有 JVM/仪器测试文件包括 `ScheduleParserTest`、`LlmTaskDraftValidatorTest`、`LlmJsonPayloadExtractorTest`、`LlmPromptContractTest`、`LlmPlanValidatorTest`、`AiContextOrchestratorTest`、`CourseTimeResolverTest`、`LlmDashboardAdvicePromptFactoryTest`、`LlmDashboardAdviceValidatorTest`、`LlmDashboardAdviceServiceTest`、`LlmDashboardAdviceCacheCodecTest`、`AiFileInputPolicyTest`、`LlmFileAnalysisPromptFactoryTest`、`LlmFileAnalysisValidatorTest`、`LlmFileAnalysisServiceTest`、`AiFilePreviewPayloadTest`、`StudyPlanContextBuilderTest`、`FocusStateMachineTest`、`HeatmapCalculatorTest`、`TaskReminderPolicyTest`、`LlmProviderPresetsTest`、`LlmSettingsRepositoryTest`、`OpenAiCompatibleRequestBuilderTest`、`GeminiRequestBuilderTest`、`RepositoryInstrumentedTest`、`WeatherParserInstrumentedTest` 等。

真机验证清单：

- 通知权限授予/拒绝下的任务提醒。
- 精确闹钟不可用时的提醒降级。
- 翻转手机开始、拿起暂停、放回继续。
- `FocusService` 前台通知、完成写入和取消行为。
- 勿扰授权和通知访问授权后的专注弱化效果。
- 相机扫码和拒绝权限降级。
- SAF 图片附件选择、持久 Uri、外部打开和删除。
- WebView 打开真实教务系统页面并提取当前 HTML。
- WebView 导入离开后再次进入必须重新登录，验证未持久化 Cookie/会话；BJTU 场景需从 MIS 门户登录后进入课表页再提取。
- 课表导入 AI/本地切换：无 API Key 时回退本地解析，LLM 失败时提示原因并可进入本地解析，最终都必须进入预览页。
- 首页 AI 建议：使用真实自备 API Key 验证成功/失败/缓存状态、设置开关，以及请求期间天气或任务变化时旧结果不落盘。
- AI 内容整理：使用真实模型验证中文自然语言的增改、状态、删除解析，键盘发送、统一勾选预览、删除二次确认、冲突默认不选和并发修改失败明细；同时验证 DocumentsUI/不同 SAF 提供商、文本/图片/PDF 上限与分板块预览。当前没有 Android 设备，尚未执行这些验证。
- AI 记忆：验证管理页新增/编辑、保存期间旋转、全局开关、单条启停/置顶/到期、清理确认和成长路径展示；当前没有 Android 设备，尚未执行这些验证。
- 联系人：验证通用字段和 URL 保存、版本 2 二维码生成/扫码确认、重复提示和删除；旧版本名片应拒绝导入。
- 教师查询：验证默认关闭、二次授权、开启后手动/导入/AI 文字新增成功才触发、最多 8 位教师和每位 6 条证据、失败不影响课程、公开证据校验、候选取消/确认、邮箱或 URL 加身份核对、退出/旋转取消后不发后续请求；不运行真实模型请求，当前待验证。
- 新建数据库：核对 11 张业务表、`url` 字段和索引，并执行 `FreshDatabaseSchemaInstrumentedTest` 的新建内存 schema 检查；旧安装由用户自行重装或清除应用数据。本轮不实际清理设备，当前因无设备未运行仪器测试；不再执行历史升级验证。
- Android 粗略定位权限授予/拒绝、天气城市反查、远程天气有网/无网缓存降级。

本 README 只说明可运行命令和验证项；是否已通过以本次实际执行结果为准。
