### 任务目标
- 为 ESB 资产盘点、供应商接口交接与测试桩生成提供 WSDL 1.1 文档的服务/端口/binding/operation 层次摘要、SOAP 地址与策略占位字段抽取及跨服务命名冲突检测能力：须在 DOC 锁定支持的 WSDL 构造子集与扩展策略，默认假设仓库内并行维护数百 WSDL 且禁止对缺失 binding 静默合成默认端点而不标低置信。
- 按仅解析 XML 文本、不发起真实 endpoint 探测为假设；与任务 123 SOAP Envelope 排版为弱耦合，须在 DOC 声明从 WSDL 到 Envelope 样例的置信级别，禁止跨包复写对方命名空间整理规则。
- 服务质量预期为相同 WSDL 与摘要选项下服务树与诊断列表确定，支持批量文件与部分失败索引，便于治理目录与权限审计。
### 任务要求
- 须在 DOC 固定单文档最大服务数、最大 operation 数、导入（import/include）深度、批量文件数上界及未知扩展的处理策略。
- 须输出服务→端口→binding→operation 展平路径、SOAPAction/地址摘要、重复 operation 名冲突与循环 import 检测；禁止对 unresolved schemaLocation 静默通过而不给 ref 失败码。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及 import 环、节点超限、结构非法、批量部分失败错误体；须含 API 契约自动化测试覆盖典型摘要成功与至少一类 import 环或冲突分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.wsdlsummary` 及其子包；单元测试仅限 `com.devtools.wsdlsummary.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 HTTPS endpoint 可达性联调写在 DOC；单测须以构造 WSDL 与循环 import 样例满足摘要与守卫契约，不得以仅单服务单端口跳过 import 深度边界。
### 交付产物
- 解析、import 闭合、拓扑摘要、冲突检测与对外门面逻辑单源，禁止在适配层复制第二套 operation 相等语义。
- `docs/DOC_124.md`，须含 CURL、字段释义、构造子支持表、import 失败与冲突示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 import 深度守卫、展平稳定键、地址字段掩码及最坏情况节点上界。
- 与任务 123 SOAP 版本字段差异须在注释与 DOC 一致，禁止复述完整 WSDL 文档字面。
- 并发批量解析是否隔离不可变解析树须在注释中写明。
### 验收标准
- 单测覆盖多层服务树、import 环、operation 冲突、ref 失败、节点超限、地址掩码、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_124.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
