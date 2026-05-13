package com.devtools.schedidem;

import com.devtools.schedidem.clock.ClockProvider;
import com.devtools.schedidem.lease.InMemoryLeaseStore;
import com.devtools.schedidem.lease.LeaseStore;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

@Service
public class SchedIdemService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_TRIGGER_KEY_TOO_LONG = "TRIGGER_KEY_TOO_LONG";
    private static final String ERROR_CODE_SALT_TOO_LONG = "SALT_TOO_LONG";
    private static final String ERROR_CODE_SCHEDULE_TOO_LONG = "SCHEDULE_TOO_LONG";
    private static final String ERROR_CODE_INVALID_WINDOW = "INVALID_WINDOW";
    private static final String ERROR_CODE_INVALID_TOLERANCE = "INVALID_TOLERANCE";
    private static final String ERROR_CODE_INVALID_FIELD_COUNT = "INVALID_FIELD_COUNT";
    private static final String ERROR_CODE_INVALID_FIELD = "INVALID_FIELD";
    private static final String ERROR_CODE_INVALID_VALUE = "INVALID_VALUE";
    private static final String ERROR_CODE_INVALID_TIMEZONE = "INVALID_TIMEZONE";
    private static final String ERROR_CODE_WINDOW_CONFLICT = "WINDOW_CONFLICT";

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

    private final LeaseStore leaseStore;
    private final ClockProvider clockProvider;
    private final String instanceId;

    public SchedIdemService() {
        this(new InMemoryLeaseStore(), ClockProvider.systemDefault(), UUID.randomUUID().toString());
    }

    public SchedIdemService(LeaseStore leaseStore, ClockProvider clockProvider, String instanceId) {
        this.leaseStore = leaseStore;
        this.clockProvider = clockProvider;
        this.instanceId = instanceId;
    }

    public LeaseStore getLeaseStore() {
        return leaseStore;
    }

    public ClockProvider getClockProvider() {
        return clockProvider;
    }

    public String getInstanceId() {
        return instanceId;
    }

    /**
     * 评估定时触发的幂等性与触发状态。
     * 时钟 skew 假设：各实例时钟偏差不超过 missToleranceSeconds 的配置值；
     *   若 skew > 配置，可能导致同一窗口内的重复触发或错误的错过检测。
     * 互斥租约时长：由 windowSeconds 控制，建议设置为单次业务耗时上界 + 时钟 skew 余量。
     * 最坏情况判定次数：历史记录条数上限 (MAX_HISTORY_RECORDS=100) 次循环比较，
     *   加上 cron 表达式匹配的迭代（最多 366*24*60 次）。
     * 线程安全：使用 ConcurrentHashMap + AtomicReference 保证租约存储的线程安全；
     *   计划配置为只读快照，线程安全。
     * 夏令时/时区契约：使用传入的 timezoneId 或系统默认时区快照；
     *   cron 表达式在该时区下解析，结果与 DOC 对齐。
     */
    public SchedIdemResult evaluate(SchedIdemRequest request) {
        validateRequest(request);

        String triggerKey = request.triggerKey();
        String scheduleExpression = request.scheduleExpression();
        String expressionVersion = request.expressionVersion() == null ? "default" : request.expressionVersion();
        String idemSalt = request.idemSalt() == null ? "" : request.idemSalt();
        int windowSeconds = request.getWindowSecondsOrDefault();
        int missToleranceSeconds = request.getMissToleranceSecondsOrDefault();

        ZoneId zoneId = resolveTimezone(request.timezoneId());
        Instant now = clockProvider.now();
        ZonedDateTime nowZoned = ZonedDateTime.ofInstant(now, zoneId);

        String[] fields = parseAndValidateCron(scheduleExpression);
        int fieldCount = fields.length;
        boolean hasSeconds = fieldCount == 6;

        String logicalKey = buildLogicalKey(triggerKey, expressionVersion, idemSalt);

        ZonedDateTime targetFireTime = findTargetFireTime(fields, fieldCount, nowZoned, hasSeconds);

        Instant windowStart = targetFireTime.toInstant();
        Instant windowEnd = windowStart.plusSeconds(windowSeconds);
        Instant missCutoff = windowEnd.plusSeconds(missToleranceSeconds);

        InMemoryLeaseStore inMemoryStore = null;
        if (leaseStore instanceof InMemoryLeaseStore store) {
            inMemoryStore = store;
        }

        List<LeaseStore.LeaseEntry> historyEntries = Collections.emptyList();
        if (inMemoryStore != null) {
            historyEntries = inMemoryStore.getHistory(logicalKey);
        }

        boolean isMissed = now.isAfter(missCutoff);
        if (isMissed) {
            return buildMissedResult(request, expressionVersion, idemSalt, now, targetFireTime.toInstant(),
                    windowStart, windowEnd, historyEntries);
        }

        if (now.isBefore(windowStart)) {
            return buildNotYetResult(request, expressionVersion, idemSalt, now, targetFireTime.toInstant(),
                    windowStart, windowEnd, historyEntries);
        }

        LeaseStore.LeaseEntry existing = leaseStore.query(logicalKey, now).orElse(null);
        if (existing != null) {
            if (existing.instanceId().equals(instanceId)) {
                return buildDuplicateResult(request, expressionVersion, idemSalt, now, targetFireTime.toInstant(),
                        windowStart, windowEnd, historyEntries, existing);
            } else {
                return buildConflictResult(request, expressionVersion, idemSalt, now, targetFireTime.toInstant(),
                        windowStart, windowEnd, historyEntries, existing);
            }
        }

        java.util.Optional<LeaseStore.LeaseEntry> acquired;

        if (inMemoryStore != null) {
            acquired = inMemoryStore.tryAcquireWithTarget(
                    logicalKey, now, windowSeconds, instanceId,
                    targetFireTime.toInstant(), idemSalt, expressionVersion
            );
        } else {
            acquired = leaseStore.tryAcquire(logicalKey, now, windowSeconds, instanceId);
        }

        if (acquired.isPresent()) {
            List<LeaseStore.LeaseEntry> updatedHistory = historyEntries;
            if (inMemoryStore != null) {
                updatedHistory = inMemoryStore.getHistory(logicalKey);
            }
            return buildSuccessResult(request, expressionVersion, idemSalt, now, targetFireTime.toInstant(),
                    windowStart, windowEnd, updatedHistory);
        }

        LeaseStore.LeaseEntry current = leaseStore.query(logicalKey, now).orElse(null);
        if (current != null && !current.instanceId().equals(instanceId)) {
            return buildConflictResult(request, expressionVersion, idemSalt, now, targetFireTime.toInstant(),
                    windowStart, windowEnd, historyEntries, current);
        }

        return buildSuccessResult(request, expressionVersion, idemSalt, now, targetFireTime.toInstant(),
                windowStart, windowEnd, historyEntries);
    }

    private void validateRequest(SchedIdemRequest request) {
        if (request == null) {
            throw new SchedIdemException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }
        if (request.triggerKey() == null || request.triggerKey().isBlank()) {
            throw new SchedIdemException(ERROR_CODE_NULL_INPUT, "triggerKey cannot be null or blank");
        }
        if (request.triggerKey().length() > SchedIdemConfig.MAX_TRIGGER_KEY_LENGTH) {
            throw new SchedIdemException(ERROR_CODE_TRIGGER_KEY_TOO_LONG,
                    "triggerKey exceeds maximum length: " + SchedIdemConfig.MAX_TRIGGER_KEY_LENGTH);
        }
        if (request.idemSalt() != null && request.idemSalt().length() > SchedIdemConfig.MAX_IDEM_SALT_LENGTH) {
            throw new SchedIdemException(ERROR_CODE_SALT_TOO_LONG,
                    "idemSalt exceeds maximum length: " + SchedIdemConfig.MAX_IDEM_SALT_LENGTH);
        }
        if (request.scheduleExpression() == null || request.scheduleExpression().isBlank()) {
            throw new SchedIdemException(ERROR_CODE_NULL_INPUT, "scheduleExpression cannot be null or blank");
        }
        if (request.scheduleExpression().length() > SchedIdemConfig.MAX_SCHEDULE_EXPRESSION_LENGTH) {
            throw new SchedIdemException(ERROR_CODE_SCHEDULE_TOO_LONG,
                    "scheduleExpression exceeds maximum length: " + SchedIdemConfig.MAX_SCHEDULE_EXPRESSION_LENGTH);
        }

        int windowSeconds = request.getWindowSecondsOrDefault();
        if (windowSeconds < SchedIdemConfig.MIN_WINDOW_SECONDS || windowSeconds > SchedIdemConfig.MAX_WINDOW_SECONDS) {
            throw new SchedIdemException(ERROR_CODE_INVALID_WINDOW,
                    "windowSeconds must be between " + SchedIdemConfig.MIN_WINDOW_SECONDS + " and " + SchedIdemConfig.MAX_WINDOW_SECONDS);
        }

        int missTolerance = request.getMissToleranceSecondsOrDefault();
        if (missTolerance < SchedIdemConfig.MIN_MISS_TOLERANCE_SECONDS || missTolerance > SchedIdemConfig.MAX_MISS_TOLERANCE_SECONDS) {
            throw new SchedIdemException(ERROR_CODE_INVALID_TOLERANCE,
                    "missToleranceSeconds must be between " + SchedIdemConfig.MIN_MISS_TOLERANCE_SECONDS + " and " + SchedIdemConfig.MAX_MISS_TOLERANCE_SECONDS);
        }

        if (windowSeconds + missTolerance > SchedIdemConfig.MAX_WINDOW_SECONDS) {
            throw new SchedIdemException(ERROR_CODE_WINDOW_CONFLICT,
                    "windowSeconds + missToleranceSeconds exceeds maximum: " + SchedIdemConfig.MAX_WINDOW_SECONDS);
        }
    }

    private ZoneId resolveTimezone(String timezoneId) {
        if (timezoneId == null || timezoneId.isBlank()) {
            return clockProvider.zone();
        }
        try {
            return ZoneId.of(timezoneId);
        } catch (Exception e) {
            throw new SchedIdemException(ERROR_CODE_INVALID_TIMEZONE, "Invalid timezone: " + timezoneId, e);
        }
    }

    private String[] parseAndValidateCron(String expression) {
        String trimmed = expression.trim();
        String[] fields = trimmed.split("\\s+");

        if (fields.length != 5 && fields.length != 6) {
            throw new SchedIdemException(ERROR_CODE_INVALID_FIELD_COUNT,
                    "Invalid field count: " + fields.length + ". Must be 5 or 6 fields");
        }

        validateCronFields(fields, fields.length);
        return fields;
    }

    private void validateCronFields(String[] fields, int fieldCount) {
        if (fieldCount == 5) {
            validateCronField(fields[FIVE_FIELD_MINUTES], 0, 59);
            validateCronField(fields[FIVE_FIELD_HOURS], 0, 23);
            validateCronField(fields[FIVE_FIELD_DAY_OF_MONTH], 1, 31);
            validateCronField(fields[FIVE_FIELD_MONTH], 1, 12);
            validateCronField(fields[FIVE_FIELD_DAY_OF_WEEK], 0, 7);
        } else {
            validateCronField(fields[SIX_FIELD_SECONDS], 0, 59);
            validateCronField(fields[SIX_FIELD_MINUTES], 0, 59);
            validateCronField(fields[SIX_FIELD_HOURS], 0, 23);
            validateCronField(fields[SIX_FIELD_DAY_OF_MONTH], 1, 31);
            validateCronField(fields[SIX_FIELD_MONTH], 1, 12);
            validateCronField(fields[SIX_FIELD_DAY_OF_WEEK], 0, 7);
        }
    }

    private void validateCronField(String field, int min, int max) {
        if (field == null || field.isBlank()) {
            throw new SchedIdemException(ERROR_CODE_INVALID_FIELD, "Field cannot be blank");
        }
        for (String part : field.split(",")) {
            validateCronPart(part, min, max);
        }
    }

    private void validateCronPart(String part, int min, int max) {
        try {
            if (part.equals("*") || part.equals("?")) {
                return;
            }

            if (part.contains("/")) {
                String[] stepParts = part.split("/");
                if (stepParts.length != 2) {
                    throw new SchedIdemException(ERROR_CODE_INVALID_VALUE, "Invalid step format: " + part);
                }
                String base = stepParts[0];
                int step = Integer.parseInt(stepParts[1]);
                if (step <= 0) {
                    throw new SchedIdemException(ERROR_CODE_INVALID_VALUE, "Step must be positive: " + part);
                }
                if (!base.equals("*")) {
                    if (base.contains("-")) {
                        String[] rangeParts = base.split("-");
                        int start = Integer.parseInt(rangeParts[0]);
                        int end = Integer.parseInt(rangeParts[1]);
                        validateCronRange(start, end, min, max, part);
                    } else {
                        int val = Integer.parseInt(base);
                        validateCronValue(val, min, max, part);
                    }
                }
                return;
            }

            if (part.contains("-")) {
                String[] rangeParts = part.split("-");
                if (rangeParts.length != 2) {
                    throw new SchedIdemException(ERROR_CODE_INVALID_VALUE, "Invalid range format: " + part);
                }
                int start = Integer.parseInt(rangeParts[0]);
                int end = Integer.parseInt(rangeParts[1]);
                validateCronRange(start, end, min, max, part);
                return;
            }

            int val = Integer.parseInt(part);
            validateCronValue(val, min, max, part);
        } catch (NumberFormatException e) {
            throw new SchedIdemException(ERROR_CODE_INVALID_VALUE, "Invalid numeric value: " + part, e);
        }
    }

    private void validateCronValue(int val, int min, int max, String context) {
        if (val < min || val > max) {
            throw new SchedIdemException(ERROR_CODE_INVALID_VALUE,
                    "Value " + val + " out of range [" + min + ", " + max + "]: " + context);
        }
    }

    private void validateCronRange(int start, int end, int min, int max, String context) {
        validateCronValue(start, min, max, context);
        validateCronValue(end, min, max, context);
        if (start > end) {
            throw new SchedIdemException(ERROR_CODE_INVALID_VALUE,
                    "Start must be <= end in range: " + context);
        }
    }

    private String buildLogicalKey(String triggerKey, String expressionVersion, String idemSalt) {
        return triggerKey + ":" + expressionVersion + ":" + idemSalt;
    }

    /**
     * 查找目标触发时间。
     * 规则：
     * 1. 对于 5 字段 cron（无秒），先把秒归零，按分钟边界计算
     * 2. 如果 now 正好匹配 cron 表达式，返回 now
     * 3. 否则，同时往前和往后查找，返回「最近的」匹配时间
     * 4. 如果距离相等，返回「过去的」匹配时间（用于错过检测）
     * 时钟 skew 假设：使用传入的 now 时间，不假设各实例时钟同步。
     * 互斥租约时长：无，纯计算。
     * 最坏情况判定次数：最多 MAX_ITERATIONS 次迭代。
     * 线程安全：纯函数计算，无共享状态。
     * 夏令时/时区契约：使用传入的 zoneId，结果与 DOC 对齐。
     */
    private ZonedDateTime findTargetFireTime(String[] fields, int fieldCount, ZonedDateTime now, boolean hasSeconds) {
        ZonedDateTime searchTime = now;
        if (!hasSeconds) {
            searchTime = now.withSecond(0).withNano(0);
        }

        if (matchesCron(searchTime, fields, fieldCount)) {
            return searchTime;
        }

        int maxIterations = SchedIdemConfig.MAX_ITERATIONS;
        ZonedDateTime backwards = searchTime;
        ZonedDateTime forwards = searchTime;
        ZonedDateTime foundBackwards = null;
        ZonedDateTime foundForwards = null;

        for (int i = 0; i < maxIterations; i++) {
            if (hasSeconds) {
                backwards = backwards.minusSeconds(1);
                forwards = forwards.plusSeconds(1);
            } else {
                backwards = backwards.minusMinutes(1);
                forwards = forwards.plusMinutes(1);
            }

            if (foundBackwards == null && matchesCron(backwards, fields, fieldCount)) {
                foundBackwards = backwards;
            }

            if (foundForwards == null && matchesCron(forwards, fields, fieldCount)) {
                foundForwards = forwards;
            }

            if (foundBackwards != null && foundForwards != null) {
                break;
            }
        }

        if (foundBackwards != null && foundForwards != null) {
            java.time.Duration backDiff = java.time.Duration.between(foundBackwards, searchTime);
            java.time.Duration forwardDiff = java.time.Duration.between(searchTime, foundForwards);

            if (backDiff.compareTo(forwardDiff) <= 0) {
                return foundBackwards;
            } else {
                return foundForwards;
            }
        }

        if (foundBackwards != null) {
            return foundBackwards;
        }

        if (foundForwards != null) {
            return foundForwards;
        }

        return searchTime;
    }

    private boolean matchesCron(ZonedDateTime dt, String[] fields, int fieldCount) {
        boolean hasSeconds = fieldCount == 6;

        if (hasSeconds) {
            if (!matchesCronField(dt.getSecond(), fields[SIX_FIELD_SECONDS], 0, 59)) return false;
            if (!matchesCronField(dt.getMinute(), fields[SIX_FIELD_MINUTES], 0, 59)) return false;
            if (!matchesCronField(dt.getHour(), fields[SIX_FIELD_HOURS], 0, 23)) return false;
            if (!matchesCronDayOfMonth(dt.getDayOfMonth(), fields[SIX_FIELD_DAY_OF_MONTH])) return false;
            if (!matchesCronField(dt.getMonthValue(), fields[SIX_FIELD_MONTH], 1, 12)) return false;
            if (!matchesCronDayOfWeek(dt.getDayOfWeek(), fields[SIX_FIELD_DAY_OF_WEEK])) return false;
        } else {
            if (!matchesCronField(dt.getMinute(), fields[FIVE_FIELD_MINUTES], 0, 59)) return false;
            if (!matchesCronField(dt.getHour(), fields[FIVE_FIELD_HOURS], 0, 23)) return false;
            if (!matchesCronDayOfMonth(dt.getDayOfMonth(), fields[FIVE_FIELD_DAY_OF_MONTH])) return false;
            if (!matchesCronField(dt.getMonthValue(), fields[FIVE_FIELD_MONTH], 1, 12)) return false;
            if (!matchesCronDayOfWeek(dt.getDayOfWeek(), fields[FIVE_FIELD_DAY_OF_WEEK])) return false;
        }

        return true;
    }

    private boolean matchesCronField(int value, String field, int min, int max) {
        if (field.equals("*") || field.equals("?")) {
            return true;
        }

        for (String part : field.split(",")) {
            if (matchesCronPart(value, part, min, max)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesCronPart(int value, String part, int min, int max) {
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

    private boolean matchesCronDayOfMonth(int day, String field) {
        if (field.equals("?") || field.equals("*")) {
            return true;
        }
        return matchesCronField(day, field, 1, 31);
    }

    private boolean matchesCronDayOfWeek(DayOfWeek dayOfWeek, String field) {
        if (field.equals("?") || field.equals("*")) {
            return true;
        }

        int value = dayOfWeek.getValue();
        int cronValue = (value == 7) ? 0 : value;

        for (String part : field.split(",")) {
            if (matchesCronDayOfWeekPart(cronValue, part)) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesCronDayOfWeekPart(int value, String part) {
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

    private int normalizeWeekday(int day) {
        if (day == 0) return 0;
        if (day == 7) return 0;
        if (day >= 1 && day <= 6) return day;
        return day;
    }

    private SchedIdemResult buildSuccessResult(
            SchedIdemRequest request,
            String expressionVersion,
            String idemSalt,
            Instant evaluatedAt,
            Instant targetFireTime,
            Instant windowStart,
            Instant windowEnd,
            List<LeaseStore.LeaseEntry> history
    ) {
        return new SchedIdemResult(
                request.triggerKey(),
                request.scheduleExpression(),
                expressionVersion,
                idemSalt,
                SchedIdemResult.STATE_OK,
                evaluatedAt,
                targetFireTime,
                windowStart,
                windowEnd,
                true,
                false,
                false,
                convertHistory(history),
                buildHintSummary(true, false, false, instanceId)
        );
    }

    private SchedIdemResult buildMissedResult(
            SchedIdemRequest request,
            String expressionVersion,
            String idemSalt,
            Instant evaluatedAt,
            Instant targetFireTime,
            Instant windowStart,
            Instant windowEnd,
            List<LeaseStore.LeaseEntry> history
    ) {
        return new SchedIdemResult(
                request.triggerKey(),
                request.scheduleExpression(),
                expressionVersion,
                idemSalt,
                SchedIdemResult.STATE_MISSED,
                evaluatedAt,
                targetFireTime,
                windowStart,
                windowEnd,
                false,
                true,
                false,
                convertHistory(history),
                buildHintSummary(false, true, false, null)
        );
    }

    private SchedIdemResult buildNotYetResult(
            SchedIdemRequest request,
            String expressionVersion,
            String idemSalt,
            Instant evaluatedAt,
            Instant targetFireTime,
            Instant windowStart,
            Instant windowEnd,
            List<LeaseStore.LeaseEntry> history
    ) {
        return new SchedIdemResult(
                request.triggerKey(),
                request.scheduleExpression(),
                expressionVersion,
                idemSalt,
                SchedIdemResult.STATE_OK,
                evaluatedAt,
                targetFireTime,
                windowStart,
                windowEnd,
                false,
                false,
                false,
                convertHistory(history),
                buildHintSummary(false, false, false, null)
        );
    }

    private SchedIdemResult buildDuplicateResult(
            SchedIdemRequest request,
            String expressionVersion,
            String idemSalt,
            Instant evaluatedAt,
            Instant targetFireTime,
            Instant windowStart,
            Instant windowEnd,
            List<LeaseStore.LeaseEntry> history,
            LeaseStore.LeaseEntry existing
    ) {
        return new SchedIdemResult(
                request.triggerKey(),
                request.scheduleExpression(),
                expressionVersion,
                idemSalt,
                SchedIdemResult.STATE_DUPLICATE,
                evaluatedAt,
                targetFireTime,
                windowStart,
                windowEnd,
                false,
                false,
                false,
                convertHistory(history),
                buildHintSummary(false, false, false, existing.instanceId())
        );
    }

    private SchedIdemResult buildConflictResult(
            SchedIdemRequest request,
            String expressionVersion,
            String idemSalt,
            Instant evaluatedAt,
            Instant targetFireTime,
            Instant windowStart,
            Instant windowEnd,
            List<LeaseStore.LeaseEntry> history,
            LeaseStore.LeaseEntry existing
    ) {
        return new SchedIdemResult(
                request.triggerKey(),
                request.scheduleExpression(),
                expressionVersion,
                idemSalt,
                SchedIdemResult.STATE_CONFLICT,
                evaluatedAt,
                targetFireTime,
                windowStart,
                windowEnd,
                false,
                false,
                true,
                convertHistory(history),
                buildHintSummary(false, false, true, existing.instanceId())
        );
    }

    private String buildHintSummary(boolean shouldFire, boolean isMissed, boolean hasConflict, String ownerInstanceId) {
        StringBuilder sb = new StringBuilder();
        if (isMissed) {
            sb.append("[MISSED] Trigger window has passed beyond tolerance threshold.");
        } else if (hasConflict) {
            sb.append("[CONFLICT] Another instance holds the lease: ").append(ownerInstanceId);
        } else if (ownerInstanceId != null && !shouldFire) {
            sb.append("[DUPLICATE] Already acquired by instance: ").append(ownerInstanceId);
        } else if (shouldFire) {
            sb.append("[OK] Acquired lease successfully: ").append(instanceId);
        } else {
            sb.append("[PENDING] Waiting for trigger window to open.");
        }
        return sb.toString();
    }

    private List<SchedIdemResult.TriggerRecord> convertHistory(List<LeaseStore.LeaseEntry> historyEntries) {
        if (historyEntries == null || historyEntries.isEmpty()) {
            return Collections.emptyList();
        }
        List<SchedIdemResult.TriggerRecord> result = new ArrayList<>();
        for (LeaseStore.LeaseEntry entry : historyEntries) {
            result.add(new SchedIdemResult.TriggerRecord(
                    entry.instanceId(),
                    entry.acquiredAt(),
                    entry.targetFireTime(),
                    entry.logicalKey(),
                    entry.idemSalt()
            ));
        }
        return result;
    }
}
