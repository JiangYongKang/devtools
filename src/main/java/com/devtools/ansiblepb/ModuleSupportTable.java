package com.devtools.ansiblepb;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/**
 * Ansible Module 支持表。
 * 按 DOC 锁定版本 MODULE_TABLE_VERSION，发布后不可变。
 * 分类用于摘要显示与审计归类，与 ansible-lint 分类可能存在差异。
 *
 * 与 ansible-lint 的差异：
 * - ansible-lint 做语法与最佳实践检查，本表仅做 module 存在性与分类摘要
 * - 本表不覆盖 FQCN 全限定名映射，仅识别常用 module 短名
 * - 未知 module 标记为 "其他" 分类，不报错仅做统计
 *
 * 禁止在解析层或 Service 层复写此表逻辑，须通过 lookup 单源访问。
 */
public final class ModuleSupportTable {

    private static final Map<String, ModuleMeta> MODULES = new HashMap<>();

    static {
        // 命令执行类
        MODULES.put("command", new ModuleMeta("command", "命令执行"));
        MODULES.put("shell", new ModuleMeta("shell", "命令执行"));
        MODULES.put("script", new ModuleMeta("script", "命令执行"));
        MODULES.put("raw", new ModuleMeta("raw", "命令执行"));

        // 文件管理类
        MODULES.put("copy", new ModuleMeta("copy", "文件管理"));
        MODULES.put("template", new ModuleMeta("template", "文件管理"));
        MODULES.put("file", new ModuleMeta("file", "文件管理"));
        MODULES.put("lineinfile", new ModuleMeta("lineinfile", "文件管理"));
        MODULES.put("blockinfile", new ModuleMeta("blockinfile", "文件管理"));
        MODULES.put("fetch", new ModuleMeta("fetch", "文件管理"));
        MODULES.put("synchronize", new ModuleMeta("synchronize", "文件管理"));

        // 包管理类
        MODULES.put("yum", new ModuleMeta("yum", "包管理"));
        MODULES.put("apt", new ModuleMeta("apt", "包管理"));
        MODULES.put("dnf", new ModuleMeta("dnf", "包管理"));
        MODULES.put("pkg", new ModuleMeta("pkg", "包管理"));
        MODULES.put("pip", new ModuleMeta("pip", "包管理"));
        MODULES.put("gem", new ModuleMeta("gem", "包管理"));

        // 服务管理类
        MODULES.put("service", new ModuleMeta("service", "服务管理"));
        MODULES.put("systemd", new ModuleMeta("systemd", "服务管理"));
        MODULES.put("supervisorctl", new ModuleMeta("supervisorctl", "服务管理"));

        // 用户管理类
        MODULES.put("user", new ModuleMeta("user", "用户管理"));
        MODULES.put("group", new ModuleMeta("group", "用户管理"));
        MODULES.put("authorized_key", new ModuleMeta("authorized_key", "用户管理"));

        // 网络类
        MODULES.put("get_url", new ModuleMeta("get_url", "网络"));
        MODULES.put("uri", new ModuleMeta("uri", "网络"));
        MODULES.put("firewalld", new ModuleMeta("firewalld", "网络"));
        MODULES.put("iptables", new ModuleMeta("iptables", "网络"));

        // 数据库类
        MODULES.put("mysql_db", new ModuleMeta("mysql_db", "数据库"));
        MODULES.put("mysql_user", new ModuleMeta("mysql_user", "数据库"));
        MODULES.put("postgresql_db", new ModuleMeta("postgresql_db", "数据库"));
        MODULES.put("postgresql_user", new ModuleMeta("postgresql_user", "数据库"));

        // 调试与流程控制
        MODULES.put("debug", new ModuleMeta("debug", "调试"));
        MODULES.put("assert", new ModuleMeta("assert", "调试"));
        MODULES.put("fail", new ModuleMeta("fail", "调试"));
        MODULES.put("pause", new ModuleMeta("pause", "调试"));

        // Include 类（特殊处理）
        MODULES.put("include_tasks", new ModuleMeta("include_tasks", "Include"));
        MODULES.put("import_playbook", new ModuleMeta("import_playbook", "Include"));
        MODULES.put("import_tasks", new ModuleMeta("import_tasks", "Include"));
        MODULES.put("include_role", new ModuleMeta("include_role", "Include"));
        MODULES.put("import_role", new ModuleMeta("import_role", "Include"));

        // 其他常用
        MODULES.put("set_fact", new ModuleMeta("set_fact", "变量"));
        MODULES.put("gather_facts", new ModuleMeta("gather_facts", "变量"));
        MODULES.put("wait_for", new ModuleMeta("wait_for", "实用工具"));
        MODULES.put("stat", new ModuleMeta("stat", "实用工具"));
    }

    private ModuleSupportTable() {
    }

    /**
     * 中文说明：查找 module 元数据。
     * 未知 module 返回 null，由调用方标记为 "其他" 分类。
     * FQCN 形式如 "ansible.builtin.command" 仅取最后一段匹配。
     */
    public static ModuleMeta lookup(String moduleName) {
        if (moduleName == null) {
            return null;
        }
        String shortName = moduleName;
        int dotIdx = moduleName.lastIndexOf('.');
        if (dotIdx > 0 && dotIdx < moduleName.length() - 1) {
            shortName = moduleName.substring(dotIdx + 1);
        }
        return MODULES.get(shortName);
    }

    /**
     * 中文说明：判断是否为 include 类 module。
     * include/import 类 module 需要特殊处理：展开 task、深度守卫、循环检测。
     */
    public static boolean isIncludeModule(String moduleName) {
        if (moduleName == null) {
            return false;
        }
        return Set.of(
                "include_tasks",
                "import_tasks",
                "include_role",
                "import_role",
                "import_playbook"
        ).contains(moduleName) || moduleName.endsWith(".include_tasks") || moduleName.endsWith(".import_tasks");
    }

    /**
     * 中文说明：Module 元数据。
     * 包含名称与分类，用于摘要统计与显示。
     */
    public record ModuleMeta(
            String name,
            String category) {
    }
}
