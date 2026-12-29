# AGENTS.md

## 1. 文件用途

本文件只面向 Codex、Cursor、Copilot Chat 等 AI Agent，规定 Agent 在本仓库中理解项目、修改代码、验证结果和维护文档时必须遵守的边界。项目介绍和展示说明看 `README.md`；人类组员的分支、提交、PR 和冲突处理流程看 `CONTRIBUTING.md`。

## 2. 当前仓库事实

Agent 必须以真实文件为准，不得假设不存在的模块已经完成。

- 这是 Android 单模块工程，包含 `settings.gradle.kts`、根 `build.gradle.kts`、`gradle.properties`、`gradlew`、`gradlew.bat`、`gradle/libs.versions.toml` 和 `app/`。
- 主要语言是 Kotlin，源码位于 `app/src/main/java/com/example/campusmate`。
- UI 是 XML View + AppCompat + Fragment + RecyclerView + ConstraintLayout + Material Components；当前没有 Jetpack Compose。
- 本地存储是 `SQLiteOpenHelper` + `ContentProvider` + `ContentResolver` + Repository；当前没有 Room。
- Android Gradle Plugin 来自 `gradle/libs.versions.toml`，当前为 `9.1.1`。
- `app/build.gradle.kts` 当前配置：`applicationId = "com.example.campusmate"`、`minSdk = 33`、`targetSdk = 36`、`compileSdk = 36`、`compileSdkMinor = 1`（即 36.1）、`versionName = "1.0"`。
- `CampusMateDbHelper.DATABASE_NAME = "campus_mate.db"`，`DATABASE_VERSION = 6`。
- 当前测试版只支持全新 schema；完整 `onCreate` 创建 12 张业务表及索引（已移除 `user_profile`，新增 `course_materials` 与 `study_flashcards`）。历史迁移 SQL 和对应测试已删除，`SQLiteOpenHelper` 必需的 `onUpgrade` 仅明确拒绝升级，不迁移、不删库重建。旧安装（含旧结构但同为版本 6）须用户自行卸载重装或清除应用数据；Agent 不实际清理设备数据。
- Manifest 当前声明 `POST_NOTIFICATIONS`、`FOREGROUND_SERVICE`、`FOREGROUND_SERVICE_DATA_SYNC`、`RECEIVE_BOOT_COMPLETED`、`SCHEDULE_EXACT_ALARM`、`ACCESS_NOTIFICATION_POLICY`、`INTERNET`、`ACCESS_COARSE_LOCATION`；已移除 `CAMERA` 权限与相机特性声明；`allowBackup=false`。
- 已使用 Jsoup 做课表 HTML 解析，AndroidX Security Crypto 做 DeepSeek API Key 加密存储（已移除 ZXing 二维码依赖）。
- 已存在模块：Dashboard（含快捷专注、可点击数据卡与本地主动 AI 提醒/建议流）、首页 AI 建议、课程交互式伴学空间（DeepSeek Files API 手动上传课件、可折叠本地缓存课件 AI 摘要、多轮苏格拉底/直答辅导与对话沉淀长期记忆、原生卡片随堂测验与错题转任务/记忆、SM-2 闪卡间隔复习含间隔预览/手动新建编辑删除及跨课程到期闪卡连刷中心）、AI 内容整理（2-Tab 界面、系统分享 `ACTION_SEND` 文本/图片与系统划词 `ACTION_PROCESS_TEXT` 入口、自然语言与截图记录指令、单文件分析及零权限系统日历导出）、模块化 ZIP 本地备份与恢复（SAF 导出/导入、防 Zip Slip 与体积校验、覆盖前预览确认、严格排除 DeepSeek API Key）、本地 RAG 记忆管理与成长路径、学期起始日与教学周计算、课程管理、任务管理、任务提醒、任务 AI 网页解析预填、课表导入、WebView 课表导入基础页、专注计时（含进度环、快捷时长与完成后快测引导）、翻转检测、前台服务、学习记录、热力图统计、设置页、学习计划、任务图片附件、联系人列表、教师公开信息查询、天气定位、通知弱化/勿扰增强、DeepSeek LLM 设置与 Client/Files API 基础设施、LLM 课表解析和 LLM 学习计划预览确认。已移除内置演示数据生成（`DemoDataRepository`）、学习名片、二维码生成/扫码加好友与 NFC。
- 待实现或待增强模块：RAG 语义检索增强、项目展示页/技术点展示页、真实教务系统 WebView 适配增强、学习计划按课程/考试生成和提醒、真实 AI 调用效果验证。
- 当前不做登录、云同步、后端服务、头像/照片资料、个人名片/二维码/NFC 社交、聊天、动态、关注、点赞、评论或社交广场。
- LLM 当前状态：已收窄为仅维护 DeepSeek（移除 Gemini Client 及其他服务商预设）；Base URL 默认 `https://api.deepseek.com`（允许编辑 HTTPS 地址），模型提供 `deepseek-flash`（支持纯文本与 JPEG/PNG/WebP/GIF 图片）、`deepseek-v4-pro` / `deepseek-chat` / `deepseek-reasoner`（仅纯文本，其中 `deepseek-reasoner` 自动省略 `temperature`）及自定义模型名；对话接口不支持内联 PDF，课程资料上传与 PDF/Office 解析通过 `DeepSeekFilesClient`（`POST /files` + `file_id`，须用户手动 SAF 上传并确认解析模式）完成。课表、任务、计划、闪卡、薄弱点记忆和文件保持各自预览确认流程；自然语言记录指令统一进入 `AiRecordChangePreviewActivity`，确认后由 Repository 逐项应用。
- 根目录 `icon.png` 是应用图标原始设计源，必须保持 Git 跟踪；launcher 密度资源可由该原图确定性再生成，不得重新加入忽略规则。
- 当前工作目录未检测到 `.git` 元数据时，Agent 不得声称已创建分支、提交或推送。
- 根目录存在 `local.properties`，但 `.gitignore` 已排除；Agent 不得提交或要求提交该文件。
- 创建分支必须遵循 `CONTRIBUTING.md` 的命名格式，例如 `feature/xxx`、`fix/xxx`、`docs/xxx`；不要自行添加 `codex/` 等额外前缀，除非用户明确要求。

