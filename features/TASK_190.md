### 任务目标
- 为流计算作业审查、Flink 运维与 SQL 培训提供 Flink SQL 片段中窗口语义（TUMBLE/HOP/SESSION/CUMULATE 占位）注释骨架、时间属性（proc/event time）占位说明与水线/迟到占位字段摘要：须在 DOC 锁定 Flink 版本子集，默认假设不连接 JobManager 且禁止对未声明时间属性的窗口静默生成看似完整的语义注释。
- 按与任务 189 Spark SQL 排版、018 SQL 排版为弱耦合：须在 DOC 声明本任务侧重窗口语义注释而非通用排版，禁止跨包复写对方 CTE/缩进规则。
- 服务质量预期为相同 SQL 与规则版本下窗口注释块与诊断列表确定，支持批量片段与部分失败索引，便于变更审计与 on-call 对齐。
### 任务要求
- 须在 DOC 固定支持的窗口函数表、时间属性识别规则版本、单片段最大字节、批量条数上界及 GROUP WINDOW vs OVER WINDOW 区分策略。
- 须输出逐窗口注释骨架、缺失 time attribute 警告、未知窗口函数标记与 parse 失败定位；禁止将 warning 与 error 混为同一严重级别而不带级别字段。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及窗口语义缺失、方言不支持、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型 TUMBLE 注释与至少一类缺 time attribute 或未知窗口分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.flinksql` 及其子包；单元测试仅限 `com.devtools.flinksql.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改根 `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 Flink SQL Client 联调写在 DOC；单测须以构造 HOP/SESSION 与缺 WATERMARK 样例满足注释契约，不得以仅 TUMBLE 跳过 SESSION 边界。
### 交付产物
- 窗口识别、时间属性占位、注释骨架生成、诊断聚合与对外门面逻辑单源，禁止在适配层复制第二套窗口参数相等语义。
- `docs/DOC_190.md`，须含 CURL、字段释义、窗口函数表、缺失 time attribute 与未知窗口示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 GROUP WINDOW 与 OVER 窗口识别边界、WATERMARK 占位级别、规则表版本切换及最坏情况字节上界。
- 与任务 189 Spark 排版差异须在注释与 DOC 对齐，禁止复述完整流作业 SQL 或密钥字面。
- 并发批量注释是否只读规则快照须在注释中写明。
### 验收标准
- 单测覆盖 TUMBLE/HOP/SESSION 注释骨架、time attribute 缺失警告、未知窗口、parse 失败、体量截断、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_190.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
