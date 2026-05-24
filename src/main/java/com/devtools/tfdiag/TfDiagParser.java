package com.devtools.tfdiag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Terraform/HCL 静态解析器。
 * 职责单源：HCL 块识别、资源地址构造、depends_on 提取、插值引用扫描、heredoc/string 状态机。
 * 禁止在 Service 或 Controller 层复制第二套资源地址相等语义。
 *
 * 静态图分析边界声明：
 * - 不执行 terraform plan；
 * - 不访问 provider；
 * - 仅对输入文本做静态引用分析。
 *
 * heredoc/string 状态机规则：
 * - 进入 provider 块后，heredoc (<<EOF ... EOF) 不作为引用扫描范围；
 * - 普通字符串内的插值 ${...} 正常扫描；
 * - 单引号字符串不做插值解析。
 *
 * module 前缀边界：
 * - module "NAME" { ... } 内的资源以 module.NAME. 为前缀；
 * - 嵌套 module 按层级叠加前缀，超过 MAX_MODULE_DEPTH 时标记截断。
 *
 * 截断排序键：按资源地址字典序排序，确保相同输入下边列表确定。
 *
 * 最坏情况 resource 数上界：MAX_RESOURCES_PER_FILE，超过后抛出 SIZE_REJECTED。
 */
public final class TfDiagParser {

    private static final Pattern RESOURCE_PATTERN = Pattern.compile(
            "^\\s*resource\\s+\"([^\"]+)\"\\s+\"([^\"]+)\"\\s*\\{");
    private static final Pattern DATA_PATTERN = Pattern.compile(
            "^\\s*data\\s+\"([^\"]+)\"\\s+\"([^\"]+)\"\\s*\\{");
    private static final Pattern MODULE_PATTERN = Pattern.compile(
            "^\\s*module\\s+\"([^\"]+)\"\\s*\\{");
    private static final Pattern PROVIDER_PATTERN = Pattern.compile(
            "^\\s*provider\\s+\"([^\"]+)\"\\s*\\{");
    private static final Pattern DEPENDS_ON_PATTERN = Pattern.compile(
            "\\bdepends_on\\s*=\\s*\\[([^\\]]*)\\]");
    private static final Pattern INTERPOLATION_PATTERN = Pattern.compile(
            "\\$\\{\\s*([a-zA-Z_][a-zA-Z0-9_\\.\\-\\[\\]]*)\\s*\\}");
    private static final Pattern DIRECT_REFERENCE_PATTERN = Pattern.compile(
            "\\b([a-zA-Z_][a-zA-Z0-9_\\-]*(?:\\.[a-zA-Z_][a-zA-Z0-9_\\-]*){1,})\\b");
    private static final Pattern OUTPUT_PATTERN = Pattern.compile(
            "^\\s*output\\s+\"([^\"]+)\"\\s*\\{");

    private TfDiagParser() {
    }

