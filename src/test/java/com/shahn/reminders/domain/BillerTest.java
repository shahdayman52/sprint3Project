package com.shahn.reminders.domain;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BillerTest {
    @ParameterizedTest
    @CsvSource({
            "ELECTRICITY, Electricity, 3, 3000",
            "WATER, Water, 5, 1500",
            "GAS, Gas, 3, 2000",
            "INTERNET, Internet, 0, 2500",
            "MOBILE, Mobile, 0, 1000"
    })
    void usesTheRulesForEachBiller(Biller biller, String name, int graceDays, long lateFee) {
        assertEquals(Optional.of(biller), Biller.fromCode(biller.name()));
        assertEquals(name, biller.displayName());
        assertEquals(graceDays, biller.graceDays());
        assertEquals(lateFee, biller.lateFeePiastres());
    }

    @ParameterizedTest
    @ValueSource(strings = {"electricity ", " eLeCtRiCiTy "})
    void trimsAndIgnoresCase(String code) {
        assertEquals(Optional.of(Biller.ELECTRICITY), Biller.fromCode(code));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"ELECTRICTY", "   "})
    void returnsEmptyForMissingOrUnknownCodes(String code) {
        assertEquals(Optional.empty(), Biller.fromCode(code));
    }
}
