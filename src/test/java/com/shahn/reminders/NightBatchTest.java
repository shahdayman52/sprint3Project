package com.shahn.reminders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.shahn.reminders.gateway.FakeBillerGateway;
import com.shahn.reminders.io.BatchLoader;
import com.shahn.reminders.service.NightReport;
import com.shahn.reminders.service.ReminderService;

/** End to end: load the files, run the batch, check the report and the messages. */
class NightBatchTest {

    private static final LocalDate TONIGHT = LocalDate.of(2026, 12, 20);
    private static final Clock CLOCK =
            Clock.fixed(TONIGHT.atStartOfDay(App.CAIRO).toInstant(), App.CAIRO);
    private static final Path DATA = Path.of("data");

    private record Sms(String phone, String text) {
    }

    private record Night(NightReport report, List<Sms> sent, FakeBillerGateway gateway) {

        /** The messages that mention this bill. */
        List<Sms> about(String billId) {
            return sent.stream().filter(s -> s.text().contains(" " + billId + " ")).toList();
        }
    }

    private static Night runNight(Path folder) throws IOException {
        BatchLoader.BatchData data = BatchLoader.load(folder);
        List<Sms> sent = new ArrayList<>();
        FakeBillerGateway gateway = new FakeBillerGateway(folder.resolve("biller_open.csv"));
        ReminderService service = new ReminderService(data.customers(), data.payments(), CLOCK,
                (phone, text) -> sent.add(new Sms(phone, text)), gateway);
        NightReport report = service.run(data.bills().findAll(), data.linesRead(), data.rejectedLines());
        return new Night(report, sent, gateway);
    }

    // ---------- the real data in data/ ----------

    @Test
    void reportForTheRealData() throws IOException {
        List<String> lines = runNight(DATA).report().print().lines().toList();

        assertEquals(List.of(
                "Shahn night report · 2026-12-20",
                "Lines read: 26 · Rejected lines: 2",
                "Paid 7 · Paid late 3 · Due soon 4 · Overdue 3 · Skipped 3 · Not due 4",
                "Reminders sent: 7 · Late fees: 125.00 EGP"),
                lines.subList(0, 4));
    }

    @Test
    void billerChecksRunInParallel() throws IOException {
        Night night = runNight(DATA);

        // 9 calls of 200 ms each: about 1800 ms one by one.
        assertEquals(9, night.gateway().calls());
        assertTrue(night.report().billerCheckTime().toMillis() < 1000);
    }

    @Test
    void sendsSevenMessagesForTheRightBills() throws IOException {
        Night night = runNight(DATA);

        assertEquals(7, night.sent().size());
        for (String id : List.of("B-1001", "B-1002", "B-1006", "B-1009", "B-1011", "B-1017", "B-1018")) {
            assertEquals(1, night.about(id).size(), id);
        }
    }

    @Test
    void overdueMessageForB1001() throws IOException {
        Night night = runNight(DATA);

        assertEquals(List.of(new Sms("01000000101", """
                Shahn: your Electricity bill B-1001 of 415.00 EGP is 5 days late. \
                A late fee of 30.00 EGP applies. Pay in the Shahn app today.""")),
                night.about("B-1001"));
    }

    @Test
    void dueSoonMessageForB1009() throws IOException {
        Night night = runNight(DATA);

        assertEquals(List.of(new Sms("01000000106", """
                Shahn: your Internet bill B-1009 of 300.00 EGP is due today.
                Pay by 2026-12-20 to avoid a 25.00 EGP late fee.""")),
                night.about("B-1009"));
    }

    @Test
    void billsPaidAtABranchGetNoMessage() throws IOException {
        Night night = runNight(DATA);

        assertTrue(night.about("B-1014").isEmpty());
        assertTrue(night.about("B-1015").isEmpty());
    }

    @Test
    void brokenLinesAreRejectedAndTheBatchGoesOn() throws IOException {
        Night night = runNight(DATA);

        assertEquals(List.of(
                "bills.csv line 14: unknown biller \"ELECTRICTY\"",
                "bills.csv line 23: amount must be more than 0"),
                night.report().rejectedLines());
        // B-1018 is loaded after the first broken line.
        assertEquals(1, night.about("B-1018").size());
    }

