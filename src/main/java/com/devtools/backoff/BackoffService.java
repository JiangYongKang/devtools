package com.devtools.backoff;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.springframework.stereotype.Service;

@Service
public class BackoffService {

    private static final String ERROR_CODE_NULL_INPUT = "NULL_INPUT";
    private static final String ERROR_CODE_INVALID_INITIAL_DELAY = "INVALID_INITIAL_DELAY";
    private static final String ERROR_CODE_INVALID_MULTIPLIER = "INVALID_MULTIPLIER";
    private static final String ERROR_CODE_INVALID_MAX_DELAY = "INVALID_MAX_DELAY";
    private static final String ERROR_CODE_INVALID_MAX_STEPS = "INVALID_MAX_STEPS";
    private static final String ERROR_CODE_INVALID_JITTER_MAGNITUDE = "INVALID_JITTER_MAGNITUDE";
    private static final String ERROR_CODE_MULTIPLICATION_OVERFLOW = "MULTIPLICATION_OVERFLOW";

    private static final long MAX_INITIAL_DELAY = 1_000_000_000L;
    private static final int MAX_STEPS = 100;
    private static final long MIN_MULTIPLIER = 1L;
    private static final long MAX_MULTIPLIER = 1_000_000_000L;
    private static final double MAX_JITTER_MAGNITUDE = 1.0;

    private Random sharedRandom = null;
    private final Object randomLock = new Object();

    public BackoffResult generate(BackoffRequest request) {
        if (request == null) {
            throw new BackoffException(ERROR_CODE_NULL_INPUT, "Request cannot be null");
        }

        Long initialDelay = request.initialDelay();
        Long multiplier = request.multiplier();
        Long maxDelay = request.maxDelay();
        Integer maxSteps = request.maxSteps();
        BackoffTimeUnit timeUnit = request.timeUnit();
        BackoffJitterType jitterType = request.jitterType();
        Double jitterMagnitude = request.jitterMagnitude();
        Long jitterSeed = request.jitterSeed();

        if (initialDelay == null) {
            throw new BackoffException(ERROR_CODE_NULL_INPUT, "Initial delay cannot be null");
        }
        if (multiplier == null) {
            throw new BackoffException(ERROR_CODE_NULL_INPUT, "Multiplier cannot be null");
        }
        if (maxSteps == null) {
            throw new BackoffException(ERROR_CODE_NULL_INPUT, "Max steps cannot be null");
        }

        if (initialDelay <= 0L) {
            throw new BackoffException(ERROR_CODE_INVALID_INITIAL_DELAY,
                    "Initial delay must be positive: " + initialDelay);
        }
        if (initialDelay > MAX_INITIAL_DELAY) {
            throw new BackoffException(ERROR_CODE_INVALID_INITIAL_DELAY,
                    "Initial delay exceeds maximum (" + MAX_INITIAL_DELAY + "): " + initialDelay);
        }

        if (multiplier < MIN_MULTIPLIER) {
            throw new BackoffException(ERROR_CODE_INVALID_MULTIPLIER,
                    "Multiplier must be at least " + MIN_MULTIPLIER + ": " + multiplier);
        }
        if (multiplier > MAX_MULTIPLIER) {
            throw new BackoffException(ERROR_CODE_INVALID_MULTIPLIER,
                    "Multiplier exceeds maximum (" + MAX_MULTIPLIER + "): " + multiplier);
        }

        if (maxDelay != null && maxDelay <= 0L) {
            throw new BackoffException(ERROR_CODE_INVALID_MAX_DELAY,
                    "Max delay must be positive if provided: " + maxDelay);
        }

        if (maxSteps <= 0) {
            throw new BackoffException(ERROR_CODE_INVALID_MAX_STEPS,
                    "Max steps must be positive: " + maxSteps);
        }
        if (maxSteps > MAX_STEPS) {
            throw new BackoffException(ERROR_CODE_INVALID_MAX_STEPS,
                    "Max steps exceeds maximum (" + MAX_STEPS + "): " + maxSteps);
        }

        if (jitterType != BackoffJitterType.NONE) {
            if (jitterMagnitude == null) {
                throw new BackoffException(ERROR_CODE_NULL_INPUT,
                        "Jitter magnitude cannot be null when jitter type is not NONE");
            }
            if (jitterMagnitude < 0.0 || jitterMagnitude > MAX_JITTER_MAGNITUDE) {
                throw new BackoffException(ERROR_CODE_INVALID_JITTER_MAGNITUDE,
                        "Jitter magnitude must be between 0.0 and " + MAX_JITTER_MAGNITUDE + ": " + jitterMagnitude);
            }
        }

        Random random = createRandom(jitterType, jitterSeed);

        List<Long> intervals = new ArrayList<>(maxSteps);
        long current = initialDelay;
        boolean truncated = false;

        for (int i = 0; i < maxSteps; i++) {
            long capped = current;
            if (maxDelay != null && current > maxDelay) {
                capped = maxDelay;
            }

            long jittered = applyJitter(capped, jitterType, jitterMagnitude, random);
            intervals.add(jittered);

            if (maxDelay != null && current >= maxDelay) {
                truncated = true;
                break;
            }

            long next;
            try {
                next = Math.multiplyExact(current, multiplier);
            } catch (ArithmeticException e) {
                throw new BackoffException(ERROR_CODE_MULTIPLICATION_OVERFLOW,
                        "Multiplication overflow at step " + (i + 1) + ": " + current + " * " + multiplier);
            }

            current = next;
        }

        return new BackoffResult(
                initialDelay,
                multiplier,
                maxDelay,
                maxSteps,
                timeUnit,
                jitterType,
                jitterMagnitude,
                jitterSeed,
                intervals,
                truncated
        );
    }

    private Random createRandom(BackoffJitterType jitterType, Long seed) {
        if (jitterType == BackoffJitterType.NONE) {
            return null;
        }
        if (seed != null) {
            return new Random(seed);
        }
        synchronized (randomLock) {
            if (sharedRandom == null) {
                sharedRandom = new Random();
            }
            return sharedRandom;
        }
    }

    private long applyJitter(long value, BackoffJitterType jitterType, Double jitterMagnitude, Random random) {
        if (jitterType == BackoffJitterType.NONE || jitterMagnitude == null) {
            return value;
        }

        if (jitterType == BackoffJitterType.FIXED) {
            double jitterRange = value * jitterMagnitude;
            double jitterAmount = random.nextDouble() * jitterRange;
            return (long) (value + jitterAmount);
        }

        if (jitterType == BackoffJitterType.FULL) {
            double jittered = random.nextDouble() * value;
            return (long) jittered;
        }

        return value;
    }

    public static long getMaxInitialDelay() {
        return MAX_INITIAL_DELAY;
    }

    public static int getMaxSteps() {
        return MAX_STEPS;
    }

    public static long getMinMultiplier() {
        return MIN_MULTIPLIER;
    }

    public static long getMaxMultiplier() {
        return MAX_MULTIPLIER;
    }

    public static double getMaxJitterMagnitude() {
        return MAX_JITTER_MAGNITUDE;
    }
}
