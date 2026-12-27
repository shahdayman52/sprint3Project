package com.shahn.reminders.domain;

import java.util.Locale;
import java.util.Optional;

/** Biller-specific grace periods and late fees in piastres. */
public enum Biller {
    ELECTRICITY("Electricity", 3, 3_000),
    WATER("Water", 5, 1_500),
    GAS("Gas", 3, 2_000),
    INTERNET("Internet", 0, 2_500),
    MOBILE("Mobile", 0, 1_000);

    private final String displayName;
    private final int graceDays;
    private final long lateFeePiastres;

    Biller(String displayName, int graceDays, long lateFeePiastres) {
        this.displayName = displayName;
        this.graceDays = graceDays;
        this.lateFeePiastres = lateFeePiastres;
    }

    public String displayName() {
        return displayName;
    }

    public int graceDays() {
        return graceDays;
    }

    public long lateFeePiastres() {
        return lateFeePiastres;
    }

    public static Optional<Biller> fromCode(String code) {
        if (code == null) {
            return Optional.empty();
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        for (Biller biller : values()) {
            if (biller.name().equals(normalized)) {
                return Optional.of(biller);
            }
        }
        return Optional.empty();
    }
}
