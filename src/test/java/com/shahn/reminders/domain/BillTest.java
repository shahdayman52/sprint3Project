package com.shahn.reminders.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BillTest {
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 20);

    @Test
    void retainsTheValuesOfAValidBill() {
        Bill bill = new Bill("B-1001", "C-01", Biller.ELECTRICITY, 41_500, DUE_DATE);

        assertEquals("B-1001", bill.billId());
        assertEquals("C-01", bill.customerId());
        assertEquals(Biller.ELECTRICITY, bill.biller());
        assertEquals(41_500, bill.amountPiastres());
        assertEquals(DUE_DATE, bill.dueDate());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rejectsMissingBillIds(String id) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> new Bill(id, "C-01", Biller.ELECTRICITY, 1, DUE_DATE));
        assertEquals("billId is required", error.getMessage());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void rejectsMissingCustomerIds(String customer) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> new Bill("B-1001", customer, Biller.ELECTRICITY, 1, DUE_DATE));
        assertEquals("customerId is required", error.getMessage());
    }

    @Test
    void rejectsMissingBiller() {
        assertThrows(IllegalArgumentException.class,
                () -> new Bill("B-1001", "C-01", null, 1, DUE_DATE));
    }

    @Test
    void rejectsMissingDueDate() {
        assertThrows(IllegalArgumentException.class,
                () -> new Bill("B-1001", "C-01", Biller.ELECTRICITY, 1, null));
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -5_000})
    void rejectsNonPositiveAmountsWithTheLoaderMessage(long amount) {
        var error = assertThrows(IllegalArgumentException.class,
                () -> new Bill("B-1001", "C-01", Biller.ELECTRICITY, amount, DUE_DATE));
        assertEquals("amount must be more than 0", error.getMessage());
    }
}