## 3. Agent 工作原则

- 先读代码再改代码。改动前至少查看相关 `ui`、`domain`、`data`、`res/layout`、`res/values/strings.xml`、`AndroidManifest.xml` 和 README 对应说明。
- 小步修改，一次任务只做一类改动，不混合功能实现、UI 大改、依赖升级、重命名、格式化和文档重写。
- 不做无关重构。课程项目优先稳定可编译、可运行、可展示、可解释。
- 不切换技术栈。不要把项目迁移为 Compose、Room、后端服务或云数据库。
- 可见文案优先放入 `res/values/strings.xml`，不要散落在 Kotlin 或 XML 中。
- UI 层不直接操作 `SQLiteDatabase`，数据读写走 Repository + `ContentResolver` + `CampusMateProvider`。
- 不伪造“已测试”或“已完成”。没有运行过的命令写“未运行”；无法真机验证的功能说明原因。
- 不提交敏感数据，不输出完整 API Key、Authorization Header、`x-goog-api-key`、账号密码、Cookie、token、真实手机号或批量真实邮箱。
- 不删除组员代码、文档、截图、报告材料、示例 HTML 或演示资源，除非用户明确要求。
- 保持“不保存教务系统账号密码、不绕过验证码、不上传用户隐私数据”的边界。
- 遇到不确定需求，先写清假设、影响文件和验收条件，再实现。

## 4. 禁止事项

- 不迁移 Jetpack Compose。
- 不迁移 Room。
- 不新增后端服务、登录系统、云同步、云数据库或统计 SDK。
- 不内置任何 API Key，不新增强制云服务。
- 不硬编码个人路径、Android SDK 路径、学校账号密码、教务系统 Cookie 或 token。
- 不绕过验证码，不抓取或上传用户隐私数据。
- 不保存教务系统账号、密码、Cookie。
- 不实现头像、照片资料、聊天、动态、关注、点赞、评论或社交广场。
- 不让 AI 结果直接写入数据库；涉及课程、任务、计划等业务数据时必须有预览确认。
- 不提交 `local.properties`、`build/`、`.gradle/`、`.kotlin/`、`.idea/workspace.xml`、生成 APK、临时日志或本机缓存。
- 不用删除重建表的方式破坏已有演示数据。