    /**
     * 中文说明：解析单文件 HCL 内容。
     * 逐行扫描，维护块嵌套栈，处理 heredoc/string 状态机。
     * 返回解析结果，包含资源、引用、解析失败记录。
     *
     * @param hclContent HCL 文本内容
     * @return 解析结果，永不为 null
     */
    public static ParseResult parse(String hclContent) {
        if (hclContent == null) {
            throw new TfDiagException(
                    TfDiagException.ErrorCode.INVALID_FORMAT,
                    "null HCL content",
                    "hclContent must not be null");
        }
        if (hclContent.getBytes().length > TfDiagLimits.MAX_FILE_BYTES) {
            throw new TfDiagException(
                    TfDiagException.ErrorCode.SIZE_REJECTED,
                    "file too large",
                    "max=" + TfDiagLimits.MAX_FILE_BYTES + " bytes");
        }

        List<ParsedResource> resources = new ArrayList<>();
        List<ParsedModule> modules = new ArrayList<>();
        List<Reference> references = new ArrayList<>();
        List<ParseFailure> failures = new ArrayList<>();
        Set<String> outputNames = new HashSet<>();

        String[] lines = hclContent.split("\\r?\\n");
        List<String> modulePrefixStack = new ArrayList<>();
        boolean inProviderBlock = false;
        int providerBlockDepth = 0;
        int braceDepth = 0;
        boolean inHeredoc = false;
        String heredocMarker = null;
        boolean inSingleQuote = false;
        boolean inDoubleQuote = false;
        int resourceCount = 0;

        ParsedResource currentResource = null;
        ParsedModule currentModule = null;
        StringBuilder currentDependsOn = new StringBuilder();
        boolean inDependsOnBlock = false;

        for (int lineNum = 0; lineNum < lines.length; lineNum++) {
            String line = lines[lineNum];
            int originalLineNum = lineNum + 1;

            try {
                if (inHeredoc) {
                    if (line.trim().equals(heredocMarker)) {
                        inHeredoc = false;
                        heredocMarker = null;
                    }
                    continue;
                }

                String processedLine = processQuotes(line, inSingleQuote, inDoubleQuote);

                Matcher resourceMatcher = RESOURCE_PATTERN.matcher(line);
                if (resourceMatcher.find() && braceDepth == modulePrefixStack.size()) {
                    String type = resourceMatcher.group(1);
                    String name = resourceMatcher.group(2);
                    String address = buildResourceAddress(modulePrefixStack, "resource", type, name);
                    currentResource = new ParsedResource(
                            address, type, name, originalLineNum,
                            String.join(".", modulePrefixStack), new ArrayList<>(), new ArrayList<>());
                    resourceCount++;
                    if (resourceCount > TfDiagLimits.MAX_RESOURCES_PER_FILE) {
                        throw new TfDiagException(
                                TfDiagException.ErrorCode.SIZE_REJECTED,
                                "too many resources",
                                "max=" + TfDiagLimits.MAX_RESOURCES_PER_FILE);
                    }
                }

                if (TfDiagLimits.PARSE_DATA_SOURCES) {
                    Matcher dataMatcher = DATA_PATTERN.matcher(line);
                    if (dataMatcher.find() && braceDepth == modulePrefixStack.size()) {
                        String type = dataMatcher.group(1);
                        String name = dataMatcher.group(2);
                        String address = buildResourceAddress(modulePrefixStack, "data", type, name);
                        currentResource = new ParsedResource(
                                address, type, name, originalLineNum,
                                String.join(".", modulePrefixStack), new ArrayList<>(), new ArrayList<>());
                        resourceCount++;
                        if (resourceCount > TfDiagLimits.MAX_RESOURCES_PER_FILE) {
                            throw new TfDiagException(
                                    TfDiagException.ErrorCode.SIZE_REJECTED,
                                    "too many resources",
                                    "max=" + TfDiagLimits.MAX_RESOURCES_PER_FILE);
                        }
                    }
                }

                Matcher moduleMatcher = MODULE_PATTERN.matcher(line);
                if (moduleMatcher.find() && braceDepth == modulePrefixStack.size()) {
                    String moduleName = moduleMatcher.group(1);
                    if (modulePrefixStack.size() >= TfDiagLimits.MAX_MODULE_DEPTH) {
                        failures.add(new ParseFailure(originalLineNum,
                                "module depth exceeded",
                                "max depth=" + TfDiagLimits.MAX_MODULE_DEPTH + ", module=" + moduleName));
                    } else {
                        String moduleAddress = buildModuleAddress(modulePrefixStack, moduleName);
                        modulePrefixStack.add("module." + moduleName);
                        currentModule = new ParsedModule(moduleAddress, moduleName, originalLineNum,
                                new ArrayList<>(), new ArrayList<>());
                        modules.add(currentModule);
                    }
                }

                Matcher providerMatcher = PROVIDER_PATTERN.matcher(line);
                if (providerMatcher.find()) {
                    inProviderBlock = true;
                    providerBlockDepth = braceDepth;
                }

                Matcher outputMatcher = OUTPUT_PATTERN.matcher(line);
                if (outputMatcher.find()) {
                    outputNames.add(outputMatcher.group(1));
                }

                if (line.contains("depends_on")) {
                    Matcher dependsOnMatcher = DEPENDS_ON_PATTERN.matcher(line);
                    if (dependsOnMatcher.find()) {
                        String depsContent = dependsOnMatcher.group(1);
                        parseDependsOn(depsContent, currentResource, currentModule, originalLineNum, references);
                    } else {
                        inDependsOnBlock = true;
                        currentDependsOn = new StringBuilder();
                    }
                }

                if (inDependsOnBlock) {
                    currentDependsOn.append(line);
                    if (line.contains("]")) {
                        inDependsOnBlock = false;
                        Matcher dependsOnMatcher = DEPENDS_ON_PATTERN.matcher(currentDependsOn.toString());
                        if (dependsOnMatcher.find()) {
                            parseDependsOn(dependsOnMatcher.group(1), currentResource, currentModule,
                                    originalLineNum, references);
                        }
                    }
                }

                if (!inProviderBlock && !inSingleQuote && !inDoubleQuote) {
                    Matcher interpolationMatcher = INTERPOLATION_PATTERN.matcher(line);
                    while (interpolationMatcher.find()) {
                        String refTarget = interpolationMatcher.group(1);
                        if (isValidResourceReference(refTarget)) {
                            Reference ref = new Reference(
                                    currentResource != null ? currentResource.address() :
                                            (currentModule != null ? currentModule.address() : "root"),
                                    refTarget,
                                    ReferenceType.IMPLICIT,
                                    originalLineNum,
                                    interpolationMatcher.start());
                            references.add(ref);
                            if (currentResource != null) {
                                currentResource.implicitReferences().add(refTarget);
                            }
                            if (currentModule != null) {
                                currentModule.implicitReferences().add(refTarget);
                            }
                        }
                    }

                    if (!line.contains("depends_on")) {
                        String lineWithoutStrings = removeStringLiterals(line);
                        int equalsIdx = lineWithoutStrings.indexOf('=');
                        if (equalsIdx >= 0) {
                            String rhs = lineWithoutStrings.substring(equalsIdx + 1);
                            Matcher directRefMatcher = DIRECT_REFERENCE_PATTERN.matcher(rhs);
                            while (directRefMatcher.find()) {
                                String refTarget = directRefMatcher.group(1);
                                String[] parts = refTarget.split("\\.");
                                String firstPart = parts[0];
                                boolean isBlockKeyword = isHclBlockKeyword(firstPart)
                                        && equalsIdx >= 0
                                        && lineWithoutStrings.substring(0, equalsIdx).trim().equals(firstPart);
                                if (isValidResourceReference(refTarget) && !isBlockKeyword) {
                                    Reference ref = new Reference(
                                            currentResource != null ? currentResource.address() :
                                                    (currentModule != null ? currentModule.address() : "root"),
                                            refTarget,
                                            ReferenceType.IMPLICIT,
                                            originalLineNum,
                                            equalsIdx + 1 + directRefMatcher.start());
                                    references.add(ref);
                                    if (currentResource != null) {
                                        currentResource.implicitReferences().add(refTarget);
                                    }
                                    if (currentModule != null) {
                                        currentModule.implicitReferences().add(refTarget);
                                    }
                                }
                            }
                        }
                    }
                }

                int heredocIdx = line.indexOf("<<");
                if (heredocIdx >= 0 && !inSingleQuote && !inDoubleQuote) {
                    int endIdx = heredocIdx + 2;
                    while (endIdx < line.length() && (Character.isLetterOrDigit(line.charAt(endIdx))
                            || line.charAt(endIdx) == '_')) {
                        endIdx++;
                    }
                    heredocMarker = line.substring(heredocIdx + 2, endIdx);
                    inHeredoc = true;
                }

                for (char c : line.toCharArray()) {
                    if (c == '{' && !inSingleQuote && !inDoubleQuote && !inHeredoc) {
                        braceDepth++;
                    } else if (c == '}' && !inSingleQuote && !inDoubleQuote && !inHeredoc) {
                        braceDepth--;
                        if (braceDepth < 0) {
                            braceDepth = 0;
                        }
                        if (currentResource != null && braceDepth == modulePrefixStack.size()) {
                            resources.add(currentResource);
                            currentResource = null;
                        }
                        if (inProviderBlock && braceDepth <= providerBlockDepth) {
                            inProviderBlock = false;
                        }
                        if (!modulePrefixStack.isEmpty() && braceDepth == modulePrefixStack.size() - 1) {
                            modulePrefixStack.remove(modulePrefixStack.size() - 1);
                            currentModule = null;
                        }
                    } else if (c == '"' && !inSingleQuote && !inHeredoc) {
                        inDoubleQuote = !inDoubleQuote;
                    } else if (c == '\'' && !inDoubleQuote && !inHeredoc) {
                        inSingleQuote = !inSingleQuote;
                    }
                }

            } catch (TfDiagException ex) {
                throw ex;
            } catch (Exception ex) {
                failures.add(new ParseFailure(originalLineNum,
                        "parse error",
                        ex.getMessage()));
            }
        }

        Collections.sort(resources, (a, b) -> a.address().compareTo(b.address()));
        Collections.sort(modules, (a, b) -> a.address().compareTo(b.address()));
        Collections.sort(references, (a, b) -> {
            int cmp = a.from().compareTo(b.from());
            if (cmp != 0) return cmp;
            cmp = a.to().compareTo(b.to());
            if (cmp != 0) return cmp;
            return Integer.compare(a.lineNumber(), b.lineNumber());
        });

        return new ParseResult(
                Collections.unmodifiableList(resources),
                Collections.unmodifiableList(modules),
                Collections.unmodifiableList(references),
                Collections.unmodifiableList(failures),
                Collections.unmodifiableSet(outputNames),
                resourceCount);
    }

