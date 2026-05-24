### 任务目标
- 为 IaC 评审、Blast Radius 分析与变更窗口评估提供 Terraform/HCL 片段资源依赖图文本导出：含 implicit/explicit depends_on、module 输出引用占位与循环依赖检测，须在 DOC 锁定 HCL 子集，默认假设禁止对解析失败资源静默省略而不计入诊断计数。
- 按不执行 terraform plan 为假设；须在 DOC 声明图为静态引用分析而非 state 真值。
- 服务质量预期为相同配置与选项下边列表与环 witness 确定排序，支持批量文件与部分失败索引，便于 PR 与审计对齐。
### 任务要求
- 须在 DOC 固定最大 resource 数、最大 module 深度、单文件最大字节、批量文件数上界及是否解析 data source 边。
- 须输出 DOT/文本邻接摘要、环 witness、unresolved 引用定位与截断标记；禁止对 provider 块内 heredoc 静默当作 resource 边而不给上下文规则。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及环检测、引用失败、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型 resource 链与至少一类环或 unresolved 分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.tfdiag` 及其子包；单元测试仅限 `com.devtools.tfdiag.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 terraform graph 联调写在 DOC；单测须以构造 module 引用与 depends_on 环样例满足导出契约，不得以仅单 resource 跳过 module 深度边界。
### 交付产物
- HCL 扫描、引用解析、图导出、环检测与对外门面逻辑单源，禁止在适配层复制第二套 resource 地址相等语义。
- `docs/DOC_195.md`，须含 CURL、字段释义、HCL 子集表、环与 unresolved 示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 heredoc/string 状态机、module 前缀边界、截断排序键及最坏情况 resource 数上界。
- 禁止复述完整 cloud credential 字面；静态图 disclaimer 须在注释与 DOC 一致。
- 并发批量导出是否只读输入须在注释中写明。
### 验收标准
- 单测覆盖 resource 链、module 边、环 witness、unresolved、体量截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_195.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