## 5. 模块修改导航

### 课程管理

优先读：

- `app/src/main/java/com/example/campusmate/ui/course`
- `app/src/main/java/com/example/campusmate/data/repository/CourseRepository.kt`
- `app/src/main/java/com/example/campusmate/data/model/Course.kt`
- `app/src/main/res/layout/fragment_course_list.xml`
- `app/src/main/res/layout/activity_course_edit.xml`
- `app/src/main/res/layout/activity_course_detail.xml`

边界：课程 CRUD 走 `CourseRepository`；软删除用 `is_deleted`；冲突判断保留在 repository/domain 风格代码中。修改后至少验证新增、编辑、详情、删除、星期筛选和冲突提示。

### 任务与提醒

优先读：

- `app/src/main/java/com/example/campusmate/ui/task`
- `app/src/main/java/com/example/campusmate/data/repository/TaskRepository.kt`
- `app/src/main/java/com/example/campusmate/domain/reminder`
- `app/src/main/java/com/example/campusmate/util/NotificationUtils.kt`
- `app/src/main/java/com/example/campusmate/util/PermissionUtils.kt`
- `app/src/main/AndroidManifest.xml`

边界：任务保存走 `TaskRepository`；提醒调度走 `AlarmReminderScheduler`；到点通知只在 `ReminderReceiver` 中处理当前任务状态后发出。任务 AI 网页解析只允许回填 `TaskEditActivity` 表单，用户确认保存前不能直接写数据库。修改后验证保存、编辑、AI 网页预填、完成/取消完成、删除、提醒调度、开机恢复和通知权限降级。

### 课表导入

优先读：

- `app/src/main/java/com/example/campusmate/domain/import_`
- `app/src/main/java/com/example/campusmate/ui/import_`
- `app/src/main/assets/sample_schedule.html`
- `app/src/main/java/com/example/campusmate/data/repository/CourseRepository.kt`
- `app/src/main/java/com/example/campusmate/data/repository/ImportLogRepository.kt`
- `app/src/main/res/layout/activity_import_schedule.xml`
- `app/src/main/res/layout/activity_import_preview.xml`
- `app/src/main/res/layout/activity_web_view_import.xml`

边界：解析逻辑放在 `domain/import_`；UI 只负责输入、预览、确认和错误提示。导入必须进入 `ImportPreviewActivity`，不能静默写入。LLM 课表解析走 `LlmScheduleParseService`，输出必须由 `LlmCourseDraftValidator` 转为 `CourseDraft` 并校验课程名、星期、节次、周次和单双周，异常字段丢弃或进入 warnings，不能直接信任模型输出。WebView 不保存账号密码/Cookie，不绕过验证码；默认 BJTU 入口为 `https://mis.bjtu.edu.cn/`，用户登录后自行进入课表页；进入、点击打开和退出 `WebViewImportActivity` 时都要尽力清理 Cookie、WebStorage、缓存、历史、表单、SSL 偏好和 HTTP Auth 数据，且清理不能阻塞 UI。修改后验证 sample、粘贴 HTML、AI/本地回退、预览冲突、确认写入、导入日志、WebView 真实页面提取和再次进入需重新登录。

### 专注 / 传感器 / 前台服务

优先读：

- `app/src/main/java/com/example/campusmate/domain/focus`
- `app/src/main/java/com/example/campusmate/ui/focus/FocusActivity.kt`
- `app/src/main/java/com/example/campusmate/ui/focus/FocusService.kt`
- `app/src/main/java/com/example/campusmate/data/repository/FocusRepository.kt`
- `app/src/main/java/com/example/campusmate/data/repository/StudyRecordRepository.kt`
- `app/src/test/java/com/example/campusmate/FocusStateMachineTest.kt`
- `app/src/main/AndroidManifest.xml`

边界：状态切换优先放在 `FocusStateMachine`；传感器判断在 `FaceDownDetector`；计时真相和写入在 `FocusService`。注册传感器后必须在合适生命周期注销。修改后验证手动开始、翻转开始、拿起暂停、放回继续、完成写入、取消停止、前台通知和无传感器降级。传感器结论必须真机验证。

### 学习计划

优先读：