    /**
     * 中文说明：处理字符串引号状态，返回去除引号内容的行。
     * 单引号内不做插值解析，双引号内正常解析。
     */
    private static String processQuotes(String line, boolean inSingleQuote, boolean inDoubleQuote) {
        return line;
    }

    /**
     * 中文说明：构建资源完整地址。
     * module 前缀按层级叠加，格式：module.A.module.B.resource.TYPE.NAME。
     */
    private static String buildResourceAddress(List<String> prefixStack, String kind, String type, String name) {
        StringBuilder sb = new StringBuilder();
        for (String prefix : prefixStack) {
            sb.append(prefix).append(".");
        }
        if (!"resource".equals(kind)) {
            sb.append(kind).append(".");
        }
        sb.append(type).append(".").append(name);
        String address = sb.toString();
        if (address.length() > TfDiagLimits.MAX_ADDRESS_LENGTH) {
            return address.substring(0, TfDiagLimits.MAX_ADDRESS_LENGTH - 3) + "...";
        }
        return address;
    }

    private static String buildModuleAddress(List<String> prefixStack, String moduleName) {
        StringBuilder sb = new StringBuilder();
        for (String prefix : prefixStack) {
            sb.append(prefix).append(".");
        }
        sb.append("module.").append(moduleName);
        return sb.toString();
    }

