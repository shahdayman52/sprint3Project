package com.shahn.reminders.io;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

import com.shahn.reminders.domain.Bill;
import com.shahn.reminders.domain.Customer;
import com.shahn.reminders.domain.Payment;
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

    /** TODO Part 2 (Ziad): a broken bill line is recorded in rejectedLines, and the loading goes on. */
    public static BatchData load(Path dataFolder) throws IOException {
        throw new UnsupportedOperationException("TODO Part 2");
    }
}