- `app/src/main/java/com/example/campusmate/ui/plan`
- `app/src/main/java/com/example/campusmate/domain/plan/StudyPlanGenerator.kt`
- `app/src/main/java/com/example/campusmate/domain/plan/LlmPlanGenerateService.kt`
- `app/src/main/java/com/example/campusmate/data/repository/StudyPlanRepository.kt`
- `app/src/main/java/com/example/campusmate/data/model/StudyPlan.kt`
- `app/src/main/res/layout/fragment_plan_list.xml`
- `app/src/main/res/layout/activity_plan_detail.xml`

边界：当前主流程包含本地规则生成器、`StudyPlanContextBuilder` 和 LLM 今日/本周预览确认入口；上下文会读取课程、任务、设置城市天气、近 7 天学习记录、已有计划和每日目标；不得回退到其他城市天气，过期缓存只能作为历史参考；按课程/考试生成仍是占位；LLM 结果必须先进入预览页，用户确认后才可追加或替换计划。生成 prompt 必须要求避开课程占用时间。修改后验证今日/本周生成、AI 可用/不可用回退、重复生成提示、手动添加、完成状态、删除和详情页。

### 任务附件

优先读：

- `app/src/main/java/com/example/campusmate/ui/task/TaskDetailActivity.kt`
- `app/src/main/java/com/example/campusmate/ui/task/TaskAttachmentAdapter.kt`
- `app/src/main/java/com/example/campusmate/ui/task/TaskAttachmentUiUtils.kt`
- `app/src/main/java/com/example/campusmate/data/repository/TaskAttachmentRepository.kt`
- `app/src/main/java/com/example/campusmate/data/model/TaskAttachment.kt`
- `app/src/main/res/layout/activity_task_detail.xml`
- `app/src/main/res/layout/item_task_attachment.xml`

边界：当前附件入口在任务详情页；通过 SAF 选择 `image/*`，保存 Uri，不复制原文件，不申请相册读取权限。修改后验证选择、持久化 Uri、列表展示、外部打开、删除和任务删除时附件清理。

### 学习名片 / 二维码

优先读：

- `app/src/main/java/com/example/campusmate/ui/profile`
- `app/src/main/java/com/example/campusmate/ui/buddy`
- `app/src/main/java/com/example/campusmate/data/repository/UserProfileRepository.kt`
- `app/src/main/java/com/example/campusmate/data/repository/StudyBuddyRepository.kt`
- `app/src/main/java/com/example/campusmate/data/model/StudyBuddy.kt`
- `app/src/main/AndroidManifest.xml`

边界：二维码使用 `UserProfileRepository.buildPublicProfileJson()` 和纯 `PublicProfileJsonCodec`；公开格式为版本 2，通用链接字段为 `url`，不兼容旧版本名片。邮箱/电话只有公开开关打开才进入 JSON；扫码接收后必须预览确认。联系人来源为 0 二维码、1 手动、2 AI 教师查询。修改后验证 URL、公开开关、二维码生成/扫码、重复提示和联系人保存/删除。

### 教师公开信息查询

- 优先读 `domain/ai/teacher`、`TeacherContactLookupLauncher`、`TeacherContactPreviewActivity` 和对应测试。
- `teacherLookupEnabled` 默认关闭；用户必须确认 Bing/所选模型、发送字段和费用，再保存设置。仅三条用户确认的新课程成功路径触发，编辑、浏览和演示数据不得触发。
- 最多 8 位去重教师，每位最多 6 条公开搜索证据；只发送教师名、课程名、可选单位提示及公开结果，不读取任务、天气、记忆或学习历史。
- 搜索和模型资料只保留在请求内存。版本化 Prompt 和 Validator 校验姓名、URL、引用与联系方式；姓名命中不代表身份已确认。
- 只有候选预览确认后才写入 Repository；不保存原始证据摘要，仅保存确认字段及简短来源/课程说明。同名同单位不能单独认定重复；核对姓名后还须匹配邮箱，或 URL、单位及院系。
- 退出/旋转取消后不得再发起后续搜索或模型请求，页面重建不得自动重复付费请求。已发出的同步 HTTP 只能尽力中断，不得承诺撤回或免计费。
- 当前 `url` schema 仅支持全新安装，旧安装需用户自行重装或清数据，不保留旧数据；不得实际清理设备数据。

### 天气

