package com.shahn.reminders.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.shahn.reminders.domain.Bill;
import com.shahn.reminders.domain.Biller;
import com.shahn.reminders.domain.Customer;
import com.shahn.reminders.domain.Payment;

class BatchLoaderTest {

    private static final Path REAL_DATA = Path.of("data");

    @TempDir
    Path folder;

    /** Loads a small data folder that has one customer, one payment and the given bill lines. */
    private BatchLoader.BatchData loadBills(String... billLines) throws IOException {
        Files.writeString(folder.resolve("customers.csv"),
                "customerId,name,phone,optedOut\nC-01,Mostafa Adel,01000000101,false\n");
        Files.writeString(folder.resolve("payments.csv"),
                "billId,paidOn,amountPiastres,channel\nB-1,2026-12-14,8750,APP\n");
        Files.writeString(folder.resolve("bills.csv"),
                "billId,customerId,biller,amountPiastres,dueDate\n" + String.join("\n", billLines) + "\n");
        return BatchLoader.load(folder);
    }

    // ---- the real data

    @Test
    void realDataLoadsEveryGoodLine() throws IOException {
        BatchLoader.BatchData batch = BatchLoader.load(REAL_DATA);

        assertEquals(10, batch.customers().size());
        assertEquals(8, batch.payments().size());
        assertEquals(24, batch.bills().size());
        assertEquals(26, batch.linesRead());
    }

    @Test
    void realDataRejectsTheTwoBrokenLinesWithTheirReasons() throws IOException {
        BatchLoader.BatchData batch = BatchLoader.load(REAL_DATA);

        assertEquals(List.of(
                "bills.csv line 14: unknown biller \"ELECTRICTY\"",
                "bills.csv line 23: amount must be more than 0"), batch.rejectedLines());
        assertTrue(batch.bills().findById("B-1025").isEmpty());
        assertTrue(batch.bills().findById("B-1026").isEmpty());
    }

    // ---- every column goes to the right field

    @Test
    void customerBillAndPaymentKeepTheirValues() throws IOException {
        BatchLoader.BatchData batch = loadBills("B-1,C-01,electricity ,41500,2026-12-15");

        assertEquals(Optional.of(new Customer("C-01", "Mostafa Adel", "01000000101", false)),
                batch.customers().findById("C-01"));
        assertEquals(Optional.of(new Bill("B-1", "C-01", Biller.ELECTRICITY, 41500, LocalDate.of(2026, 12, 15))),
                batch.bills().findById("B-1"));
        assertEquals(Optional.of(new Payment("B-1", LocalDate.of(2026, 12, 14), 8750, "APP")),
                batch.payments().findById("B-1"));
    }

    @Test
    void optedOutAndMissingPhoneAreLoaded() throws IOException {
        BatchLoader.BatchData batch = BatchLoader.load(REAL_DATA);

        assertTrue(batch.customers().findById("C-04").orElseThrow().optedOut());
        assertEquals("", batch.customers().findById("C-05").orElseThrow().phone());
    }

    // ---- broken bill lines

    @Test
    void aBrokenLineDoesNotStopTheLinesAfterIt() throws IOException {
        BatchLoader.BatchData batch = loadBills(
                "B-1,C-01,NOPE,100,2026-12-20",
                "B-2,C-01,WATER,100,2026-12-20");

        assertEquals(List.of("bills.csv line 2: unknown biller \"NOPE\""), batch.rejectedLines());
        assertTrue(batch.bills().findById("B-2").isPresent());
        assertEquals(2, batch.linesRead());
    }

    @Test
    void anAmountOfZeroIsRejected() throws IOException {
        BatchLoader.BatchData batch = loadBills("B-1,C-01,WATER,0,2026-12-20");

        assertEquals(List.of("bills.csv line 2: amount must be more than 0"), batch.rejectedLines());
    }

    @Test
    void anAmountThatIsNotANumberIsRejected() throws IOException {
        BatchLoader.BatchData batch = loadBills("B-1,C-01,WATER,abc,2026-12-20");

        assertEquals(List.of("bills.csv line 2: amount is not a number: \"abc\""), batch.rejectedLines());
    }

    @Test
    void aBadDueDateIsRejected() throws IOException {
        BatchLoader.BatchData batch = loadBills("B-1,C-01,WATER,100,20/12/2026");

        assertEquals(List.of("bills.csv line 2: due date is not valid: \"20/12/2026\""), batch.rejectedLines());
    }
}