### 任务目标
- 为联邦登录排障、IdP 变更审计与合规抽检提供 SAML 2.0 Assertion（Base64/XML）载荷的字段级解码展示、条件（Conditions）时间窗摘要、Audience/Issuer 对照与签名存在性占位提示：须在 DOC 锁定支持的绑定与 NameID 格式子集，默认假设 Assertion 可达数百 KB 且禁止在默认路径回显完整签名证书或私钥材料。
- 按仅做 Base64 解码与 XML 只读遍历、不验证真实 IdP 信任链为默认假设；与任务 014 JWT 解码、123 SOAP 边界须在 DOC 单列，禁止跨包复写对方 XML 安全或令牌保管规则。
- 服务质量预期为相同 Assertion 与展示选项下字段表与严重级别列表确定排序，支持批量断言与部分失败索引，便于值班 diff 与回归对齐。
### 任务要求
- 须在 DOC 固定单 Assertion 最大字节、最大属性个数、时钟偏差容忍占位、批量条数上界及是否解析加密 Assertion（不支持则须明确拒绝码）。
- 须输出 Issuer、Subject、Conditions 起止、Audience、AuthnStatement 摘要与未签名/弱算法警告；禁止对畸形 XML 静默返回非空 Subject 而不给解析失败码。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及解析失败、时间窗过期、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型解码成功与至少一类畸形或过期条件分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.samlassert` 及其子包；单元测试仅限 `com.devtools.samlassert.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 IdP 元数据联调写在 DOC；单测须以构造 Assertion 与损坏 Base64 满足解析与守卫契约，不得以仅最小 Assertion 跳过 Conditions 边界。
### 交付产物
- Base64 解码、XML 遍历、字段摘要、掩码与对外门面逻辑单源，禁止在适配层复制第二套 Audience 相等语义。
- `docs/DOC_132.md`，须含 CURL、字段释义、不支持加密断言声明、过期与畸形示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明外部实体是否禁用、属性采样截断、时钟偏差占位及最坏情况节点与字节上界。
- 与任务 014 JWT 字段差异须在注释与 DOC 对齐，禁止复述完整 Assertion 或会话索引字面。
- 并发批量解码是否只读输入快照须在注释中写明。
### 验收标准
- 单测覆盖典型字段解码、Conditions 过期、Audience 列表、未签名警告、畸形 XML、体量溢出、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_132.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
