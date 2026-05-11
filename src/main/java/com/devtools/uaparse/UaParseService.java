package com.devtools.uaparse;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

@Service
public class UaParseService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INPUT_TOO_LONG = "INPUT_TOO_LONG";
    private static final String ERROR_CODE_BATCH_TOO_LARGE = "BATCH_TOO_LARGE";
    private static final String ERROR_CODE_BATCH_PRODUCT_EXCEEDED = "BATCH_PRODUCT_EXCEEDED";
    private static final String ERROR_CODE_INVALID_ENCODING = "INVALID_ENCODING";
    private static final String ERROR_CODE_PARSE_FAILED = "PARSE_FAILED";

    private static final String UNKNOWN = "Unknown";
    private static final int MAX_SINGLE_UA_LENGTH = 1024;
    private static final int MAX_BATCH_SIZE = 100;
    private static final int MAX_BATCH_LENGTH_PRODUCT = 50000;
    private static final String RULE_VERSION = "1.0.0";

    private static final Pattern[] BROWSER_PATTERNS = new Pattern[] {
            Pattern.compile("Edg/([\\d.]+)"),
            Pattern.compile("EdgA/([\\d.]+)"),
            Pattern.compile("OPR/([\\d.]+)"),
            Pattern.compile("Opera[/ ]([\\d.]+)"),
            Pattern.compile("Chrome/([\\d.]+)"),
            Pattern.compile("CriOS/([\\d.]+)"),
            Pattern.compile("Safari/([\\d.]+)"),
            Pattern.compile("Firefox/([\\d.]+)"),
            Pattern.compile("FxiOS/([\\d.]+)"),
            Pattern.compile("MSIE ([\\d.]+)"),
            Pattern.compile("Trident/.*rv:([\\d.]+)"),
    };

    private static final Pattern[] OS_PATTERNS = new Pattern[] {
            Pattern.compile("Windows NT ([\\d.]+)"),
            Pattern.compile("Windows Phone ([\\d.]+)"),
            Pattern.compile("Android ([\\d.]+)"),
            Pattern.compile("iPhone OS ([\\d_]+)"),
            Pattern.compile("iPad; CPU OS ([\\d_]+)"),
            Pattern.compile("Mac OS X ([\\d_]+)"),
            Pattern.compile("Linux ([\\d.]+)?"),
            Pattern.compile("CrOS ([\\d.]+)?"),
    };

    private static final Pattern MOBILE_PATTERN = Pattern.compile("Mobile|Android|iPhone|iPod|BlackBerry|IEMobile|Opera Mini|webOS|Symbian|Windows Phone");
    private static final Pattern TABLET_PATTERN = Pattern.compile("iPad|Tablet|PlayBook|Silk-Accelerated|Kindle|SM-T|GT-P");
    private static final Pattern BOT_PATTERN = Pattern.compile("bot|spider|crawler|slurp|scraper|archiver|feedfetcher|google-safety|mediapartners|facebookexternalhit|Twitterbot|LinkedInBot|Discordbot", Pattern.CASE_INSENSITIVE);
    private static final Pattern TV_PATTERN = Pattern.compile("TV|SmartTV|AppleTV|Xbox|PlayStation|Nintendo|Roku|Chromecast|Fire TV", Pattern.CASE_INSENSITIVE);

    public UaParseService() {
    }

    /**
     * 解析单个 User-Agent 字符串。
     * 字段回填优先级：先匹配浏览器，再操作系统，最后设备。
     * 短路失败：输入校验失败时立即抛出异常，不进行后续解析。
     * 线程安全：本方法无共享可变状态，可安全并发调用。
     *
     * @param request 包含 User-Agent 字符串的请求对象
     * @return 结构化解析结果
     * @throws UaParseException 当输入无效或解析失败时抛出
     */
    public UaParseResult parse(UaParseRequest request) {
        validateRequest(request);
        String userAgent = request.userAgent();
        validateUserAgent(userAgent);

        try {
            return doParse(userAgent, false);
        } catch (UaParseException e) {
            throw e;
        } catch (Exception e) {
            throw new UaParseException(
                    ERROR_CODE_PARSE_FAILED,
                    "Failed to parse User-Agent: " + e.getMessage(),
                    e
            );
        }
    }

    /**
     * 批量解析 User-Agent 字符串列表。
     * 字段回填优先级：与单个解析一致，逐项处理。
     * 短路失败：由 failFast 参数控制，true 时遇到第一个错误立即停止。
     * 线程安全：本方法无共享可变状态，可安全并发调用。
     * 批量顺序不变量：输出列表顺序与输入列表顺序严格一致。
     *
     * @param request 包含 User-Agent 列表和失败策略的批量请求
     * @return 批量解析结果，保持输入顺序
     * @throws UaParseException 当批量请求参数无效时抛出
     */
    public UaBatchParseResult batchParse(UaBatchParseRequest request) {
        validateBatchRequest(request);

        List<String> userAgents = request.userAgents();
        int batchSize = userAgents.size();

        if (batchSize > MAX_BATCH_SIZE) {
            throw new UaParseException(ERROR_CODE_BATCH_TOO_LARGE,
                    "Batch size (" + batchSize + ") exceeds limit (" + MAX_BATCH_SIZE + ")");
        }

        int totalLength = 0;
        for (String ua : userAgents) {
            if (ua != null) {
                totalLength += ua.length();
            }
        }

        if (totalLength > MAX_BATCH_LENGTH_PRODUCT) {
            throw new UaParseException(ERROR_CODE_BATCH_PRODUCT_EXCEEDED,
                    "Total input length (" + totalLength + ") exceeds batch limit (" + MAX_BATCH_LENGTH_PRODUCT + ")");
        }

        boolean failFast = request.failFastOrDefault();
        List<UaBatchParseResult.BatchResultItem> results = new ArrayList<>(batchSize);
        int successCount = 0;
        int failureCount = 0;

        for (int i = 0; i < batchSize; i++) {
            String ua = userAgents.get(i);
            try {
                if (ua == null) {
                    throw new UaParseException(ERROR_CODE_NULL_INPUT, "User-Agent cannot be null");
                }
                if (ua.isEmpty()) {
                    throw new UaParseException(ERROR_CODE_EMPTY_INPUT, "User-Agent cannot be empty");
                }
                if (ua.length() > MAX_SINGLE_UA_LENGTH) {
                    throw new UaParseException(ERROR_CODE_INPUT_TOO_LONG,
                            "User-Agent length (" + ua.length() + ") exceeds limit (" + MAX_SINGLE_UA_LENGTH + ")");
                }
                UaParseResult result = doParse(ua, false);
                results.add(new UaBatchParseResult.BatchResultItem(i, true, result, null, null));
                successCount++;
            } catch (UaParseException e) {
                results.add(new UaBatchParseResult.BatchResultItem(i, false, null, e.getErrorCode(), e.getMessage()));
                failureCount++;
                if (failFast) {
                    for (int j = i + 1; j < batchSize; j++) {
                        results.add(new UaBatchParseResult.BatchResultItem(j, false, null, "NOT_PROCESSED", "Not processed due to failFast"));
                    }
                    break;
                }
            }
        }

        return new UaBatchParseResult(
                failureCount == 0,
                batchSize,
                successCount,
                failureCount,
                results
        );
    }

    private void validateRequest(UaParseRequest request) {
        if (request == null) {
            throw new UaParseException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
    }

    private void validateUserAgent(String userAgent) {
        if (userAgent == null) {
            throw new UaParseException(ERROR_CODE_NULL_INPUT, "User-Agent cannot be null");
        }
        if (userAgent.isEmpty()) {
            throw new UaParseException(ERROR_CODE_EMPTY_INPUT, "User-Agent cannot be empty");
        }
        if (userAgent.length() > MAX_SINGLE_UA_LENGTH) {
            throw new UaParseException(ERROR_CODE_INPUT_TOO_LONG,
                    "User-Agent length (" + userAgent.length() + ") exceeds limit (" + MAX_SINGLE_UA_LENGTH + ")");
        }
    }

    private void validateBatchRequest(UaBatchParseRequest request) {
        if (request == null || request.userAgents() == null) {
            throw new UaParseException(ERROR_CODE_NULL_INPUT, "Batch request cannot be null");
        }
    }

    private UaParseResult doParse(String userAgent, boolean truncated) {
        String browserFamily = UNKNOWN;
        String browserMajor = null;
        String browserMinor = null;
        String browserPatch = null;
        String osFamily = UNKNOWN;
        String osMajor = null;
        String osMinor = null;
        String osPatch = null;
        String osPatchMinor = null;
        String deviceFamily = UNKNOWN;
        String deviceBrand = null;
        String deviceModel = null;

        String[] browserInfo = parseBrowser(userAgent);
        if (browserInfo != null) {
            browserFamily = browserInfo[0];
            if (browserInfo.length > 1 && browserInfo[1] != null) {
                String[] versionParts = browserInfo[1].split("\\.");
                if (versionParts.length > 0) browserMajor = versionParts[0];
                if (versionParts.length > 1) browserMinor = versionParts[1];
                if (versionParts.length > 2) browserPatch = versionParts[2];
            }
        }

        String[] osInfo = parseOS(userAgent);
        if (osInfo != null) {
            osFamily = osInfo[0];
            if (osInfo.length > 1 && osInfo[1] != null) {
                String version = osInfo[1].replace('_', '.');
                String[] versionParts = version.split("\\.");
                if (versionParts.length > 0) osMajor = versionParts[0];
                if (versionParts.length > 1) osMinor = versionParts[1];
                if (versionParts.length > 2) osPatch = versionParts[2];
                if (versionParts.length > 3) osPatchMinor = versionParts[3];
            }
        }

        String[] deviceInfo = parseDevice(userAgent);
        if (deviceInfo != null) {
            deviceFamily = deviceInfo[0];
            if (deviceInfo.length > 1) deviceBrand = deviceInfo[1];
            if (deviceInfo.length > 2) deviceModel = deviceInfo[2];
        }

        boolean isBot = BOT_PATTERN.matcher(userAgent).find();
        boolean isTV = !isBot && TV_PATTERN.matcher(userAgent).find();
        boolean isMobile = !isBot && !isTV && MOBILE_PATTERN.matcher(userAgent).find();
        boolean isTablet = !isBot && !isTV && TABLET_PATTERN.matcher(userAgent).find();
        boolean isDesktop = !isBot && !isTV && !isMobile && !isTablet;

        DeviceType deviceType;
        if (isBot) {
            deviceType = DeviceType.BOT;
        } else if (isTV) {
            deviceType = DeviceType.TV;
        } else if (isTablet) {
            deviceType = DeviceType.TABLET;
        } else if (isMobile) {
            deviceType = DeviceType.MOBILE;
        } else if (isDesktop) {
            deviceType = DeviceType.DESKTOP;
        } else {
            deviceType = DeviceType.UNKNOWN;
        }

        String summary = buildSummary(browserFamily, browserMajor, osFamily, osMajor, deviceType);

        return new UaParseResult(
                browserFamily,
                browserMajor,
                browserMinor,
                browserPatch,
                osFamily,
                osMajor,
                osMinor,
                osPatch,
                osPatchMinor,
                deviceFamily,
                deviceBrand,
                deviceModel,
                deviceType,
                isMobile,
                isTablet,
                isDesktop,
                isBot,
                summary,
                userAgent.length(),
                truncated
        );
    }

    private String[] parseBrowser(String userAgent) {
        Matcher m;

        m = Pattern.compile("Edg/([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Edge", m.group(1)};

        m = Pattern.compile("EdgA/([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Edge Mobile", m.group(1)};

        m = Pattern.compile("OPR/([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Opera", m.group(1)};

        m = Pattern.compile("Opera[/ ]([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Opera", m.group(1)};

        m = Pattern.compile("CriOS/([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Chrome", m.group(1)};

        m = Pattern.compile("Chrome/([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Chrome", m.group(1)};

        m = Pattern.compile("FxiOS/([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Firefox", m.group(1)};

        m = Pattern.compile("Firefox/([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Firefox", m.group(1)};

        m = Pattern.compile("Version/([\\d.]+).*Safari").matcher(userAgent);
        if (m.find()) return new String[]{"Safari", m.group(1)};

        m = Pattern.compile("Safari/([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Safari", m.group(1)};

        m = Pattern.compile("MSIE ([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"IE", m.group(1)};

        m = Pattern.compile("Trident/.*rv:([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"IE", m.group(1)};

        return null;
    }

    private String[] parseOS(String userAgent) {
        Matcher m;

        m = Pattern.compile("Windows NT ([\\d.]+)").matcher(userAgent);
        if (m.find()) {
            String version = m.group(1);
            String osName = mapWindowsVersion(version);
            return new String[]{osName, version};
        }

        m = Pattern.compile("Windows Phone ([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Windows Phone", m.group(1)};

        m = Pattern.compile("Android ([\\d.]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Android", m.group(1)};

        m = Pattern.compile("iPhone OS ([\\d_]+)").matcher(userAgent);
        if (m.find()) return new String[]{"iOS", m.group(1)};

        m = Pattern.compile("iPad; CPU OS ([\\d_]+)").matcher(userAgent);
        if (m.find()) return new String[]{"iOS", m.group(1)};

        m = Pattern.compile("Mac OS X ([\\d_]+)").matcher(userAgent);
        if (m.find()) return new String[]{"Mac OS X", m.group(1)};

        if (userAgent.contains("Linux")) return new String[]{"Linux", null};

        if (userAgent.contains("CrOS")) return new String[]{"Chrome OS", null};

        if (userAgent.contains("Windows")) return new String[]{"Windows", null};

        if (userAgent.contains("Mac OS")) return new String[]{"Mac OS", null};

        return null;
    }

    private String mapWindowsVersion(String version) {
        if (version.startsWith("10.0")) {
            return "Windows 10/11";
        } else if (version.startsWith("6.3")) {
            return "Windows 8.1";
        } else if (version.startsWith("6.2")) {
            return "Windows 8";
        } else if (version.startsWith("6.1")) {
            return "Windows 7";
        } else if (version.startsWith("6.0")) {
            return "Windows Vista";
        } else if (version.startsWith("5.2")) {
            return "Windows Server 2003";
        } else if (version.startsWith("5.1")) {
            return "Windows XP";
        }
        return "Windows";
    }

    private String[] parseDevice(String userAgent) {
        if (userAgent.contains("iPhone")) return new String[]{"iPhone", "Apple", "iPhone"};
        if (userAgent.contains("iPad")) return new String[]{"iPad", "Apple", "iPad"};
        if (userAgent.contains("iPod")) return new String[]{"iPod", "Apple", "iPod"};
        if (userAgent.contains("Macintosh") || userAgent.contains("Mac OS X")) return new String[]{"Mac", "Apple", null};
        if (userAgent.contains("Windows")) return new String[]{"PC", null, null};
        if (userAgent.contains("Android")) return new String[]{"Android", null, null};
        if (userAgent.contains("Linux")) return new String[]{"Linux PC", null, null};
        return null;
    }

    private String buildSummary(String browser, String browserVersion, String os, String osVersion, DeviceType deviceType) {
        StringBuilder sb = new StringBuilder();

        if (!UNKNOWN.equals(browser)) {
            sb.append(browser);
            if (browserVersion != null) {
                sb.append(" ").append(browserVersion);
            }
        }

        if (!UNKNOWN.equals(os)) {
            if (sb.length() > 0) sb.append(" / ");
            sb.append(os);
            if (osVersion != null) {
                sb.append(" ").append(osVersion);
            }
        }

        if (deviceType != DeviceType.UNKNOWN && sb.length() > 0) {
            sb.append(" (").append(deviceType.name().toLowerCase()).append(")");
        }

        return sb.length() > 0 ? sb.toString() : UNKNOWN;
    }

    public static String getRuleVersion() {
        return RULE_VERSION;
    }

    public static int getMaxSingleUaLength() {
        return MAX_SINGLE_UA_LENGTH;
    }

    public static int getMaxBatchSize() {
        return MAX_BATCH_SIZE;
    }

    public static int getMaxBatchLengthProduct() {
        return MAX_BATCH_LENGTH_PRODUCT;
    }

    public static String getUnknownValue() {
        return UNKNOWN;
    }
}
