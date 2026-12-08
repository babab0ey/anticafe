package ru.spbgut.anticafe;

import java.math.BigDecimal;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import static org.junit.jupiter.api.Assertions.*;

class BillingTest {
    @ParameterizedTest
    @CsvSource({"0,0", "1,1", "59999999999,1", "60000000000,1", "60000000001,2", "70000000000,2", "120000000000,2"})
    void billsOnlyStartedMinutes(long nanos, long expected) {
        assertEquals(expected, Billing.minutes(Duration.ofNanos(nanos)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-2", "0,001", "1.234", "NaN", "", "2e3", "1,2.3", "abc"})
    void rejectsInvalidRates(String input) {
        assertThrows(IllegalArgumentException.class, () -> Billing.parseRate(input));
    }

    @ParameterizedTest
    @ValueSource(strings = {"2,5", " 2.50 ", "02.5"})
    void acceptsDecimalSeparators(String input) {
        assertEquals(new BigDecimal("2.50"), Billing.parseRate(input));
    }

    @Test
    void moneyIsExactToTheKopeck() {
        var visit = new Visit(10, Fixtures.ORIGIN, Billing.parseRate("0.10"));
        assertEquals(new BigDecimal("0.30"), visit.amountAt(Fixtures.ORIGIN.plusSeconds(121)));
    }

    @Test
    void rejectsNegativeDuration() {
        assertThrows(IllegalArgumentException.class, () -> Billing.minutes(Duration.ofNanos(-1)));
    }
}
