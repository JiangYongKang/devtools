### 任务目标
- 为 GitHub Actions 工作流审查、复用与迁移提供 workflow YAML 作业（job）依赖图摘要：含 needs、matrix 占位、reusable workflow 调用占位与循环 needs 检测，须在 DOC 锁定 actions schema 子集，默认假设多 job 工作流可达数百节点且禁止对 secrets 明文回显。
- 按不连接 GitHub API 触发为假设；须在 DOC 声明图为静态 needs 分析而非运行队列真值。
- 服务质量预期为相同 workflow 与选项下 job 图与环 witness 确定，支持批量 workflow 与部分失败索引，便于安全与合规 review 对齐。
### 任务要求
- 须在 DOC 固定最大 job 数、matrix 展开占位上限、单文件最大字节、批量文件数上界及 secrets/context 掩码策略。
- 须输出 job 邻接/分层序、matrix 维度占位、needs 环 witness 与 unknown job 引用；禁止对 YAML anchor 循环 needs 静默通过而不给环检测码。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及环检测、引用非法、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型 needs 链与至少一类环或 unknown job 分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.ghactions` 及其子包；单元测试仅限 `com.devtools.ghactions.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 GitHub Enterprise 联调写在 DOC；单测须以构造 needs 环与 matrix job 样例满足图摘要契约，不得以仅单 job 跳过 needs 边界。
### 交付产物
- workflow 解析、needs 图、matrix 占位、环检测与对外门面逻辑单源，禁止在适配层复制第二套 job id 相等语义。
- `docs/DOC_198.md`，须含 CURL、字段释义、schema 子集表、环与掩码示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 reusable workflow 引用占位、matrix 展开是否启发式、secrets 掩码及最坏情况 job 数上界。
- 禁止复述 PAT 或 secrets 字面；静态图 disclaimer 须在注释与 DOC 一致。
- 并发批量解析是否只读输入须在注释中写明。
### 验收标准
- 单测覆盖 needs 链、matrix 占位、环 witness、unknown job、secrets 掩码、体量截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_198.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
