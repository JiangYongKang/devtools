### 任务目标
- 为配置管理审计、变更窗口与合规抽检提供 Ansible Playbook YAML 任务列表摘要：含 play 名、task 名、module 占位、become/tags/when 条件占位与 handler 通知关系摘要，须在 DOC 锁定 module 支持表版本，默认假设 playbook 可达数百 task 且禁止对 include/import 循环静默通过。
- 按不连接 ansible-playbook --check 为假设；须在 DOC 声明摘要不含 vault 解密后变量真值。
- 服务质量预期为相同 playbook 与选项下任务展平列表确定排序，支持批量文件与部分失败索引，便于 review 对齐。
### 任务要求
- 须在 DOC 固定最大 play/task 数、include 深度、单文件最大字节、批量文件数上界及 vault 字段掩码策略。
- 须输出展平 task 路径、module 统计、notify/handler 边与循环 include witness；禁止对 YAML 语法错误静默跳过 play 而不给 parse 失败码。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及 include 环、parse 失败、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型单 play 摘要与至少一类 include 环或 parse 失败分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.ansiblepb` 及其子包；单元测试仅限 `com.devtools.ansiblepb.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 Ansible Tower 联调写在 DOC；单测须以构造 include_tasks 环与 handler notify 样例满足摘要契约，不得以仅 debug 模块跳过 include 深度边界。
### 交付产物
- YAML 解析、task 展平、handler 图、循环检测与对外门面逻辑单源，禁止在适配层复制第二套 task 路径相等语义。
- `docs/DOC_196.md`，须含 CURL、字段释义、module 表、include 环与掩码示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 include/import 深度守卫、vault 掩码、并列稳定键及最坏情况 task 数上界。
- 禁止复述 vault 明文或 SSH 私钥字面；与 ansible-lint 差异须在注释与 DOC 一致。
- 并发批量解析是否只读输入须在注释中写明。
### 验收标准
- 单测覆盖 task 展平、handler notify、include 环、parse 失败、vault 掩码、体量截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_196.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
