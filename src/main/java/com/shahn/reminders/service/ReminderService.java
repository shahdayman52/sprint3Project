package com.shahn.reminders.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.shahn.reminders.domain.Bill;
import com.shahn.reminders.domain.BillOutcome;
import com.shahn.reminders.domain.Customer;
import com.shahn.reminders.domain.Payment;
import com.shahn.reminders.gateway.BillerChecks;
import com.shahn.reminders.gateway.BillerGateway;
import com.shahn.reminders.notify.Notifier;
import com.shahn.reminders.repo.Repository;

/** The nightly batch: decides every bill, sends the reminders and builds the NightReport. */
public class ReminderService {

    private final Repository<Customer, String> customers;
    private final Repository<Payment, String> payments;   // keyed by billId
    private final Clock clock;
    private final Notifier notifier;
    private final BillerGateway gateway;

    public ReminderService(Repository<Customer, String> customers, Repository<Payment, String> payments,
                           Clock clock, Notifier notifier, BillerGateway gateway) {
        this.customers = customers;
        this.payments = payments;
        this.clock = clock;
        this.notifier = notifier;
        this.gateway = gateway;
    }

    /** Tonight's date, from the clock. Never call LocalDate.now() without the clock. */
    public LocalDate runDate() {
        return LocalDate.now(clock);
    }

    /** The rules in README.md, "Deciding a bill", in that order. */
    public BillOutcome decide(Bill bill) {
        LocalDate tonight = runDate();
        LocalDate feeDate = bill.dueDate().plusDays(bill.biller().graceDays());

        Optional<Payment> payment = payments.findById(bill.billId());
        if (payment.isPresent()) {
            Payment value = payment.get();
            if (!value.paidOn().isAfter(feeDate)) {
                return new BillOutcome.Paid(bill, value.paidOn(), value.channel());
            }
            return new BillOutcome.PaidLate(bill, value.paidOn(), bill.biller().lateFeePiastres());
        }

        Optional<Customer> customer = customers.findById(bill.customerId());
        if (customer.isEmpty()) {
            return new BillOutcome.Skipped(bill, "unknown customer " + bill.customerId());
        }
        if (customer.get().optedOut()) {
            return new BillOutcome.Skipped(bill, "opted out");
        }
        if (!customer.get().hasPhone()) {
            return new BillOutcome.Skipped(bill, "no phone");
        }

        if (tonight.isAfter(feeDate)) {
            long daysLate = ChronoUnit.DAYS.between(bill.dueDate(), tonight);
            return new BillOutcome.Overdue(bill, daysLate, bill.biller().lateFeePiastres());
        }

        long daysLeft = ChronoUnit.DAYS.between(tonight, feeDate);
        if (daysLeft <= 3) {
            return new BillOutcome.DueSoon(bill, daysLeft, feeDate);
        }

        return new BillOutcome.NotDue(bill);
    }

    /** The text for an outcome that needs a reminder. */
    public String message(BillOutcome outcome) {
        return ReminderMessages.textFor(outcome);
    }

    /** The outcome of a bill the biller says is no longer open: it was paid at a branch today. */
    BillOutcome.Paid paidAtBranch(Bill bill) {
        return new BillOutcome.Paid(bill, runDate(), "BRANCH");
    }

    /** Decide every bill, verify reminders through the biller, send open reminders and count the outcomes. */
    public NightReport run(List<Bill> bills, int linesRead, List<String> rejectedLines) {
        List<BillOutcome> outcomes = new ArrayList<>();
        List<Integer> reminderPositions = new ArrayList<>();   // where each reminder sits in outcomes
        for (Bill bill : bills) {
            BillOutcome outcome = decide(bill);
            if (outcome.needsReminder()) {
                reminderPositions.add(outcomes.size());
            }
            outcomes.add(outcome);
        }

        List<String> reminderIds = reminderPositions.stream()
                .map(position -> outcomes.get(position).bill().billId())
                .toList();
        BillerChecks.Result checks = new BillerChecks(gateway).check(reminderIds);

        int remindersSent = 0;
        for (int i = 0; i < reminderPositions.size(); i++) {
            int position = reminderPositions.get(i);
            BillOutcome outcome = outcomes.get(position);
            if (!checks.stillOpen().get(i)) {
                // replaced in place, so the outcomes stay in the order of the bills
                outcomes.set(position, paidAtBranch(outcome.bill()));
            } else {
                Customer customer = customers.findById(outcome.bill().customerId()).orElseThrow();
                notifier.send(customer.phone(), message(outcome));
                remindersSent++;
            }
        }

        int paid = 0;
        int paidLate = 0;
        int dueSoon = 0;
        int overdue = 0;
        int skipped = 0;
        int notDue = 0;
        long lateFeesPiastres = 0;
        for (BillOutcome outcome : outcomes) {
            switch (outcome) {
                case BillOutcome.Paid p -> paid++;
                case BillOutcome.PaidLate p -> {
                    paidLate++;
                    lateFeesPiastres += p.lateFeePiastres();
                }
                case BillOutcome.DueSoon d -> dueSoon++;
                case BillOutcome.Overdue o -> {
                    overdue++;
                    lateFeesPiastres += o.lateFeePiastres();
                }
                case BillOutcome.Skipped s -> skipped++;
                case BillOutcome.NotDue n -> notDue++;
            }
        }

        return new NightReport(runDate(), linesRead, List.copyOf(rejectedLines),
                paid, paidLate, dueSoon, overdue, skipped, notDue,
                remindersSent, lateFeesPiastres, checks.took());
    }
}
