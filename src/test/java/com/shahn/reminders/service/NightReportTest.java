package com.shahn.reminders.service;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

public class NightReportTest {
    @Test
    void egpFormatsPiastres() {
        assertEquals("0.05", NightReport.egp(5));
        assertEquals("125.00", NightReport.egp(12500));
    }

    @Test
    void printLayout() {
        var report = new NightReport(LocalDate.of(2026, 12, 20), 26,
                List.of("line a", "line b"),
                7, 3, 4, 3, 3, 4, 7, 12500, Duration.ofMillis(203));

        assertEquals("""
                Shahn night report · 2026-12-20
                Lines read: 26 · Rejected lines: 2
                Paid 7 · Paid late 3 · Due soon 4 · Overdue 3 · Skipped 3 · Not due 4
                Reminders sent: 7 · Late fees: 125.00 EGP
                Biller checks took 203 ms""", report.print());
    }
}
