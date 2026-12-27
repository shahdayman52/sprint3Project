package com.shahn.reminders.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.shahn.reminders.domain.Bill;
import com.shahn.reminders.domain.BillOutcome;
import com.shahn.reminders.domain.Biller;
import com.shahn.reminders.domain.Customer;
import com.shahn.reminders.domain.Payment;
import com.shahn.reminders.repo.InMemoryRepository;
import com.shahn.reminders.repo.Repository;

class ReminderServiceTest {

    private static final LocalDate TONIGHT = LocalDate.of(2026, 12, 20);
    private static final ZoneId CAIRO = ZoneId.of("Africa/Cairo");

    private static Bill bill(String id, String customerId, Biller biller, LocalDate dueDate) {
        return new Bill(id, customerId, biller, 41500, dueDate);
    }

    private static ReminderService service(Repository<Customer, String> customers,
                                           Repository<Payment, String> payments,
                                           List<String> messages) {
        Clock clock = Clock.fixed(Instant.from(TONIGHT.atStartOfDay(CAIRO)), CAIRO);
        return new ReminderService(customers, payments, clock,
                (phone, text) -> messages.add(phone + "\n" + text), id -> true);
    }

    private static Repository<Customer, String> customers(Customer... values) {
        Repository<Customer, String> repository = new InMemoryRepository<>(Customer::customerId);
        for (Customer value : values) {
            repository.save(value);
        }
        return repository;
    }

    @Test
    void paidWhenPaymentIsOnOrBeforeFeeDate() {
        Repository<Customer, String> customers = customers();
        Repository<Payment, String> payments = new InMemoryRepository<>(Payment::billId);
        Bill bill = bill("B-1", "C-1", Biller.ELECTRICITY, LocalDate.of(2026, 12, 20));
        payments.save(new Payment("B-1", LocalDate.of(2026, 12, 23), 41500, "APP"));

        BillOutcome outcome = service(customers, payments, new ArrayList<>()).decide(bill);

        assertInstanceOf(BillOutcome.Paid.class, outcome);
    }

    @Test
    void paidBillTakesPrecedenceOverOptedOutCustomer() {
        Repository<Customer, String> customers = customers(new Customer("C-1", "A", "010", true));
        Repository<Payment, String> payments = new InMemoryRepository<>(Payment::billId);
        Bill bill = bill("B-1", "C-1", Biller.ELECTRICITY, LocalDate.of(2026, 12, 20));
        payments.save(new Payment("B-1", LocalDate.of(2026, 12, 20), 41500, "APP"));

        BillOutcome outcome = service(customers, payments, new ArrayList<>()).decide(bill);

        assertInstanceOf(BillOutcome.Paid.class, outcome);
    }

    @Test
    void paidLateWhenPaymentIsAfterFeeDate() {
        Repository<Payment, String> payments = new InMemoryRepository<>(Payment::billId);
        Bill bill = bill("B-1", "C-1", Biller.ELECTRICITY, LocalDate.of(2026, 12, 10));
        payments.save(new Payment("B-1", LocalDate.of(2026, 12, 15), 41500, "APP"));

        BillOutcome outcome = service(customers(), payments, new ArrayList<>()).decide(bill);

        assertInstanceOf(BillOutcome.PaidLate.class, outcome);
    }

    @Test
    void skippedForUnknownCustomer() {
        Bill bill = bill("B-1", "C-11", Biller.WATER, LocalDate.of(2026, 12, 20));
        BillOutcome outcome = service(customers(), new InMemoryRepository<>(Payment::billId), new ArrayList<>()).decide(bill);
        assertInstanceOf(BillOutcome.Skipped.class, outcome);
        assertEquals("unknown customer C-11", ((BillOutcome.Skipped) outcome).reason());
    }

    @Test
    void skippedForOptedOutCustomer() {
        Bill bill = bill("B-1", "C-1", Biller.WATER, LocalDate.of(2026, 12, 20));
        Customer customer = new Customer("C-1", "A", "010", true);
        BillOutcome outcome = service(customers(customer), new InMemoryRepository<>(Payment::billId), new ArrayList<>()).decide(bill);
        assertEquals("opted out", ((BillOutcome.Skipped) outcome).reason());
    }

    @Test
    void skippedForCustomerWithoutPhone() {
        Bill bill = bill("B-1", "C-1", Biller.WATER, LocalDate.of(2026, 12, 20));
        Customer customer = new Customer("C-1", "A", "", false);
        BillOutcome outcome = service(customers(customer), new InMemoryRepository<>(Payment::billId), new ArrayList<>()).decide(bill);
        assertEquals("no phone", ((BillOutcome.Skipped) outcome).reason());
    }

    @Test
    void overdueUsesDueDateForDaysLate() {
        Bill bill = bill("B-1", "C-1", Biller.ELECTRICITY, LocalDate.of(2026, 12, 15));
        Customer customer = new Customer("C-1", "A", "010", false);
        BillOutcome outcome = service(customers(customer), new InMemoryRepository<>(Payment::billId), new ArrayList<>()).decide(bill);
        BillOutcome.Overdue overdue = assertInstanceOf(BillOutcome.Overdue.class, outcome);
        assertEquals(5, overdue.daysLate());
    }

