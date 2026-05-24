### 任务目标
- 为 CI 治理、流水线迁移与故障演练提供 Jenkinsfile 声明式/脚本式片段阶段（stage）流水线草稿解析：含 stage 名、agent 占位、parallel 块摘要、when/post 占位与步骤计数，须在 DOC 锁定 Groovy/Jenkins DSL 子集，默认假设禁止对未闭合大括号静默输出完整流水线。
- 按不连接 Jenkins 控制器执行为假设；须在 DOC 声明草稿不含凭据与 secret 真值。
- 服务质量预期为相同 Jenkinsfile 与选项下 stage 树与诊断确定，支持批量片段与部分失败索引，便于 PR 闸门对齐。
### 任务要求
- 须在 DOC 固定最大 stage 数、parallel 深度、单文件最大字节、批量条数上界及 credentials 字符串掩码规则。
- 须输出 stage 树、parallel witness、agent 占位与 parse 失败行号；禁止将 warning 与 error 混为同一严重级别而不带级别字段。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及 parse 失败、parallel 嵌套超限、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型声明式 pipeline 与至少一类未闭合块或 parallel 超限分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.jenkinsfile` 及其子包；单元测试仅限 `com.devtools.jenkinsfile.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 Jenkins 联调写在 DOC；单测须以构造 parallel 嵌套与损坏 Groovy 样例满足解析契约，不得以仅单 stage 跳过 parallel 边界。
### 交付产物
- Groovy/DSL 扫描、stage 树构建、parallel 摘要、诊断聚合与对外门面逻辑单源，禁止在适配层复制第二套 stage 名相等语义。
- `docs/DOC_197.md`，须含 CURL、字段释义、DSL 子集表、parse 失败与掩码示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明字符串/注释状态机、parallel 深度守卫、credentials 掩码及最坏情况 stage 数上界。
- 禁止复述 Jenkins API token 字面；草稿 disclaimer 须在注释与 DOC 一致。
- 并发批量解析是否只读输入须在注释中写明。
### 验收标准
- 单测覆盖 stage 树、parallel 摘要、agent 占位、parse 失败、嵌套超限、凭据掩码、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_197.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
