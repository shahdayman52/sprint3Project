package com.shahn.reminders.domain;

import java.time.LocalDate;

/** One bill with an amount in whole piastres. */
public record Bill(String billId, String customerId, Biller biller, long amountPiastres, LocalDate dueDate) {

    public Bill {
        if (billId == null || billId.isBlank()) {
            throw new IllegalArgumentException("billId is required");
        }
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("customerId is required");
        }
        if (biller == null) {
            throw new IllegalArgumentException("biller is required");
        }
        if (amountPiastres <= 0) {
            throw new IllegalArgumentException("amount must be more than 0");
        }
        if (dueDate == null) {
            throw new IllegalArgumentException("dueDate is required");
        }
    }
}
