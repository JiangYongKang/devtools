### 任务目标
- 为 Helm 发布评审、多环境 values 叠加与 GitOps 合并提供 values YAML 深度合并、键路径冲突检测、数组替换 vs 合并策略说明与合并结果 diff 摘要能力：须在 DOC 锁定 merge 规则版本（含 sprig 类语义占位），默认假设多层 values 叠加且禁止对类型冲突静默 coerce 而不留 witness。
- 按不连接 Tiller/Helm 集群 release 为假设；须在 DOC 声明本任务仅做文本级合并预览，不渲染 Chart 模板。
- 服务质量预期为相同输入对与 merge 选项下冲突列表与 diff hunk 确定，支持批量 merge 与部分失败索引，便于 PR 闸门对齐。
### 任务要求
- 须在 DOC 固定最大嵌套深度、最大键数、单文件最大字节、批量对数上界及数组 merge 策略枚举。
- 须输出合并后 YAML 或 diff 摘要、冲突 witness、类型不匹配定位与截断标记；禁止对空 overlay 静默返回非空成功而不给显式空态码。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及类型冲突、深度拒绝、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型深度合并与至少一类数组或类型冲突分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.helmvalues` 及其子包；单元测试仅限 `com.devtools.helmvalues.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 helm template 联调写在 DOC；单测须以构造 array 覆盖与 bool/string 冲突样例满足 merge 契约，不得以仅扁平键跳过深度合并边界。
### 交付产物
- YAML 解析、深度 merge、冲突检测、diff 摘要与对外门面逻辑单源，禁止在适配层复制第二套键路径相等语义。
- `docs/DOC_193.md`，须含 CURL、字段释义、merge 规则表、冲突与截断示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明数组 merge 策略、null 覆盖语义、深度守卫及最坏情况键数上界。
- 禁止复述完整 values 中的密钥字面；与 Helm 官方 merge 差异须在注释与 DOC 一致。
- 并发批量 merge 是否乐观版本冲突须在注释中写明。
### 验收标准
- 单测覆盖深度合并、array 冲突、类型冲突、diff 摘要、深度截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_193.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
