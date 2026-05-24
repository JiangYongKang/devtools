### 任务目标
- 为相册治理、隐私合规与取证预检提供 JPEG/TIFF 等常见容器中 EXIF 定向字段抽取：含 Orientation、GPS 占位（默认掩码）、DateTimeOriginal、Make/Model 摘要，须在 DOC 锁定支持 IFD 子集，默认假设禁止在默认响应路径输出精确 GPS 或设备序列号全文。
- 按不修改图像 payload、不执行缩略图解码为假设；与任务 081 图片批处理为弱耦合，须在 DOC 声明本任务仅读元数据，禁止跨包复写对方水印/缩放语义。
- 服务质量预期为相同采样与选项下字段表与掩码策略确定，支持批量图片与部分失败索引，便于隐私审计与发布闸门对齐。
### 任务要求
- 须在 DOC 固定单文件最大字节、最大 IFD 条目、批量条数上界、GPS 掩码规则及是否拒绝 malformed EXIF 仍返回部分字段。
- 须输出 Orientation 枚举解释、时间字段 UTC 占位、GPS 区域级掩码与 unknown tag 计数；禁止对非图像魔数静默返回非空 EXIF 而不给类型错误码。
- 对外 HTTP 须在 DOC 提供 CURL、请求/响应字段表及解析失败、GPS 拒绝导出、体量拒绝、批量部分失败错误体；须含 API 契约自动化测试覆盖典型 Orientation 成功与至少一类 malformed 或 GPS 掩码分支。
### 任务约束
- 业务实现、对外适配及本任务领域内配置承载类型（若有）仅限 `com.devtools.exifparse` 及其子包；单元测试仅限 `com.devtools.exifparse.test` 及其子包。
- 禁止修改其他任务所辖包内代码；禁止修改 root `pom.xml`、共享 BOM、父子 POM 或 `application*.yml` 等跨任务构建与运行时配置文件。
- 真实 RAW/HEIC 联调写在 DOC；单测须以构造 EXIF 与损坏 APP1 段样例满足抽取契约，不得以仅 Orientation 跳过 GPS 掩码用例。
### 交付产物
- 魔数识别、IFD 遍历、字段映射、掩码与对外门面逻辑单源，禁止在适配层复制第二套 tag 相等语义。
- `docs/DOC_176.md`，须含 CURL、字段释义、掩码表、malformed 与 GPS 示例及错误体说明。
- 本任务包内实现与 **2～3** 个单元测试文件，不得使用 `@DisplayName`。
### 注释规范
- 每方法须中文说明 endianness、IFD 链深度守卫、GPS rational 转换占位及最坏情况 tag 数上界。
- 禁止复述精确坐标或设备唯一标识字面；与任务 081 职责差异须在注释与 DOC 一致。
- 流式读取与是否避免整图物化须在注释中写明。
### 验收标准
- 单测覆盖 Orientation、时间字段、GPS 掩码、unknown tag 计数、malformed EXIF、非图像拒绝、批量部分失败分支，且含 HTTP 契约用例。
- `DOC_176.md` 中 CURL 与字段表足以独立复现。
- 包隔离与中文注释抽检符合 TASK。
