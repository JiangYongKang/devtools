### 任务目标
- 为遗留 HTTP 接口保活、安全培训与协议合规抽检提供 RFC 7616 Digest 认证 challenge-response 演示：含 WWW-Authenticate 解析、nonce/qop/algorithm 摘要、response 计算与 stale 处理占位，须在 DOC 明确禁止托管长期口令且仅允许受控演示载荷，默认假设峰值演示 QPS 但须防重放 nonce 滥用。
- 按与任务 143 Hawk、142 SigV4 为弱耦合：须在 DOC 声明 Digest 特有 qop 与 entity-body 哈希语义差异，禁止跨包复写对方 Authorization 头拼装规则。
- 服务质量预期为相同 challenge、credentials 采样（掩码）与算法参数下 response 确定，失败原因可对账且不泄漏完整口令或 HA1 中间值。
### 任务要求
- 须在 DOC 固定支持算法（MD5/SHA-256 等）切片、qop 组合、nonce 计数上界、请求体最大字节及是否支持 auth-int。
- 须输出解析后的 challenge 字段、response 演示值、stale 建议与非法 algorithm/qop 拒绝原因；禁止在响应或日志中回显完整口令或 HA1 原文。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及 challenge 非法、algorithm 不支持、nonce 重放拒绝错误体；须含 API 契约自动化测试覆盖典型 response 演示成功与至少一类 stale 或 algorithm 拒绝分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.digestauth` 及其子包；单元测试仅限 `com.devtools.digestauth.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 不得在服务端建立 nonce 库或会话；真实浏览器 Digest 联调写在 DOC，单测须以 RFC 向量与受控 nonce 满足计算契约，不得以 MD5 单一路径跳过 SHA-256 边界。
### 交付产物
- challenge 解析、response 演示计算、stale 占位、掩码与对外门面逻辑单源，禁止在适配层复制第二套 qop 语义。
- `docs/DOC_144.md`，须含 CURL、字段释义、无口令存储声明、stale 与 algorithm 拒绝示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 HA1/HA2 计算次序、auth-int body 哈希、恒定时间比较占位及最坏情况 nonce 校验次数上界。
- 与任务 143 Hawk 字段差异须在注释与 DOC 对齐，禁止复述用户口令字面。
- 是否禁止缓存上一请求口令材料须在注释中写明。
### 验收标准
- 单测覆盖 challenge 解析、response 演示、stale 分支、algorithm 拒绝、qop 非法、日志不泄漏口令分支，且含 HTTP 契约用例。
- `DOC_144.md` 中 CURL 与字段表足以独立复现且不鼓励误用为生产认证托管。
- 包隔离与中文注释抽检符合 TASK。
