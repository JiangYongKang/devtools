### 任务目标
- 为 MongoDB 运维、数据平台治理与聚合审查提供 aggregation pipeline JSON 各 stage（$match/$group/$lookup 等）可读摘要、stage 顺序建议占位、跨 stage 字段引用闭合检测与未知 stage 警告：须在 DOC 锁定 stage 支持表版本，默认假设 pipeline 可达数十 stage 且禁止对 `$lookup` 缺 `as` 静默通过。
- 按不连接 mongod 执行为假设；与任务 183 NoSQL 排版、079 全文检索助手为弱耦合，须在 DOC 声明摘要 vs 排版职责差异，禁止跨包复写对方 JSON 排版规则。
- 服务质量预期为相同 pipeline 与表版本下 stage 摘要与诊断列表确定排序，支持批量 pipeline 与部分失败索引，便于变更审计对齐。
### 任务要求
- 须在 DOC 固定最大 stage 数、单 stage 最大字节、批量条数上界、$lookup/$unionWith 等复杂 stage 占位深度及字段路径解析深度。
- 须输出逐 stage 摘要、字段引用 unresolved witness、重复 $match 合并建议占位与截断标记；禁止将 warning 与 error 混为同一严重级别而不带级别字段。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及 stage 未知、引用失败、深度超限、批量部分失败错误体；须含 API 契约自动化测试覆盖典型三 stage pipeline 与至少一类 unknown stage 或 lookup 缺字段分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.mongopipe` 及其子包；单元测试仅限 `com.devtools.mongopipe.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 Atlas 聚合联调写在 DOC；单测须以构造 $lookup/$facet 与循环引用字段样例满足摘要契约，不得以仅 $match 跳过 lookup 边界。
### 交付产物
- pipeline 解析、stage 摘要、引用检测、诊断聚合与对外门面逻辑单源，禁止在适配层复制第二套 stage 相等语义。
- `docs/DOC_185.md`，须含 CURL、字段释义、stage 表、引用失败与截断示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 stage 数组遍历、字段路径 `$` 前缀规则、截断及最坏情况 stage 数上界。
- 与任务 183 排版差异须在注释与 DOC 对齐，禁止复述完整含 PII 的 pipeline 字面。
- 并发批量解析是否只读输入须在注释中写明。
### 验收标准
- 单测覆盖多 stage 摘要、lookup witness、unknown stage、引用失败、深度截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_185.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
