### 任务目标
- 为 GitOps、集群准入与多租户发布闸门提供 Kubernetes 清单（YAML/JSON）字段路径校验、必填项缺失检测、apiVersion/kind 组合占位与 JSON Pointer 级错误定位能力：须在 DOC 锁定支持的资源类型切片与 schema 占位版本，默认假设单清单可达数百资源且禁止对 unknown kind 静默通过。
- 按不连接真实 apiserver 校验为假设；须在 DOC 声明 OpenAPI schema 完整度与置信级别，禁止暗示已通过集群准入 webhook。
- 服务质量预期为相同清单与 schema 版本下诊断列表确定排序，支持批量文件与部分失败索引，便于 CI 与审计对齐。
### 任务要求
- 须在 DOC 固定最大资源数、最大嵌套深度、单文件最大字节、批量文件数上界及 unsupported 字段策略。
- 须输出字段路径、严重级别、缺失必填 witness 与 schema 版本字段；禁止将 warning 与 error 混为同一严重级别而不带级别字段。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及 schema 失败、kind 未知、深度超限、批量部分失败错误体；须含 API 契约自动化测试覆盖典型 Deployment 校验与至少一类缺失必填或 kind 未知分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.k8smanifest` 及其子包；单元测试仅限 `com.devtools.k8smanifest.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 kubectl apply --dry-run 联调写在 DOC；单测须以构造多文档 YAML 与非法 apiVersion 样例满足校验契约，不得以仅 Pod 跳过 CRD 边界。
### 交付产物
- 清单解析、路径遍历、schema 占位校验、诊断聚合与对外门面逻辑单源，禁止在适配层复制第二套资源相等语义。
- `docs/DOC_192.md`，须含 CURL、字段释义、资源类型表、缺失字段与深度示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明多文档 `---` 切分、路径 Pointer 格式、schema 版本切换及最坏情况资源数上界。
- 禁止复述完整 kubeconfig 或 Secret 字面；掩码策略须在注释与 DOC 一致。
- 并发批量校验是否只读 schema 快照须在注释中写明。
### 验收标准
- 单测覆盖 Deployment 必填、kind 未知、路径定位、多文档、深度截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_192.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
