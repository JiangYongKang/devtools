### 任务目标
- 为 SRE on-call、告警治理与容量规划提供 Prometheus 告警规则 YAML/文本中 PromQL 表达式可读说明：含指标名、label matcher、聚合函数、子查询与 rate/increase 占位解释及高 cardinality 风险提示，须在 DOC 锁定函数支持表版本，默认假设禁止对无法解析的表达式静默返回空说明。
- 按不连接 Prometheus 查询为假设；须在 DOC 声明说明为静态解析而非即时 series 采样。
- 服务质量预期为相同规则与表版本下表达式摘要与警告列表确定，支持批量规则与部分失败索引，便于 review 与审计对齐。
### 任务要求
- 须在 DOC 固定最大规则数、单 expr 最大字节、批量条数上界、高 cardinality 启发式阈值及 recording rule 占位策略。
- 须输出 expr 结构化摘要、label matcher 列表、函数调用 witness 与 parse 失败定位；禁止将 warning 与 error 混为同一严重级别而不带级别字段。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及 parse 失败、expr 过长、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型 rate 规则与至少一类 parse 失败或高 cardinality 警告分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.promrule` 及其子包；单元测试仅限 `com.devtools.promrule.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 Prometheus 联调写在 DOC；单测须以构造复杂 label matcher 与损坏 expr 样例满足说明契约，不得以仅 up==0 跳过聚合函数边界。
### 交付产物
- 规则解析、PromQL 摘要、风险 witness、诊断聚合与对外门面逻辑单源，禁止在适配层复制第二套 matcher 相等语义。
- `docs/DOC_199.md`，须含 CURL、字段释义、函数表、parse 失败与高 cardinality 示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 PromQL 子集边界、字符串转义、高 cardinality 启发式及最坏情况 expr 长度上界。
- 禁止复述完整告警路由 token 字面；静态解析 disclaimer 须在注释与 DOC 一致。
- 并发批量解析是否只读规则表快照须在注释中写明。
### 验收标准
- 单测覆盖 rate/聚合摘要、matcher 列表、高 cardinality 警告、parse 失败、expr 截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_199.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