优先读：

- `app/src/main/java/com/example/campusmate/domain/weather`
- `app/src/main/java/com/example/campusmate/data/repository/WeatherRepository.kt`
- `app/src/main/java/com/example/campusmate/ui/dashboard/DashboardFragment.kt`
- `app/src/main/java/com/example/campusmate/ui/settings/SettingsFragment.kt`
- `app/src/main/res/layout/fragment_dashboard.xml`

边界：天气使用 `ACCESS_COARSE_LOCATION`、`LocationManager` 和 `Geocoder` 辅助判断城市；只保存城市名，不保存经纬度。当前没有 Mock 数据源、Mock 开关或 Mock fallback；远程天气失败时只保留缓存降级，无缓存时显示不可用。修改后验证城市设置、首次定位引导、Dashboard 手动定位、设置页手动定位、权限拒绝、缓存新鲜度和无网降级。

### 通知弱化 / 勿扰

优先读：

- `app/src/main/java/com/example/campusmate/domain/notification/DndManager.kt`
- `app/src/main/java/com/example/campusmate/domain/notification/NotificationFilterService.kt`
- `app/src/main/java/com/example/campusmate/ui/focus/FocusService.kt`
- `app/src/main/java/com/example/campusmate/ui/settings/SettingsFragment.kt`
- `app/src/main/java/com/example/campusmate/data/repository/SettingsRepository.kt`
- `app/src/main/AndroidManifest.xml`

边界：勿扰和通知访问只能由用户授权，不能绕过系统限制。`NotificationFilterService` 需要系统通知访问权限；`DndManager` 需要通知策略访问权限。修改后验证授权入口、未授权降级、专注开始启用、专注结束恢复和服务销毁清理。

### LLM / AI 辅助能力

优先读：

- `app/src/main/java/com/example/campusmate/data/model/llm`
- `app/src/main/java/com/example/campusmate/data/repository/DashboardAdviceCacheRepository.kt`
- `app/src/main/java/com/example/campusmate/data/repository/LlmSettingsRepository.kt`
- `app/src/main/java/com/example/campusmate/domain/ai/advice`
- `app/src/main/java/com/example/campusmate/domain/ai/context`
- `app/src/main/java/com/example/campusmate/domain/llm`
- `app/src/main/java/com/example/campusmate/domain/schedule/CourseTimeResolver.kt`
- `app/src/main/java/com/example/campusmate/domain/import_/LlmScheduleParseService.kt`
- `app/src/main/java/com/example/campusmate/domain/plan/LlmPlanGenerateService.kt`
- `app/src/main/java/com/example/campusmate/ui/settings/LlmSettingsUiBinder.kt`
- `app/src/main/java/com/example/campusmate/ui/dashboard/DashboardFragment.kt`
- `app/src/main/res/layout/fragment_dashboard.xml`
- `app/src/main/res/layout/fragment_settings.xml`

边界：

