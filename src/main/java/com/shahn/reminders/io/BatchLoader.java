package com.shahn.reminders.io;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

import com.shahn.reminders.domain.Bill;
import com.shahn.reminders.domain.Biller;
import com.shahn.reminders.domain.Customer;
import com.shahn.reminders.domain.Payment;
import com.shahn.reminders.repo.InMemoryRepository;
import com.shahn.reminders.repo.Repository;

/** Loads customers.csv, bills.csv and payments.csv from the data folder into repositories. */
public final class BatchLoader {

    private BatchLoader() {
    }

    /**
     * Everything the batch needs. payments is keyed by billId. linesRead counts every bill line, rejected ones
     * included. A rejected line reads "bills.csv line N: reason".
     */
    public record BatchData(Repository<Customer, String> customers, Repository<Bill, String> bills,
                            Repository<Payment, String> payments, int linesRead, List<String> rejectedLines) {
    }

    /** Reads the three files. A broken bill line is recorded in rejectedLines, and the loading goes on. */
    public static BatchData load(Path dataFolder) throws IOException {
        Repository<Customer, String> customers = new InMemoryRepository<>(Customer::customerId);
        for (CsvFiles.Row row : CsvFiles.read(dataFolder.resolve("customers.csv"))) {
            customers.save(new Customer(row.get(0), row.get(1), row.get(2), Boolean.parseBoolean(row.get(3))));
        }

        Repository<Payment, String> payments = new InMemoryRepository<>(Payment::billId);
        for (CsvFiles.Row row : CsvFiles.read(dataFolder.resolve("payments.csv"))) {
            payments.save(new Payment(row.get(0), LocalDate.parse(row.get(1)), Long.parseLong(row.get(2)), row.get(3)));
        }

        Repository<Bill, String> bills = new InMemoryRepository<>(Bill::billId);
        List<String> rejectedLines = new ArrayList<>();
        List<CsvFiles.Row> billRows = CsvFiles.read(dataFolder.resolve("bills.csv"));
        for (CsvFiles.Row row : billRows) {
            try {
                bills.save(toBill(row));
            } catch (IllegalArgumentException e) {
                rejectedLines.add("bills.csv line %d: %s".formatted(row.lineNumber(), e.getMessage()));
            }
        }

        return new BatchData(customers, bills, payments, billRows.size(), List.copyOf(rejectedLines));
    }

    /** Turns one line into a Bill, or throws an IllegalArgumentException whose message says what is wrong. */
    private static Bill toBill(CsvFiles.Row row) {
        String code = row.get(2);
        Biller biller = Biller.fromCode(code)
                .orElseThrow(() -> new IllegalArgumentException("unknown biller \"" + code + "\""));
        return new Bill(row.get(0), row.get(1), biller, parseAmount(row.get(3)), parseDate(row.get(4)));
    }

    private static long parseAmount(String text) {
        try {
            return Long.parseLong(text);
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("amount is not a number: \"" + text + "\"", e);
        }
    }

    private static LocalDate parseDate(String text) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("due date is not valid: \"" + text + "\"", e);
        }
    }
}