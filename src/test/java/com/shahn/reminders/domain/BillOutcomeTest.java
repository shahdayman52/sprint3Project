package com.shahn.reminders.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

class BillOutcomeTest {

    private static final LocalDate TONIGHT = LocalDate.of(2026, 12, 20);
    private static final Bill BILL = new Bill("B-1", "C-1", Biller.WATER, 1000, TONIGHT);

    @Test
    void dueSoonAndOverdueNeedAReminder() {
        assertTrue(new BillOutcome.DueSoon(BILL, 0, TONIGHT).needsReminder());
        assertTrue(new BillOutcome.Overdue(BILL, 5, 3000).needsReminder());
    }

    @Test
    void everyOtherOutcomeNeedsNoReminder() {
        assertFalse(new BillOutcome.Paid(BILL, TONIGHT, "APP").needsReminder());
        assertFalse(new BillOutcome.PaidLate(BILL, TONIGHT, 3000).needsReminder());
        assertFalse(new BillOutcome.Skipped(BILL, "opted out").needsReminder());
        assertFalse(new BillOutcome.NotDue(BILL).needsReminder());
    }
}
