package com.devtools.ghactions;

/**
 * GitHub Actions Workflow 摘要锁定上界与 schema 子集常量。
 * 所有数值由 DOC 声明为只读发布，禁止在运行时通过配置修改。
 *
 * 静态图 disclaimer：本工具执行静态 needs 分析而非运行队列真值，
 * 不连接 GitHub API，环检测基于 YAML 文本解析结果。
 */
public final class GhActionsLimits {

    /** 中文说明：单 workflow 最大 job 数上界；超过后拒绝，避免图分析爆炸。 */
    public static final int MAX_JOBS = 512;

    /** 中文说明：matrix 展开占位上限；matrix 维度乘积超过此值时使用占位而非真实展开。 */
    public static final int MAX_MATRIX_EXPANSION = 64;

    /** 中文说明：单 workflow YAML 最大字节数；超过直接拒绝，避免大内存占用。 */
    public static final int MAX_WORKFLOW_BYTES = 131072;

    /** 中文说明：批量请求条数上界；超过直接返回 SIZE_REJECTED。 */
    public static final int MAX_BATCH_ITEMS = 16;

    /** 中文说明：最大 needs 依赖链长度，用于环检测栈保护。 */
    public static final int MAX_NEEDS_CHAIN = 128;

    /** 中文说明：secrets/context 掩码策略标记；用于 DOC 对齐审计。 */
    public static final String SECRET_MASK = "[SECURE]";

    /** 中文说明：Actions schema 子集版本号，仅支持 GitHub Actions 核心子集。 */
    public static final String ACTIONS_SUBSET_VERSION = "gh-actions-subset-v2.30";

    /** 中文说明：摘要规则版本号，用于发布闸门审计对齐。 */
    public static final String SUMMARY_RULES_VERSION = "gha-needs-summary-v1.0.0";

    private GhActionsLimits() {
    }
}
