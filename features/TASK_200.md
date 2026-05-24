### 任务目标
- 为 Grafana 仪表盘治理、变量注入审计与自助 BI 发布闸门提供 dashboard JSON 中 templating 变量、query 草稿校验：含 datasource 占位、query 语法占位、multi/includeAll 选项与重复变量名冲突检测，须在 DOC 锁定 schema 子集，默认假设禁止对含 `$__` 内置变量静默当作普通 query 而不给分类标记。
- 按不连接 Grafana API 执行为假设；须在 DOC 声明校验不含 datasource 连通性探测。
- 服务质量预期为相同 dashboard 片段与 schema 版本下变量表与诊断确定排序，支持批量片段与部分失败索引，便于 CI 对齐。
### 任务要求
- 须在 DOC 固定最大变量数、单 query 最大字节、批量条数上界、冲突检测规则及 unsupported panel 类型策略。
- 须输出变量列表、query 摘要、重复名 witness 与 schema 失败路径；禁止将 warning 与 error 混为同一严重级别而不带级别字段。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及 schema 失败、变量冲突、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型合法 variables 与至少一类重复名或 query 非法分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.grafanadash` 及其子包；单元测试仅限 `com.devtools.grafanadash.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 Grafana 联调写在 DOC；单测须以构造重复变量与非法 query 样例满足校验契约，不得以仅单 variable 跳过冲突用例。
### 交付产物
- JSON 遍历、templating 解析、冲突检测、诊断聚合与对外门面逻辑单源，禁止在适配层复制第二套变量名相等语义。
- `docs/DOC_200.md`，须含 CURL、字段释义、schema 表、冲突与 query 非法示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 `$__` 内置变量分类、query 截断、datasource 占位及最坏情况变量数上界。
- 禁止复述 Grafana API key 字面；与 Prometheus 任务职责差异须在注释与 DOC 一致。
- 并发批量校验是否只读 schema 快照须在注释中写明。
### 验收标准
- 单测覆盖 variables 列表、query 摘要、重复名冲突、内置变量分类、schema 失败、体量截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_200.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
