### 任务目标
- 为云 API 联调、签名排障与 SDK 生成提供 Signature Version 4 待签名字符串（canonical request / string to sign）草稿拼装、参与签名的头字段清单与 payload 哈希占位说明能力：须在 DOC 锁定支持的 service/region 切片与路径编码规则，默认假设不持有真实长期密钥且禁止在响应中回显 secret 或完整 Authorization 头。
- 按仅做规范化与字符串拼接、不执行真实 HMAC 为默认假设（若提供演示签名须 DOC 声明仅用一次性临时密钥）；与任务 118 cURL 拟合、141 API Key 边界须在 DOC 单列，禁止跨包复写对方 URL 规范化语义。
- 服务质量预期为相同请求要素与规则版本下 canonical 与 string to sign 确定，支持批量请求草稿与部分失败索引，便于 diff 对账与回归对齐。
### 任务要求
- 须在 DOC 固定路径编码版本、查询串排序规则、signedHeaders 集合、payload 空体哈希常量及单请求最大头个数与字节上界。
- 须输出 canonical request、string to sign、credential scope 分解与缺失必填头/时钟 skew 警告；禁止对非法 URI 静默 percent-encode 为看似合法而不给警告计数。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及缺头、编码失败、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型 GET/POST 草稿成功与至少一类路径编码或缺头分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.sigv4draft` 及其子包；单元测试仅限 `com.devtools.sigv4draft.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 AWS 互操作联调写在 DOC；单测须以公开向量与构造双重编码样例满足 canonical 稳定性契约，不得以仅根路径跳过查询串排序边界。
### 交付产物
- URL/头规范化、payload 哈希占位、草稿拼装与对外门面逻辑单源，禁止在适配层复制第二套路径编码语义。
- `docs/DOC_142.md`，须含 CURL、字段释义、编码规则表、缺头与双重编码示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 double-encoding 检测、空 payload 与 UNSIGNED-PAYLOAD 占位差异、时钟格式及最坏情况头数上界。
- 与任务 118 URL 规范化差异须在注释与 DOC 对齐，禁止复述 secret access key 字面。
- 并发批量拼装是否只读输入快照须在注释中写明。
### 验收标准
- 单测覆盖 GET/POST canonical、查询串排序、路径编码、空 payload 哈希、缺头警告、体量溢出、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_142.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
