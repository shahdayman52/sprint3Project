package com.shahn.reminders.service;

import com.shahn.reminders.domain.Bill;
import com.shahn.reminders.domain.BillOutcome;

/** The text of every reminder (README.md, "Messages"). */
final class ReminderMessages {

    private ReminderMessages() {
    }


    static String textFor(BillOutcome outcome) {
        return switch (outcome) {
            case BillOutcome.DueSoon(Bill bill, long daysLeft, var feeDate) -> """
                    Shahn: your %s bill %s of %s EGP is due %s.
                    Pay by %s to avoid a %s EGP late fee.""".formatted(
                    bill.biller().displayName(), bill.billId(),
                    NightReport.egp(bill.amountPiastres()), when(daysLeft),
                    feeDate, NightReport.egp(bill.biller().lateFeePiastres()));

            case BillOutcome.Overdue(Bill bill, long daysLate, long lateFee) -> """
                    Shahn: your %s bill %s of %s EGP is %d days late. \
                    A late fee of %s EGP applies. Pay in the Shahn app today.""".formatted(
                    bill.biller().displayName(), bill.billId(),
                    NightReport.egp(bill.amountPiastres()), daysLate,
                    NightReport.egp(lateFee));

            case BillOutcome.Paid p -> throw noReminder(p);
            case BillOutcome.PaidLate p -> throw noReminder(p);
            case BillOutcome.Skipped s -> throw noReminder(s);
            case BillOutcome.NotDue n -> throw noReminder(n);
        };
    }

    private static String when(long days) {
        if (days == 0) return "today";
        if (days == 1) return "in 1 day";
        return "in " + days + " days";
    }

    private static IllegalArgumentException noReminder(BillOutcome outcome) {
        return new IllegalArgumentException("no reminder for " + outcome.bill().billId());
    }
}
