### 任务目标
- 为 OIDC 联邦接入、多租户 issuer 治理与 SDK 生成提供 OpenID Connect Discovery 文档片段的结构化摘要、端点可达性占位、支持的 response_type/scope 切片与 JWKS 引用闭合检测能力：须在 DOC 锁定支持的 Discovery 版本子集，默认假设并行维护数百 issuer 片段且禁止对缺失 jwks_uri 静默通过而不标低置信。
- 按仅解析 JSON 文本、不发起真实 HTTPS 探测为默认假设；与任务 071 OAuth2、137 scope 合并、109 OpenAPI 引用须在 DOC 声明差异，禁止混用第二套 $ref 语义而不版本化。
- 服务质量预期为相同片段与摘要选项下端点表与严重级别列表确定，支持批量 issuer 与部分失败索引，便于发布闸门与密钥轮换审计。
### 任务要求
- 须在 DOC 固定单文档最大节点数、issuer 字符串上界、批量文件数、jwks 引用深度及是否校验 HTTPS scheme 占位。
- 须输出 issuer、authorization/token/userinfo 端点摘要、支持的 grant/response 列表、JWKS 引用状态与跨 issuer 混用冲突；禁止将 warning 与 error 混为同一严重级别而不带级别字段。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及结构非法、issuer 冲突、节点超限、批量部分失败错误体；须含 API 契约自动化测试覆盖典型摘要成功与至少一类缺失 jwks 或 issuer 不一致分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.oidcdisc` 及其子包；单元测试仅限 `com.devtools.oidcdisc.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 issuer 元数据联调写在 DOC；单测须以构造 Discovery 与错误 issuer 混用样例满足摘要与守卫契约，不得以仅最小字段跳过 JWKS 引用用例。
### 交付产物
- 解析、端点摘要、引用检测、冲突提示与对外门面逻辑单源，禁止在适配层复制第二套 issuer 相等语义。
- `docs/DOC_138.md`，须含 CURL、字段释义、版本子集表、JWKS 失败与 issuer 冲突示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 HTTPS 占位校验级别、节点深度守卫、与任务 109 ref 差异及最坏情况节点上界。
- 与任务 071 换票端点字段差异须在注释与 DOC 对齐，禁止复述完整 Discovery JSON 字面。
- 并发批量解析是否只读快照须在注释中写明。
### 验收标准
- 单测覆盖端点摘要、JWKS 引用失败、issuer 冲突、结构非法、节点超限、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_138.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
