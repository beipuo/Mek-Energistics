package com.beipuo.mekenergistics.blockentity.support;

/** Budgets and retry backoff of one machine's smart-multiplication queue. */
final class SmartPatternScheduler {
    static final int SCAN_BUDGET = 256;
    static final int HOT_BUDGET = 64;
    static final int FEED_BUDGET = 512;
    private static final int MIN_RETRY_DELAY = 2;
    private static final int MAX_RETRY_DELAY = 20;

    private int countdown;
    private int retryDelay;
    private int unchangedPasses;
    private long blockedStamp = MeSmartPatternMultiplication.Feeder.UNKNOWN_STAMP;

    void wake() {
        this.countdown = 0;
        this.retryDelay = 0;
        this.unchangedPasses = 0;
    }

    /**
     * Whether this pass may be skipped. A machine whose inputs changed since the last blocked pass
     * is never delayed, so the backoff cannot leave a working machine without material.
     */
    boolean delayed(long inputStamp) {
        if (this.countdown <= 0) {
            return false;
        }
        if (inputStamp != this.blockedStamp) {
            wake();
            return false;
        }
        this.countdown--;
        return true;
    }

    void finish(boolean changed, long inputStamp) {
        if (changed) {
            wake();
            return;
        }
        if (++this.unchangedPasses <= 1) {
            return;
        }
        // Without a stamp nobody can tell when the machine has room again, so keep retrying quickly.
        int limit = inputStamp == MeSmartPatternMultiplication.Feeder.UNKNOWN_STAMP ? MIN_RETRY_DELAY : MAX_RETRY_DELAY;
        this.retryDelay = Math.min(limit, Math.max(MIN_RETRY_DELAY, this.retryDelay * 2));
        this.countdown = this.retryDelay;
        this.blockedStamp = inputStamp;
    }

    /** Feeds as many copies of {@code request} as the machine accepts within {@code budget} attempts. */
    static Result feed(SmartPatternRequest request, MeSmartPatternMultiplication.Feeder feeder, int budget) {
        boolean changed = false;
        int attempts = 0;
        while (request.remaining() > 0) {
            long capacity = request.maxAcceptedBy(feeder);
            if (capacity <= 0) {
                break;
            }
            long attempt = Math.min(request.nextBatchAttempt(), capacity);
            boolean fed = false;
            while (attempt > 0 && attempts < budget) {
                attempts++;
                if (feeder.feed(request.definition(), request.toKeyCounters(attempt))) {
                    request.remove(attempt);
                    request.recordSuccessfulBatch(attempt);
                    changed = true;
                    fed = true;
                    break;
                }
                request.recordFailedBatch(attempt);
                attempt /= 2;
            }
            if (!fed) {
                break;
            }
        }
        return new Result(changed, attempts);
    }

    record Result(boolean changed, int feedAttempts) {
    }
}
