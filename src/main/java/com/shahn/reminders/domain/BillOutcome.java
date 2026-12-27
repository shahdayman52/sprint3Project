package com.shahn.reminders.domain;

import java.time.LocalDate;

/**
 * How a bill ends tonight.
 * The interface is sealed, so a switch over BillOutcome needs no default branch, and the compiler tells you
 * when a switch forgets an outcome.
 */
public sealed interface BillOutcome {

    Bill bill();

    /** Paid on or before the fee date, or found closed at the biller tonight (channel BRANCH). */
    record Paid(Bill bill, LocalDate paidOn, String channel) implements BillOutcome {
    }

    /** Paid after the fee date, so the biller's late fee applies. */
    record PaidLate(Bill bill, LocalDate paidOn, long lateFeePiastres) implements BillOutcome {
    }

    /** Not paid; the fee date is tonight (0 days left) or at most 3 days away. */
    record DueSoon(Bill bill, long daysLeft, LocalDate feeDate) implements BillOutcome {
    }

    /** Not paid and past the fee date. daysLate counts from the due date, not from the fee date. */
    record Overdue(Bill bill, long daysLate, long lateFeePiastres) implements BillOutcome {
    }

    /** Not paid, but the customer cannot or must not be messaged. */
    record Skipped(Bill bill, String reason) implements BillOutcome {
    }

    /** Not paid, and the fee date is more than 3 days away. */
    record NotDue(Bill bill) implements BillOutcome {
    }

    /** True when the customer should get a message, once the biller confirms the bill is still open. */
    default boolean needsReminder() {
        return switch (this) {
            case DueSoon d -> true;
            case Overdue o -> true;
            case Paid p -> false;
            case PaidLate p -> false;
            case Skipped s -> false;
            case NotDue n -> false;
        };
    }
}
