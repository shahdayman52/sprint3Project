package com.shahn.reminders.gateway;

import java.time.Duration;
import java.util.List;

/** Asks the biller about many bills at the same time, and measures how long that took. */
public class BillerChecks {

    private final BillerGateway gateway;

    public BillerChecks(BillerGateway gateway) {
        this.gateway = gateway;
    }

    /** stillOpen has one answer per bill id, in the same order as the ids given to check(). */
    public record Result(List<Boolean> stillOpen, Duration took) {
    }

    /** TODO Part 4 (Mohraeel): one virtual thread per call; measure with System.nanoTime(). */
    public Result check(List<String> billIds) {
        throw new UnsupportedOperationException("TODO Part 4");
    }
}
