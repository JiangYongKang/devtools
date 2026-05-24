### 任务目标
- 为搜索平台 SRE、索引治理与慢查询预检提供 Elasticsearch Query DSL（JSON）结构化摘要：含 query/filter/aggs 顶层分类、bool 子句计数、script 字段占位警告与 deep pagination（search_after/from+size）风险提示，须在 DOC 锁定 DSL 版本子集，默认假设禁止对 script 源静默省略而不给高危标记。
- 按不连接真实 ES 集群执行为假设；与任务 079 全文检索构造助手、183 NoSQL 排版为弱耦合，须在 DOC 声明摘要 vs 查询构造职责差异，禁止跨包复写对方字段命名空间。
- 服务质量预期为相同 DSL 与选项下摘要树与严重级别列表确定，支持批量查询与部分失败索引，便于发布闸门对齐。
### 任务要求
- 须在 DOC 固定最大嵌套深度、最大 aggs 数、单 DSL 最大字节、批量条数上界及 wildcard/regExp 查询警告策略。
- 须输出顶层结构摘要、bool must/should/filter 计数、高 cost 查询 witness 与 parse 失败路径；禁止对非 JSON 静默 best-effort 修复而不给语法错误码。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及语法失败、深度超限、script 警告、批量部分失败错误体；须含 API 契约自动化测试覆盖典型 match+bool 摘要与至少一类 script 或深度拒绝分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.esdsl` 及其子包；单元测试仅限 `com.devtools.esdsl.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 Kibana Dev Tools 联调写在 DOC；单测须以构造 nested bool 与 script 字段样例满足摘要契约，不得以仅 match_all 跳过 aggs 边界。
### 交付产物
- JSON 遍历、DSL 分类、风险 witness、诊断聚合与对外门面逻辑单源，禁止在适配层复制第二套 query 节点相等语义。
- `docs/DOC_186.md`，须含 CURL、字段释义、DSL 子集表、script 与深度示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 aggs 树遍历、script 检测占位、深度守卫及最坏情况节点数上界。
- 与任务 079 构造助手差异须在注释与 DOC 对齐，禁止复述完整索引名或查询字面。
- 并发批量摘要是否只读输入须在注释中写明。
### 验收标准
- 单测覆盖 bool/aggs 摘要、script 警告、wildcard 提示、语法失败、深度截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_186.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
