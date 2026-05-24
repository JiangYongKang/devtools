### 任务目标
- 为本地联调、依赖梳理与故障隔离提供 Docker Compose YAML 服务依赖拓扑解析：含 `depends_on`、links/extends 占位、健康检查依赖占位与循环依赖检测，须在 DOC 锁定 Compose 版本子集，默认假设多服务栈可达数百服务且禁止对循环 depends_on 静默输出合法启动序。
- 按不执行 docker compose up 为假设；须在 DOC 声明拓扑为建议序而非运行时保证。
- 服务质量预期为相同 compose 与选项下服务图与环 witness 确定，支持批量文件与部分失败索引，便于文档与 runbook 对齐。
### 任务要求
- 须在 DOC 固定最大 service 数、单文件最大字节、批量文件数上界、是否解析 profiles 占位及 external network 引用策略。
- 须输出邻接表/分层启动序占位、环 witness、未知 service 引用与截断标记；禁止对空 services 静默返回非空图而不给显式空态码。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及环检测、引用非法、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型链式依赖与至少一类循环或未知 service 分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.composetopo` 及其子包；单元测试仅限 `com.devtools.composetopo.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 Compose V2 联调写在 DOC；单测须以构造 depends_on 环与 extends 引用样例满足拓扑契约，不得以仅两服务链跳过环用例。
### 交付产物
- Compose 解析、依赖图构建、环检测、分层序与对外门面逻辑单源，禁止在适配层复制第二套 service 名相等语义。
- `docs/DOC_194.md`，须含 CURL、字段释义、Compose 子集表、环与引用错误示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 depends_on 条件占位、extends 展开边界、并列稳定键及最坏情况 service 数上界。
- 禁止复述完整镜像 pull secret 字面；启动序是否启发式须在注释与 DOC 一致。
- 并发批量解析是否只读输入须在注释中写明。
### 验收标准
- 单测覆盖链式依赖、环 witness、未知 service、profiles 占位、体量截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_194.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