    // ---------- small data sets for the edges of the rules ----------

    private static void write(Path folder, String bills, String payments) throws IOException {
        Files.writeString(folder.resolve("customers.csv"), """
                customerId,name,phone,optedOut
                C-01,Active,01000000001,false
                C-02,Opted Out,01000000002,true
                C-03,No Phone,,false
                """);
        Files.writeString(folder.resolve("bills.csv"),
                "billId,customerId,biller,amountPiastres,dueDate\n" + bills);
        Files.writeString(folder.resolve("payments.csv"),
                "billId,paidOn,amountPiastres,channel\n" + payments);
        Files.writeString(folder.resolve("biller_open.csv"), "billId,open\n");
    }

    private static void assertCounts(NightReport r, int paid, int paidLate, int dueSoon,
                                     int overdue, int skipped, int notDue) {
        assertEquals(List.of(paid, paidLate, dueSoon, overdue, skipped, notDue),
                List.of(r.paid(), r.paidLate(), r.dueSoon(), r.overdue(), r.skipped(), r.notDue()),
                "paid, paidLate, dueSoon, overdue, skipped, notDue");
    }

    @Test
    void paymentOnTheFeeDateIsPaidAndOneDayAfterIsPaidLate(@TempDir Path dir) throws IOException {
        // WATER: 5 grace days, so the fee date is 2026-12-15.
        write(dir, """
                T-1,C-01,WATER,1000,2026-12-10
                T-2,C-01,WATER,1000,2026-12-10
                """, """
                T-1,2026-12-15,1000,APP
                T-2,2026-12-16,1000,APP
                """);

        NightReport report = runNight(dir).report();

        assertCounts(report, 1, 1, 0, 0, 0, 0);
        assertEquals(1500, report.lateFeesPiastres());
    }

    @Test
    void aPaidBillOfAnOptedOutCustomerIsPaid(@TempDir Path dir) throws IOException {
        write(dir, "T-1,C-02,WATER,1000,2026-12-10\n", "T-1,2026-12-11,1000,APP\n");

        assertCounts(runNight(dir).report(), 1, 0, 0, 0, 0, 0);
    }

    @Test
    void unknownOptedOutAndNoPhoneAreSkipped(@TempDir Path dir) throws IOException {
        write(dir, """
                T-1,C-99,WATER,1000,2026-12-01
                T-2,C-02,WATER,1000,2026-12-01
                T-3,C-03,WATER,1000,2026-12-01
                """, "");

        Night night = runNight(dir);

        assertCounts(night.report(), 0, 0, 0, 0, 3, 0);
        assertTrue(night.sent().isEmpty());
        assertEquals(0, night.report().lateFeesPiastres());
    }

    @Test
    void theDayAfterTheFeeDateIsOverdue(@TempDir Path dir) throws IOException {
        // GAS: 3 grace days, due 12-16, fee date 12-19.
        write(dir, "T-1,C-01,GAS,1000,2026-12-16\n", "");

        Night night = runNight(dir);

        assertCounts(night.report(), 0, 0, 0, 1, 0, 0);
        assertEquals(2000, night.report().lateFeesPiastres());
        assertTrue(night.about("T-1").get(0).text().contains("is 4 days late"));
    }

    @Test
    void feeDateTonightIsDueToday(@TempDir Path dir) throws IOException {
        // GAS: due 12-17, fee date is tonight.
        write(dir, "T-1,C-01,GAS,1000,2026-12-17\n", "");

        Night night = runNight(dir);

        assertCounts(night.report(), 0, 0, 1, 0, 0, 0);
        assertTrue(night.about("T-1").get(0).text().contains("is due today."));
    }

    @Test
    void feeDateThreeDaysAwayIsDueSoonAndFourIsNotDue(@TempDir Path dir) throws IOException {
        // INTERNET: no grace days, so the fee date is the due date.
        write(dir, """
                T-1,C-01,INTERNET,1000,2026-12-23
                T-2,C-01,INTERNET,1000,2026-12-24
                """, "");

        Night night = runNight(dir);

        assertCounts(night.report(), 0, 0, 1, 0, 0, 1);
        assertEquals(1, night.about("T-1").size());
        assertTrue(night.about("T-2").isEmpty());
    }
}