- 用户自带 API Key，App 不提供模型服务，不内置 Key，不提供后端代理。
- API Key 必须保存在本机加密存储中；不得写入 Logcat、Toast、Snackbar、README 或测试输出。
- 预设服务商只用于填充表单，baseUrl、model 和 Header 类型必须允许用户修改。
- 当前已实现设置、Key 存储、连接测试、基础生成请求、首页建议、课表/任务解析、计划生成、用户声明的多模态能力、单文件分析、用户管理的本地词法 RAG 和记忆/成长上下文；真实模型与设备交互仍待验证。
- 课表解析已接入 `LLM_FIRST_FALLBACK_LOCAL` 类似策略；业务接入仍必须进入导入预览，并展示解析方式、回退原因和 warnings 摘要。
- 任务网页解析已接入 `TaskWebViewParseActivity`，只回填 `TaskEditActivity`，用户保存前必须可检查。
- 计划生成已接入 LLM 预览确认；修改时不能绕过用户确认，不能让 AI 结果直接静默写数据库。
- `AiContextOrchestrator` 只能通过 Repository 读取数据，不得直接操作数据库；快照不得包含 API Key、Base URL、Authorization 配置或天气 `rawJson`。
- 课程上下文当前只能按星期匹配，必须保留起止周与单双周并标记教学周未解析，不能宣称目标日期一定开课。
- 天气上下文只使用设置城市缓存，并携带更新时间和新鲜度；异地、无时间戳、明显未来或过期数据不得当作实时天气。
- 首页建议必须使用独立 `dashboardAdviceEnabled` 开关，只能由用户点击生成/刷新触发；`onResume` 只允许读取并复验缓存，不能自动发起付费模型请求。
- 首页建议只能只读展示，不得把模型字段解释为 Activity、Intent、URL、数据库操作或自动执行动作；每条建议至少需要一个当前快照允许的本地 evidenceRef，具体时间必须避开完整 `occupiedTimeRanges`。
- 首页建议缓存只能保存通过本地校验的建议、证据引用和来源，不得保存 Prompt、上下文、原始响应或 API Key；回放和请求返回后都必须用当前快照指纹复验，天气过期、任务/课程/计划变化或 Fragment token 失效时不得保存或展示旧结果。清空数据和重置演示数据必须同步清理缓存。
- 文件分析用途必须坚持最小披露；默认不读取天气、学习历史或已有计划详情，不输出教师、教室、任务描述或设置城市。模型返回的本地引用必须与快照 allowlist 精确交叉验证，不能直接执行或写库。
- 文件整理一次只允许一个文件；文本上限 256 KiB，图片/PDF 上限 8 MiB。原始字节、Base64、Uri、原文件名、Prompt、上下文和原始响应只能存在于本次请求内存中，不得写入数据库、SharedPreferences、Intent、缓存或日志。
- 当前模型的多模态能力只能由用户声明，默认仅文本；切换服务商预设或修改模型后必须重置为仅文本。不得根据模型名自动开启图片/PDF，也不得宣称自定义 OpenAI-Compatible 端点已经验证兼容。
- `LlmFileAnalysisValidator` 必须清空 `CourseDraft.sourceText` / `TaskDraft.sourceText`，课程、任务、计划和只读要点都需要 `file:selection:1` 证据；计划还要校验日期、时长、时间范围、课程占用及本次结果内部冲突。
- 文件课程必须进入 `ImportPreviewActivity`，任务必须进入 `TaskImportPreviewActivity`，计划必须进入 `LlmWeekPlanPreviewActivity` 的预计算模式；计划预计算模式不得再次调用模型，确认时应跳过当前课程或已有计划冲突且不得删除旧计划。
- 自然语言记录输入最多 4000 字，原文、Prompt、上下文和原始响应只允许存在于当前请求内存，不得进入数据库、SharedPreferences、Intent、缓存或日志。
- `AiRecordCommandContextProvider` 只通过 Repository 读取未删除记录，最多课程 40、任务 60、计划 60；不得读取天气、AI 记忆、学习历史或 API 配置。
- `AiRecordCommandValidator` 必须限制为 30 项，UPDATE/DELETE 只能使用上下文精确 `course:*` / `task:*` / `plan:*` 引用并验证输入原文证据；缺失字段保留旧值，JSON null 只能清空可空字段，ID、来源、时间戳和实际学习时长不得由模型修改。
- 自然语言记录的新增、修改、状态和删除都必须进入统一批量预览；删除和时间冲突默认不选中，选择删除后必须二次确认。应用前逐项重读并比较 `updatedAt`，单项失败不得阻断其它项；写入继续走 Repository，任务提醒随新增、修改、完成、归档和删除同步。

### AI 记忆与成长路径

优先读 `data/model/AiMemory.kt`、`data/repository/AiMemoryRepository.kt`、`domain/ai/memory`、`ui/ai/memory` 和 `AiMemoryContextIntegrationTest`。

