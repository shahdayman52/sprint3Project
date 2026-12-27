package com.shahn.reminders.gateway;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BillerChecksTest {

    /** The nine bills of the real night: seven get a reminder, B-1014 and B-1015 were paid at a branch. */
    private static final List<String> NINE_BILLS = List.of(
            "B-1001", "B-1002", "B-1006", "B-1009", "B-1011", "B-1014", "B-1015", "B-1017", "B-1018");

    private Queue<String> idsAsked;
    private BillerGateway recordingGateway;

    @BeforeEach
    void setUp() {
        idsAsked = new ConcurrentLinkedQueue<>();
        // Says "open" for every id, and remembers which ids were asked
        recordingGateway = billId -> {
            idsAsked.add(billId);
            return true;
        };
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---------------------------------------------------------------- order and size

    @Test
    void answersKeepTheOrderOfTheBillsEvenWhenEarlierCallsAreSlower() {
        // The first call is the slowest and finishes last, but its answer must stay first
        BillerGateway gateway = billId -> {
            switch (billId) {
                case "B-slow" -> sleepQuietly(300);
                case "B-middle" -> sleepQuietly(100);
                default -> { }
            }
            return !billId.equals("B-fast");   // slow: open, middle: open, fast: closed
        };

        BillerChecks.Result result = new BillerChecks(gateway).check(List.of("B-slow", "B-middle", "B-fast"));

        assertEquals(List.of(true, true, false), result.stillOpen());
    }

    @Test
    void emptyListGivesNoAnswersAndNeverCallsTheGateway() {
        BillerChecks.Result result = new BillerChecks(recordingGateway).check(List.of());

        assertEquals(List.of(), result.stillOpen());
        assertEquals(0, idsAsked.size());
        assertTrue(!result.took().isNegative(), "the time taken must not be negative");
    }

    @ParameterizedTest(name = "{0} bill ids give {0} answers")
    @ValueSource(ints = {0, 1, 5})
    void resultHasExactlyOneAnswerForEveryBillId(int numberOfBills) {
        List<String> billIds = new ArrayList<>();
        for (int i = 1; i <= numberOfBills; i++) {
            billIds.add("B-" + i);
        }

        BillerChecks.Result result = new BillerChecks(recordingGateway).check(billIds);

        assertEquals(numberOfBills, result.stillOpen().size());
    }

    @Test
    void everyBillIdIsAskedExactlyOnce() {
        new BillerChecks(recordingGateway).check(List.of("B-3", "B-1", "B-2"));

        List<String> asked = new ArrayList<>(idsAsked);
        asked.sort(null);
        assertEquals(List.of("B-1", "B-2", "B-3"), asked);
    }

    @Test
    void resultAnswersCannotBeChanged() {
        BillerChecks.Result result = new BillerChecks(recordingGateway).check(List.of("B-1"));

        assertThrows(UnsupportedOperationException.class, () -> result.stillOpen().add(false));
    }

    // ---------------------------------------------------------------- parallel, not one by one

    @Test
    void checksRunAtTheSameTimeNotOneByOne() {
        // Each call waits until all 4 calls are inside the gateway together.
        // One by one, the first call would wait 2 seconds and answer false.
        CountDownLatch allFourInside = new CountDownLatch(4);
        BillerGateway gateway = billId -> {
            allFourInside.countDown();
            try {
                return allFourInside.await(2, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        };

        BillerChecks.Result result = new BillerChecks(gateway).check(List.of("B-1", "B-2", "B-3", "B-4"));

        assertEquals(List.of(true, true, true, true), result.stillOpen());
    }

    @Test
    void nineSlowCallsToTheFakeGatewayTakeWellUnderOneSecond() {
        FakeBillerGateway fakeGateway = new FakeBillerGateway(Path.of("data", "biller_open.csv"));

        BillerChecks.Result result = new BillerChecks(fakeGateway).check(NINE_BILLS);

        long millis = result.took().toMillis();
        assertEquals(9, fakeGateway.calls());
        assertTrue(millis < 1000, "9 calls of 200 ms must take well under 1000 ms but took " + millis + " ms");
        assertTrue(millis >= 150, "the time must really be measured: one call alone takes about 200 ms, but we got " + millis + " ms");
    }

    @Test
    void closedBillsB1014AndB1015AreFalseAndTheOthersAreTrueInTheOrderOfTheBills() {
        FakeBillerGateway fakeGateway = new FakeBillerGateway(Path.of("data", "biller_open.csv"));

        BillerChecks.Result result = new BillerChecks(fakeGateway).check(NINE_BILLS);

        // positions 5 and 6 are B-1014 and B-1015
        assertEquals(List.of(true, true, true, true, true, false, false, true, true), result.stillOpen());
    }

    // ---------------------------------------------------------------- errors

    @Test
    void failingGatewayCallIsRethrownWithItsCause() {
        IllegalArgumentException boom = new IllegalArgumentException("biller API is down");
        BillerGateway failing = billId -> {
            throw boom;
        };

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> new BillerChecks(failing).check(List.of("B-1")));

        assertEquals("A biller check failed: biller API is down", error.getMessage());
        assertEquals(boom, error.getCause());
    }

    @Test
    void interruptedCallerGetsAnExceptionAndKeepsItsInterruptFlag() {
        BillerGateway slow = billId -> {
            sleepQuietly(300);
            return true;
        };
        Thread.currentThread().interrupt();
        try {
            IllegalStateException error = assertThrows(IllegalStateException.class,
                    () -> new BillerChecks(slow).check(List.of("B-1")));

            assertEquals("The biller checks were interrupted", error.getMessage());
            assertTrue(Thread.currentThread().isInterrupted(), "the interrupt flag must be restored");
        } finally {
            Thread.interrupted();   // clear the flag, so it does not leak into the next test
        }
    }

    @Test
    void gatewayIsRequired() {
        assertThrows(NullPointerException.class, () -> new BillerChecks(null));
    }
}
