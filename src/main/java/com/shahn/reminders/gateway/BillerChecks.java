package com.shahn.reminders.gateway;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Asks the biller about many bills at the same time.
 * Every call to the gateway takes about 200 ms, so nine calls one by one take about 1800 ms.
 * Here every call runs on its own virtual thread, so the nine calls together take about 200 ms.
 */
public class BillerChecks {

    /**
     * @param stillOpen one answer per bill id, in the same order as the ids that were asked
     * @param took      how long all the checks took (measured with System.nanoTime)
     */
    public record Result(List<Boolean> stillOpen, Duration took) {
        public Result {
            stillOpen = List.copyOf(stillOpen);   // nobody can change the answers
        }
    }

    private final BillerGateway gateway;

    public BillerChecks(BillerGateway gateway) {
        this.gateway = Objects.requireNonNull(gateway, "gateway");
    }

    /** Checks every bill id in parallel. The answers come back in the order of billIds. */
    public Result check(List<String> billIds) {
        Objects.requireNonNull(billIds, "billIds");
        // The injected Clock is fixed at midnight and would always give 0, so we measure with nanoTime
        long start = System.nanoTime();
        List<Boolean> answers = new ArrayList<>();

        // try-with-resources: close() waits for the tasks and shuts the executor down
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            // 1. Submit everything first, so all the calls start together...
            List<Future<Boolean>> futures = new ArrayList<>();
            for (String billId : billIds) {
                futures.add(executor.submit(() -> gateway.isStillOpen(billId)));
            }
            // 2. ...then read the results in submission order, so the order never depends on who finishes first
            for (Future<Boolean> future : futures) {
                answers.add(future.get());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();   // put the interrupt flag back for the caller
            throw new IllegalStateException("The biller checks were interrupted", e);
        } catch (ExecutionException e) {
            throw new IllegalStateException("A biller check failed: " + e.getCause().getMessage(), e.getCause());
        }

        Duration took = Duration.ofNanos(System.nanoTime() - start);
        return new Result(answers, took);
    }
}