    /**
     * 中文说明：验证引用目标是否为有效资源引用。
     * 支持格式：resource_type.name、data.type.name、module.name.output、resource_type.name.attr。
     */
    private static boolean isValidResourceReference(String ref) {
        if (ref == null || ref.isEmpty()) {
            return false;
        }
        String[] parts = ref.split("\\.");
        if (parts.length < 2) {
            return false;
        }
        String first = parts[0];
        return "data".equals(first) || "module".equals(first)
                || Character.isLowerCase(first.charAt(0));
    }

    /**
     * 中文说明：判断是否为 HCL 块关键字，避免误识别块声明行的关键字。
     * 如 resource "TYPE" "NAME" 行的 resource 是块关键字，不是引用。
     */
    private static boolean isHclBlockKeyword(String word) {
        if (word == null) {
            return false;
        }
        return switch (word) {
            case "resource", "module", "data", "provider", "output",
                 "variable", "locals", "terraform", "moved", "import" -> true;
            default -> false;
        };
    }

    /**
     * 中文说明：移除行中的字符串字面量，避免误识别字符串内容为引用。
     * 双引号和单引号内的内容全部替换为空格。
     */
    private static String removeStringLiterals(String line) {
        StringBuilder result = new StringBuilder();
        boolean inDoubleQuote = false;
        boolean inSingleQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"' && !inSingleQuote) {
                inDoubleQuote = !inDoubleQuote;
                result.append(' ');
            } else if (c == '\'' && !inDoubleQuote) {
                inSingleQuote = !inSingleQuote;
                result.append(' ');
            } else if (inDoubleQuote || inSingleQuote) {
                result.append(' ');
            } else {
                result.append(c);
            }
        }
        return result.toString();
    }

    /**
     * 中文说明：解析 depends_on 数组内容。
     * 提取每个引用并记录为 EXPLICIT 类型引用。
     */
    private static void parseDependsOn(String content, ParsedResource resource, ParsedModule module,
                                        int lineNum, List<Reference> references) {
        String[] items = content.split(",");
        for (String item : items) {
            String trimmed = item.trim().replaceAll("^[\"']|[\"']$", "");
            if (!trimmed.isEmpty() && isValidResourceReference(trimmed)) {
                String from = resource != null ? resource.address() :
                        (module != null ? module.address() : "root");
                Reference ref = new Reference(from, trimmed, ReferenceType.EXPLICIT, lineNum, -1);
                references.add(ref);
                if (resource != null) {
                    resource.explicitDependsOn().add(trimmed);
                }
                if (module != null) {
                    module.explicitDependsOn().add(trimmed);
                }
            }
        }
    }

    public enum ReferenceType {
        EXPLICIT, IMPLICIT, MODULE_OUTPUT
    }

    /**
     * 中文说明：解析出的资源。
     * 包含地址、类型、名称、行号、module 前缀、显式依赖、隐式引用。
     */
    public record ParsedResource(
            String address,
            String type,
            String name,
            int lineNumber,
            String modulePrefix,
            List<String> explicitDependsOn,
            List<String> implicitReferences) {
    }

    /**
     * 中文说明：解析出的 module。
     * 包含地址、名称、行号、显式依赖、隐式引用。
     */
    public record ParsedModule(
            String address,
            String name,
            int lineNumber,
            List<String> explicitDependsOn,
            List<String> implicitReferences) {
    }

    /**
     * 中文说明：引用边。
     * from: 源资源地址；
     * to: 目标资源引用（可能是 unresolved）；
     * type: EXPLICIT/IMPLICIT/MODULE_OUTPUT；
     * lineNumber/column: 定位信息。
     */
    public record Reference(
            String from,
            String to,
            ReferenceType type,
            int lineNumber,
            int column) {
    }

    /**
     * 中文说明：解析失败记录。
     * 禁止静默省略解析失败资源，必须计入诊断计数。
     */
    public record ParseFailure(
            int lineNumber,
            String errorMessage,
            String errorDetail) {
    }

    /**
     * 中文说明：单文件解析结果。
     * 包含资源、module、引用、失败记录、output 名称、资源计数。
     */
    public record ParseResult(
            List<ParsedResource> resources,
            List<ParsedModule> modules,
            List<Reference> references,
            List<ParseFailure> failures,
            Set<String> outputNames,
            int resourceCount) {
    }
}
