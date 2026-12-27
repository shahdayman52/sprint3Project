package com.shahn.reminders.service;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import com.shahn.reminders.domain.Bill;
import com.shahn.reminders.domain.BillOutcome;
import com.shahn.reminders.domain.Biller;

import java.time.LocalDate;

public class ReminderMessagesTest {
    private final Bill bill = new Bill("B-1001", "C-01", Biller.ELECTRICITY,
            41500, LocalDate.of(2026, 12, 15));

    @Test
    void overdueText() {
        var outcome = new BillOutcome.Overdue(bill, 5, 3000);

        assertEquals("""
                Shahn: your Electricity bill B-1001 of 415.00 EGP is 5 days late. \
                A late fee of 30.00 EGP applies. Pay in the Shahn app today.""",
                ReminderMessages.textFor(outcome));
    }

    @ParameterizedTest
    @CsvSource({"0,today", "1,in 1 day", "2,in 2 days"})
    void dueSoonText(long days, String when) {
        var outcome = new BillOutcome.DueSoon(bill, days, LocalDate.of(2026, 12, 18));

        assertEquals("""
                Shahn: your Electricity bill B-1001 of 415.00 EGP is due %s.
                Pay by 2026-12-18 to avoid a 30.00 EGP late fee.""".formatted(when),
                ReminderMessages.textFor(outcome));
    }

    @Test
    void notDueThrows() {
        var outcome = new BillOutcome.NotDue(bill);

        assertThrows(IllegalArgumentException.class,
                () -> ReminderMessages.textFor(outcome));
    }
}