- 全局使用开关保存在 `SettingsRepository`，默认关闭。用户手动管理最多 200 条、每条 500 字；没有模型记忆写入 API、embedding 服务或后台摘要。
- 单条停用优先于置顶；未置顶且到期的记忆不参与检索，物理清理必须由用户确认，不能静默按容量删除有效记忆。
- 首页与显式 `StudyPlanContextBuilder.buildForAiDate()` 复用本地词法检索；每条最多 300 字，总计最多 1200 字。记忆只是软参考，不得覆盖课程、截止时间、时间窗或已有占用。
- `allowedMemoryRefs` 与课程/任务等 `allowedLocalRefs` 分开。FILE_ANALYSIS 不读取、不渲染、不允许记忆引用；课表和任务网页抽取也不接入记忆。
- 成长路径只从 `study_records` 确定性计算最近 56 天的 8 个周片段，不另存派生摘要，不推断能力或成绩，不删除原始历史记录。
- 上下文与检索只能读取 Repository，不得更新访问时间或计数；首页缓存必须包含实际选中记忆与成长统计的稳定指纹。
- 清空数据和演示数据重置必须清理 `ai_memories` 及首页建议缓存；新建 schema 必须包含记忆表及索引，不再维护历史升级路径。
- 校验记忆表单、启停/置顶/到期、清理确认、文件隔离、检索预算、成长聚合和缓存失效；无设备时不得声称已跑管理界面或新建 schema 仪器测试。

### 数据库 / Provider

优先读：

- `app/src/main/java/com/example/campusmate/data/db/CampusMateContract.kt`
- `app/src/main/java/com/example/campusmate/data/db/CampusMateDbHelper.kt`
- `app/src/main/java/com/example/campusmate/data/provider/CampusMateProvider.kt`
- `app/src/main/java/com/example/campusmate/data/model`
- `app/src/main/java/com/example/campusmate/data/repository`
- `app/src/androidTest/java/com/example/campusmate/RepositoryInstrumentedTest.kt`

新增表或字段时必须同步：

- Contract 表名、字段、Uri 和常量。
- DbHelper 完整新建表、索引和版本号；当前版本保持 6，`onUpgrade` 仅保留明确拒绝升级的必需回调。
- Provider UriMatcher、类型、表映射、collection Uri。
- model 和 repository。
- 新建 schema 和 Repository 测试，不再维护历史迁移路径或升级测试；`FreshDatabaseSchemaInstrumentedTest` 仅验证新建内存数据库，不接触已安装应用数据库。

### Manifest / 权限

新增或修改 Activity、Service、BroadcastReceiver、ContentProvider、权限、feature、前台服务、通知、相机、文件访问能力时，必须同步检查 `app/src/main/AndroidManifest.xml`。前台服务还要核对 `foregroundServiceType`、通知渠道、通知权限和停止行为。

## 6. 文档维护规则

- 代码实现变化后必须同步 `README.md` 的功能清单、结构、闭环、数据库、权限和已知限制。
- 人类协作流程变化后同步 `CONTRIBUTING.md`。
- Agent 工作边界、模块导航、禁止事项或验证要求变化后同步 `AGENTS.md`。
- 三个文档中的版本号、数据库版本、applicationId、SDK、已实现功能和待实现功能不得互相冲突。
- 不确定时以真实代码为准；如果无法确认，写“基础完成，需验证”或“待验证”，不要编造。
- 文档 PR 不要混入 Kotlin、XML、Gradle、Manifest 或资源改动，除非用户明确要求。

## 7. 验证要求

常规命令：

```powershell
.\gradlew.bat :app:assembleDebug
.\gradlew.bat :app:testDebugUnitTest
.\gradlew.bat :app:lintDebug
```

需要设备或现场环境的验证项：

- `connectedAndroidTest`
- 加速度传感器翻转检测。
- Android 13+ 通知权限。
- 前台服务通知和停止行为。
- 精确闹钟授权/降级。
- 勿扰模式授权。
- NotificationListenerService 通知访问授权。
- 相机扫码。
- SAF 图片附件。
- 真实教务系统 WebView 导入。
- WebView 导入 Cookie/会话清理，退出后再次进入必须重新登录。
- 课表导入 AI/本地切换和 LLM 失败回退。
- 首页 AI 建议真实模型调用、设置开关、加载/失败/缓存状态切换和天气刷新期间的上下文失效。
- AI 内容整理自然语言增改/状态/删除、统一批量预览、二次删除确认、并发修改失败明细；以及 SAF MIME/大小读取、用户能力三档、真实 OpenAI-Compatible/Gemini 文件请求和三个板块确认。
- AI 记忆管理页保存期间旋转、启停/置顶/到期和清理确认、成长路径展示及新建 schema 检查。

无法运行时必须在最终回复和 PR 中写明原因，例如“本地 SDK 缺失”“没有连接 Android 设备”“未提供真实教务系统页面”。未运行的命令不得写成通过。