    @Test
    void dueSoonAtZeroDays() {
        Bill bill = bill("B-1", "C-1", Biller.INTERNET, TONIGHT);
        Customer customer = new Customer("C-1", "A", "010", false);
        BillOutcome outcome = service(customers(customer), new InMemoryRepository<>(Payment::billId), new ArrayList<>()).decide(bill);
        BillOutcome.DueSoon dueSoon = assertInstanceOf(BillOutcome.DueSoon.class, outcome);
        assertEquals(0, dueSoon.daysLeft());
        assertEquals(TONIGHT, dueSoon.feeDate());
    }

    @Test
    void dueSoonAtOneAndTwoDays() {
        Customer customer = new Customer("C-1", "A", "010", false);
        ReminderService reminderService = service(customers(customer), new InMemoryRepository<>(Payment::billId), new ArrayList<>());
        Bill oneDay = bill("B-1", "C-1", Biller.INTERNET, LocalDate.of(2026, 12, 21));
        Bill twoDays = bill("B-2", "C-1", Biller.INTERNET, LocalDate.of(2026, 12, 22));
        assertEquals(1, ((BillOutcome.DueSoon) reminderService.decide(oneDay)).daysLeft());
        assertEquals(2, ((BillOutcome.DueSoon) reminderService.decide(twoDays)).daysLeft());
    }

    @Test
    void dueSoonAtThreeDaysAndNotDueAtFourDays() {
        Customer customer = new Customer("C-1", "A", "010", false);
        ReminderService reminderService = service(customers(customer), new InMemoryRepository<>(Payment::billId), new ArrayList<>());
        Bill threeDays = bill("B-1", "C-1", Biller.INTERNET, LocalDate.of(2026, 12, 23));
        Bill fourDays = bill("B-2", "C-1", Biller.INTERNET, LocalDate.of(2026, 12, 24));

        BillOutcome.DueSoon dueSoon = assertInstanceOf(BillOutcome.DueSoon.class, reminderService.decide(threeDays));
        assertEquals(3, dueSoon.daysLeft());
        assertInstanceOf(BillOutcome.NotDue.class, reminderService.decide(fourDays));
    }

    @Test
    void notDueWhenFeeDateIsMoreThanThreeDaysAway() {
        Bill bill = bill("B-1", "C-1", Biller.ELECTRICITY, LocalDate.of(2026, 12, 24));
        Customer customer = new Customer("C-1", "A", "010", false);
        BillOutcome outcome = service(customers(customer), new InMemoryRepository<>(Payment::billId), new ArrayList<>()).decide(bill);
        assertInstanceOf(BillOutcome.NotDue.class, outcome);
    }

    @Test
    void aBillClosedAtTheBillerIsPaidTonightThroughTheBranchChannel() {
        Bill bill = bill("B-1", "C-1", Biller.INTERNET, TONIGHT);
        ReminderService reminderService = service(customers(), new InMemoryRepository<>(Payment::billId), new ArrayList<>());

        assertEquals(new BillOutcome.Paid(bill, TONIGHT, "BRANCH"), reminderService.paidAtBranch(bill));
    }

    @Test
    void runCountsAnBranchClosedBillAsPaid() {
        Repository<Customer, String> customers = customers(new Customer("C-1", "A", "010", false));
        Repository<Payment, String> payments = new InMemoryRepository<>(Payment::billId);
        Bill bill = bill("B-1", "C-1", Biller.INTERNET, TONIGHT);
        Clock clock = Clock.fixed(Instant.from(TONIGHT.atStartOfDay(CAIRO)), CAIRO);
        ReminderService reminderService = new ReminderService(customers, payments, clock,
                (phone, text) -> {}, id -> false);

        NightReport report = reminderService.run(List.of(bill), 1, List.of());

        assertEquals(1, report.paid());
        assertEquals(0, report.remindersSent());
    }

    @Test
    void runSendsOpenReminderAndCountsDueSoon() {
        Repository<Customer, String> customers = customers(new Customer("C-1", "A", "010", false));
        Repository<Payment, String> payments = new InMemoryRepository<>(Payment::billId);
        Bill bill = bill("B-1", "C-1", Biller.INTERNET, TONIGHT);
        List<String> messages = new ArrayList<>();
        Clock clock = Clock.fixed(Instant.from(TONIGHT.atStartOfDay(CAIRO)), CAIRO);
        ReminderService reminderService = new ReminderService(customers, payments, clock,
                (phone, text) -> messages.add(phone + "\n" + text), id -> true);

        NightReport report = reminderService.run(List.of(bill), 1, List.of());

        assertEquals(1, report.dueSoon());
        assertEquals(1, report.remindersSent());
        assertEquals(1, messages.size());
    }
}
