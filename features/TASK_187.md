### 任务目标
- 为 GraphQL 网关、BFF 与契约测试提供 operation 名、变量定义与 operation 文档内 `$var` 引用的一致性绑定检查、未使用变量警告与未定义变量阻断摘要：须在 DOC 锁定 GraphQL 语法子集，默认假设多 operation 文档并行校验且禁止对 fragment 内变量静默当作 operation 变量而不给作用域标记。
- 按不连接真实 GraphQL 端点执行为假设；与任务 030 查询排版、109 OpenAPI 边界须在 DOC 声明差异，禁止跨包复写对方缩进或 $ref 语义。
- 服务质量预期为相同文档与选项下诊断列表确定排序，支持批量 operation 与部分失败索引，便于 CI 闸门与 SDK 生成对齐。
### 任务要求
- 须在 DOC 固定最大 operation 数、最大变量数、单文档最大字节、批量条数上界及 inline fragment 变量规则版本。
- 须输出变量绑定表、未使用/未定义 witness、重复 operation 名冲突与 parse 失败定位；禁止将 warning 与 error 混为同一严重级别而不带级别字段。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及 parse 失败、变量冲突、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型绑定成功与至少一类未定义变量或重复 operation 分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.gqlbind` 及其子包；单元测试仅限 `com.devtools.gqlbind.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 Apollo Studio 联调写在 DOC；单测须以构造 fragment 变量与重复 operation 样例满足绑定契约，不得以仅 query 无变量跳过 fragment 边界。
### 交付产物
- 文档解析、变量作用域、引用扫描、冲突检测与对外门面逻辑单源，禁止在适配层复制第二套变量名相等语义。
- `docs/DOC_187.md`，须含 CURL、字段释义、作用域规则表、冲突与 parse 失败示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 operation/fragment 作用域栈、变量默认值边界、parse 深度守卫及最坏情况节点上界。
- 与任务 030 排版差异须在注释与 DOC 对齐，禁止复述完整含 token 的 GraphQL 文档字面。
- 并发批量校验是否只读 AST 快照须在注释中写明。
### 验收标准
- 单测覆盖变量绑定、未使用/未定义、fragment 作用域、重复 operation、parse 失败、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_187.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
