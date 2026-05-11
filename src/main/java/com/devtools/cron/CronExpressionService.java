package com.devtools.cron;

import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Service
public class CronExpressionService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_EMPTY_INPUT = "EMPTY_INPUT";
    private static final String ERROR_CODE_INVALID_FIELD_COUNT = "INVALID_FIELD_COUNT";
    private static final String ERROR_CODE_INVALID_FIELD = "INVALID_FIELD";
    private static final String ERROR_CODE_INVALID_VALUE = "INVALID_VALUE";
    private static final String ERROR_CODE_INVALID_TIMEZONE = "INVALID_TIMEZONE";
    private static final String ERROR_CODE_UNSUPPORTED_LANGUAGE = "UNSUPPORTED_LANGUAGE";

    private static final int FIVE_FIELD_MINUTES = 0;
    private static final int FIVE_FIELD_HOURS = 1;
    private static final int FIVE_FIELD_DAY_OF_MONTH = 2;
    private static final int FIVE_FIELD_MONTH = 3;
    private static final int FIVE_FIELD_DAY_OF_WEEK = 4;

    private static final int SIX_FIELD_SECONDS = 0;
    private static final int SIX_FIELD_MINUTES = 1;
    private static final int SIX_FIELD_HOURS = 2;
    private static final int SIX_FIELD_DAY_OF_MONTH = 3;
    private static final int SIX_FIELD_MONTH = 4;
    private static final int SIX_FIELD_DAY_OF_WEEK = 5;

    private static final String[] MONTH_NAMES_ZH = {"", "一月", "二月", "三月", "四月", "五月", "六月",
            "七月", "八月", "九月", "十月", "十一月", "十二月"};
    private static final String[] WEEKDAY_NAMES_ZH = {"周日", "周一", "周二", "周三", "周四", "周五", "周六", "周日"};
    private static final String[] WEEKDAY_NAMES_EN = {"Sunday", "Monday", "Tuesday", "Wednesday",
            "Thursday", "Friday", "Saturday", "Sunday"};

    private static final int MAX_NEXT_TRIGGER_COUNT = 10;
    private static final int DEFAULT_NEXT_TRIGGER_COUNT = 5;
    private static final int MAX_ITERATION_LIMIT = 10000;

    public CronExplainResult explain(CronExplainRequest request) {
        if (request == null) {
            throw new CronException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.expression() == null) {
            throw new CronException(ERROR_CODE_NULL_INPUT, "Expression cannot be null");
        }
        if (request.expression().isBlank()) {
            throw new CronException(ERROR_CODE_EMPTY_INPUT, "Expression cannot be blank");
        }

        String language = request.language();
        if (language != null && !language.isBlank() &&
                !language.equalsIgnoreCase(CronExplainRequest.LANGUAGE_ZH) &&
                !language.equalsIgnoreCase(CronExplainRequest.LANGUAGE_EN)) {
            throw new CronException(ERROR_CODE_UNSUPPORTED_LANGUAGE,
                    "Unsupported language: " + language + ". Supported: ZH, EN");
        }

        boolean isZh = language == null || language.isBlank() || language.equalsIgnoreCase(CronExplainRequest.LANGUAGE_ZH);

        String trimmed = request.expression().trim();
        String[] fields = trimmed.split("\\s+");

        if (fields.length != 5 && fields.length != 6) {
            throw new CronException(ERROR_CODE_INVALID_FIELD_COUNT,
                    "Invalid field count: " + fields.length + ". Must be 5 (minute hour day month weekday) or 6 (second minute hour day month weekday)");
        }

        int fieldCount = fields.length;
        boolean hasSeconds = fieldCount == 6;

        validateFields(fields, fieldCount);

        String secondsDesc = hasSeconds ? describeField(fields[SIX_FIELD_SECONDS], "秒", "second", isZh, 0, 59) : "未指定";
        String minutesDesc = describeField(fields[hasSeconds ? SIX_FIELD_MINUTES : FIVE_FIELD_MINUTES],
                "分", "minute", isZh, 0, 59);
        String hoursDesc = describeField(fields[hasSeconds ? SIX_FIELD_HOURS : FIVE_FIELD_HOURS],
                "时", "hour", isZh, 0, 23);
        String dayOfMonthDesc = describeDayOfMonth(fields[hasSeconds ? SIX_FIELD_DAY_OF_MONTH : FIVE_FIELD_DAY_OF_MONTH], isZh);
        String monthDesc = describeMonth(fields[hasSeconds ? SIX_FIELD_MONTH : FIVE_FIELD_MONTH], isZh);
        String dayOfWeekDesc = describeDayOfWeek(fields[hasSeconds ? SIX_FIELD_DAY_OF_WEEK : FIVE_FIELD_DAY_OF_WEEK], isZh);

        String description = buildDescription(secondsDesc, minutesDesc, hoursDesc, dayOfMonthDesc, monthDesc,
                dayOfWeekDesc, hasSeconds, isZh);

        List<String> nextTriggers = null;
        if (Boolean.TRUE.equals(request.includeNextTriggers())) {
            nextTriggers = generateNextTriggers(fields, fieldCount, request);
        }

        return new CronExplainResult(
                request.expression(),
                fieldCount,
                description,
                secondsDesc,
                minutesDesc,
                hoursDesc,
                dayOfMonthDesc,
                monthDesc,
                dayOfWeekDesc,
                nextTriggers
        );
    }

    private void validateFields(String[] fields, int fieldCount) {
        if (fieldCount == 5) {
            validateField(fields[FIVE_FIELD_MINUTES], 0, 59);
            validateField(fields[FIVE_FIELD_HOURS], 0, 23);
            validateField(fields[FIVE_FIELD_DAY_OF_MONTH], 1, 31);
            validateField(fields[FIVE_FIELD_MONTH], 1, 12);
            validateField(fields[FIVE_FIELD_DAY_OF_WEEK], 0, 7);
        } else {
            validateField(fields[SIX_FIELD_SECONDS], 0, 59);
            validateField(fields[SIX_FIELD_MINUTES], 0, 59);
            validateField(fields[SIX_FIELD_HOURS], 0, 23);
            validateField(fields[SIX_FIELD_DAY_OF_MONTH], 1, 31);
            validateField(fields[SIX_FIELD_MONTH], 1, 12);
            validateField(fields[SIX_FIELD_DAY_OF_WEEK], 0, 7);
        }
    }

    private void validateField(String field, int min, int max) {
        if (field == null || field.isBlank()) {
            throw new CronException(ERROR_CODE_INVALID_FIELD, "Field cannot be blank");
        }
        for (String part : field.split(",")) {
            validatePart(part, min, max);
        }
    }

    private void validatePart(String part, int min, int max) {
        try {
            if (part.equals("*") || part.equals("?")) {
                return;
            }

            if (part.contains("/")) {
                String[] stepParts = part.split("/");
                if (stepParts.length != 2) {
                    throw new CronException(ERROR_CODE_INVALID_VALUE, "Invalid step format: " + part);
                }
                String base = stepParts[0];
                int step = Integer.parseInt(stepParts[1]);
                if (step <= 0) {
                    throw new CronException(ERROR_CODE_INVALID_VALUE, "Step must be positive: " + part);
                }
                if (!base.equals("*")) {
                    if (base.contains("-")) {
                        String[] rangeParts = base.split("-");
                        int start = parseValue(rangeParts[0]);
                        int end = parseValue(rangeParts[1]);
                        validateRange(start, end, min, max, part);
                    } else {
                        int val = parseValue(base);
                        validateValue(val, min, max, part);
                    }
                }
                return;
            }

            if (part.contains("-")) {
                String[] rangeParts = part.split("-");
                if (rangeParts.length != 2) {
                    throw new CronException(ERROR_CODE_INVALID_VALUE, "Invalid range format: " + part);
                }
                int start = parseValue(rangeParts[0]);
                int end = parseValue(rangeParts[1]);
                validateRange(start, end, min, max, part);
                return;
            }

            int val = parseValue(part);
            validateValue(val, min, max, part);
        } catch (NumberFormatException e) {
            throw new CronException(ERROR_CODE_INVALID_VALUE, "Invalid numeric value: " + part, e);
        }
    }

    private int parseValue(String value) {
        return Integer.parseInt(value.trim());
    }

    private void validateValue(int val, int min, int max, String context) {
        if (val < min || val > max) {
            throw new CronException(ERROR_CODE_INVALID_VALUE,
                    "Value " + val + " out of range [" + min + ", " + max + "]: " + context);
        }
    }

    private void validateRange(int start, int end, int min, int max, String context) {
        validateValue(start, min, max, context);
        validateValue(end, min, max, context);
        if (start > end) {
            throw new CronException(ERROR_CODE_INVALID_VALUE,
                    "Start must be <= end in range: " + context);
        }
    }

    private String describeField(String field, String unitZh, String unitEn, boolean isZh, int min, int max) {
        boolean expandSteps = false;
        return describeFieldWithSteps(field, unitZh, unitEn, isZh, min, max, expandSteps);
    }

    private String describeFieldWithSteps(String field, String unitZh, String unitEn, boolean isZh, int min, int max, boolean expandSteps) {
        if (field.equals("*")) {
            return isZh ? "每" + unitZh : "every " + unitEn;
        }
        if (field.equals("?")) {
            return isZh ? "不指定" : "not specified";
        }

        List<String> parts = new ArrayList<>();
        for (String part : field.split(",")) {
            parts.add(describePart(part, unitZh, unitEn, isZh, max, expandSteps));
        }

        if (parts.size() == 1) {
            return parts.get(0);
        }

        String joinZh = "、";
        String joinEn = ", ";
        String joined = String.join(isZh ? joinZh : joinEn, parts);

        if (isZh) {
            return joined;
        } else {
            return joined;
        }
    }

    private String describePart(String part, String unitZh, String unitEn, boolean isZh, int max, boolean expandSteps) {
        if (part.equals("*")) {
            return isZh ? "每" + unitZh : "every " + unitEn;
        }

        if (part.contains("/")) {
            String[] stepParts = part.split("/");
            String base = stepParts[0];
            int step = Integer.parseInt(stepParts[1]);

            if (base.equals("*")) {
                if (isZh) {
                    return "每隔 " + step + unitZh;
                } else {
                    return "every " + step + " " + unitEn + "s";
                }
            }

            if (expandSteps) {
                if (base.contains("-")) {
                    String[] range = base.split("-");
                    int start = Integer.parseInt(range[0]);
                    int end = Integer.parseInt(range[1]);
                    List<String> values = new ArrayList<>();
                    for (int i = start; i <= end; i += step) {
                        values.add(String.valueOf(i));
                    }
                    String join = isZh ? "、" : ", ";
                    return String.join(join, values);
                } else {
                    int start = Integer.parseInt(base);
                    List<String> values = new ArrayList<>();
                    for (int i = start; i <= max; i += step) {
                        values.add(String.valueOf(i));
                    }
                    String join = isZh ? "、" : ", ";
                    return String.join(join, values);
                }
            }

            if (base.contains("-")) {
                String[] range = base.split("-");
                if (isZh) {
                    return range[0] + "-" + range[1] + " 每隔 " + step + unitZh;
                } else {
                    return range[0] + "-" + range[1] + " every " + step + " " + unitEn + "s";
                }
            }

            if (isZh) {
                return "从 " + base + " 开始每隔 " + step + unitZh;
            } else {
                return "starting at " + base + " every " + step + " " + unitEn + "s";
            }
        }

        if (part.contains("-")) {
            String[] range = part.split("-");
            if (isZh) {
                return range[0] + " 到 " + range[1] + unitZh;
            } else {
                return range[0] + " to " + range[1] + " " + unitEn + "s";
            }
        }

        if (isZh) {
            return part + unitZh;
        } else {
            return part;
        }
    }

    private String describeDayOfMonth(String field, boolean isZh) {
        if (field.equals("?")) {
            return isZh ? "不指定日期" : "not specified";
        }
        return describeField(field, "日", "day", isZh, 1, 31);
    }

    private String describeMonth(String field, boolean isZh) {
        if (field.equals("*")) {
            return isZh ? "每月" : "every month";
        }

        List<String> parts = new ArrayList<>();
        for (String part : field.split(",")) {
            parts.add(describeMonthPart(part, isZh));
        }

        if (parts.size() == 1) {
            return parts.get(0);
        }

        String join = isZh ? "、" : ", ";
        return String.join(join, parts);
    }

    private String describeMonthPart(String part, boolean isZh) {
        if (part.equals("*")) {
            return isZh ? "每月" : "every month";
        }

        if (part.contains("/")) {
            String[] stepParts = part.split("/");
            String base = stepParts[0];
            int step = Integer.parseInt(stepParts[1]);

            if (base.equals("*")) {
                if (isZh) {
                    return "每隔 " + step + " 个月";
                } else {
                    return "every " + step + " months";
                }
            }
            return part;
        }

        if (part.contains("-")) {
            String[] range = part.split("-");
            int start = Integer.parseInt(range[0]);
            int end = Integer.parseInt(range[1]);

            if (isZh) {
                return MONTH_NAMES_ZH[start] + "到" + MONTH_NAMES_ZH[end];
            } else {
                return java.time.Month.of(start).name().toLowerCase() + " to " +
                        java.time.Month.of(end).name().toLowerCase();
            }
        }

        int month = Integer.parseInt(part);
        if (isZh) {
            return MONTH_NAMES_ZH[month];
        } else {
            return java.time.Month.of(month).name().toLowerCase();
        }
    }

    private String describeDayOfWeek(String field, boolean isZh) {
        if (field.equals("?")) {
            return isZh ? "不指定星期" : "not specified";
        }
        if (field.equals("*")) {
            return isZh ? "每天" : "every day";
        }

        List<String> parts = new ArrayList<>();
        for (String part : field.split(",")) {
            parts.add(describeDayOfWeekPart(part, isZh));
        }

        if (parts.size() == 1) {
            return parts.get(0);
        }

        String join = isZh ? "、" : ", ";
        return String.join(join, parts);
    }

    private String describeDayOfWeekPart(String part, boolean isZh) {
        if (part.equals("*")) {
            return isZh ? "每天" : "every day";
        }
        if (part.equals("?")) {
            return isZh ? "不指定" : "not specified";
        }

        if (part.contains("-")) {
            String[] range = part.split("-");
            int start = normalizeWeekday(Integer.parseInt(range[0]));
            int end = normalizeWeekday(Integer.parseInt(range[1]));

            if (isZh) {
                return WEEKDAY_NAMES_ZH[start] + "到" + WEEKDAY_NAMES_ZH[end];
            } else {
                return WEEKDAY_NAMES_EN[start] + " to " + WEEKDAY_NAMES_EN[end];
            }
        }

        int weekday = normalizeWeekday(Integer.parseInt(part));
        return isZh ? WEEKDAY_NAMES_ZH[weekday] : WEEKDAY_NAMES_EN[weekday];
    }

    private int normalizeWeekday(int day) {
        if (day == 0) return 0;
        if (day == 7) return 0;
        if (day >= 1 && day <= 6) return day;
        return day;
    }

    private String buildDescription(String secondsDesc, String minutesDesc, String hoursDesc,
                                    String dayOfMonthDesc, String monthDesc, String dayOfWeekDesc,
                                    boolean hasSeconds, boolean isZh) {
        if (isZh) {
            StringBuilder sb = new StringBuilder();
            if (hasSeconds) {
                sb.append("每秒：").append(secondsDesc).append("；");
            }
            sb.append("每分钟：").append(minutesDesc).append("；");
            sb.append("每小时：").append(hoursDesc).append("；");
            sb.append("日期：").append(dayOfMonthDesc).append("；");
            sb.append("月份：").append(monthDesc).append("；");
            sb.append("星期：").append(dayOfWeekDesc);
            return sb.toString();
        } else {
            StringBuilder sb = new StringBuilder();
            if (hasSeconds) {
                sb.append("Seconds: ").append(secondsDesc).append("; ");
            }
            sb.append("Minutes: ").append(minutesDesc).append("; ");
            sb.append("Hours: ").append(hoursDesc).append("; ");
            sb.append("Day of month: ").append(dayOfMonthDesc).append("; ");
            sb.append("Month: ").append(monthDesc).append("; ");
            sb.append("Day of week: ").append(dayOfWeekDesc);
            return sb.toString();
        }
    }

    private List<String> generateNextTriggers(String[] fields, int fieldCount, CronExplainRequest request) {
        ZoneId zoneId = resolveTimezone(request.timezoneId());
        ZonedDateTime now = ZonedDateTime.now(zoneId);

        int count = DEFAULT_NEXT_TRIGGER_COUNT;
        if (request.nextTriggerCount() != null) {
            count = request.nextTriggerCount();
            if (count < 1) {
                count = 1;
            } else if (count > MAX_NEXT_TRIGGER_COUNT) {
                count = MAX_NEXT_TRIGGER_COUNT;
            }
        }

        List<ZonedDateTime> triggers = new ArrayList<>();
        ZonedDateTime current = now.plusSeconds(1);

        int iterations = 0;
        while (triggers.size() < count && iterations < MAX_ITERATION_LIMIT) {
            ZonedDateTime next = findNextTrigger(fields, fieldCount, current);
            if (next == null) {
                break;
            }
            triggers.add(next);
            current = next.plusSeconds(1);
            iterations++;
        }

        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
        List<String> result = new ArrayList<>();
        for (ZonedDateTime dt : triggers) {
            result.add(dt.format(formatter));
        }
        return result;
    }

    private ZonedDateTime findNextTrigger(String[] fields, int fieldCount, ZonedDateTime start) {
        boolean hasSeconds = fieldCount == 6;

        ZonedDateTime current = start;
        int maxIterations = 366 * 24 * 60;

        for (int i = 0; i < maxIterations; i++) {
            if (matches(current, fields, fieldCount)) {
                return current;
            }
            if (hasSeconds) {
                current = current.plusSeconds(1);
            } else {
                current = current.plusMinutes(1);
            }
        }
        return null;
    }

    private boolean matches(ZonedDateTime dt, String[] fields, int fieldCount) {
        boolean hasSeconds = fieldCount == 6;

        if (hasSeconds) {
            if (!matchesField(dt.getSecond(), fields[SIX_FIELD_SECONDS], 0, 59)) return false;
            if (!matchesField(dt.getMinute(), fields[SIX_FIELD_MINUTES], 0, 59)) return false;
            if (!matchesField(dt.getHour(), fields[SIX_FIELD_HOURS], 0, 23)) return false;
            if (!matchesDayOfMonth(dt.getDayOfMonth(), fields[SIX_FIELD_DAY_OF_MONTH])) return false;
            if (!matchesField(dt.getMonthValue(), fields[SIX_FIELD_MONTH], 1, 12)) return false;
            if (!matchesDayOfWeek(dt.getDayOfWeek(), fields[SIX_FIELD_DAY_OF_WEEK])) return false;
        } else {
            if (!matchesField(dt.getMinute(), fields[FIVE_FIELD_MINUTES], 0, 59)) return false;
            if (!matchesField(dt.getHour(), fields[FIVE_FIELD_HOURS], 0, 23)) return false;
            if (!matchesDayOfMonth(dt.getDayOfMonth(), fields[FIVE_FIELD_DAY_OF_MONTH])) return false;
            if (!matchesField(dt.getMonthValue(), fields[FIVE_FIELD_MONTH], 1, 12)) return false;
            if (!matchesDayOfWeek(dt.getDayOfWeek(), fields[FIVE_FIELD_DAY_OF_WEEK])) return false;
        }

        return true;
    }

    private boolean matchesField(int value, String field, int min, int max) {
        if (field.equals("*") || field.equals("?")) {
            return true;
        }

        for (String part : field.split(",")) {
            if (matchesPart(value, part, min, max)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesPart(int value, String part, int min, int max) {
        if (part.equals("*")) {
            return true;
        }

        if (part.contains("/")) {
            String[] stepParts = part.split("/");
            String base = stepParts[0];
            int step = Integer.parseInt(stepParts[1]);

            int start;
            int end;

            if (base.equals("*")) {
                start = min;
                end = max;
            } else if (base.contains("-")) {
                String[] range = base.split("-");
                start = Integer.parseInt(range[0]);
                end = Integer.parseInt(range[1]);
            } else {
                start = Integer.parseInt(base);
                end = max;
            }

            if (value < start || value > end) {
                return false;
            }
            return (value - start) % step == 0;
        }

        if (part.contains("-")) {
            String[] range = part.split("-");
            int start = Integer.parseInt(range[0]);
            int end = Integer.parseInt(range[1]);
            return value >= start && value <= end;
        }

        return value == Integer.parseInt(part);
    }

    private boolean matchesDayOfMonth(int day, String field) {
        if (field.equals("?") || field.equals("*")) {
            return true;
        }
        return matchesField(day, field, 1, 31);
    }

    private boolean matchesDayOfWeek(DayOfWeek dayOfWeek, String field) {
        if (field.equals("?") || field.equals("*")) {
            return true;
        }

        int value = dayOfWeek.getValue();
        int cronValue = (value == 7) ? 0 : value;

        for (String part : field.split(",")) {
            if (matchesDayOfWeekPart(cronValue, part)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesDayOfWeekPart(int value, String part) {
        if (part.equals("*")) {
            return true;
        }

        if (part.contains("/")) {
            String[] stepParts = part.split("/");
            String base = stepParts[0];
            int step = Integer.parseInt(stepParts[1]);

            int start;
            int end;

            if (base.equals("*")) {
                start = 0;
                end = 6;
            } else if (base.contains("-")) {
                String[] range = base.split("-");
                start = normalizeWeekday(Integer.parseInt(range[0]));
                end = normalizeWeekday(Integer.parseInt(range[1]));
            } else {
                start = normalizeWeekday(Integer.parseInt(base));
                end = 6;
            }

            if (value < start || value > end) {
                return false;
            }
            return (value - start) % step == 0;
        }

        if (part.contains("-")) {
            String[] range = part.split("-");
            int start = normalizeWeekday(Integer.parseInt(range[0]));
            int end = normalizeWeekday(Integer.parseInt(range[1]));
            return value >= start && value <= end;
        }

        int target = normalizeWeekday(Integer.parseInt(part));
        return value == target;
    }

    private ZoneId resolveTimezone(String timezoneId) {
        if (timezoneId == null || timezoneId.isBlank()) {
            return ZoneId.systemDefault();
        }
        try {
            return ZoneId.of(timezoneId);
        } catch (Exception e) {
            throw new CronException(ERROR_CODE_INVALID_TIMEZONE, "Invalid timezone: " + timezoneId, e);
        }
    }
}
