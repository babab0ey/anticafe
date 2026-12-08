package ru.spbgut.anticafe;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class CafeServiceTest {
    private final Fixtures.Time clock = new Fixtures.Time();
    private final Fixtures.Memory store = new Fixtures.Memory();
    private CafeService cafe;

    @BeforeEach void start() throws IOException { cafe = new CafeService(store, clock); }

    @Test
    void emptyHallAndArchiveHaveNoLeaders() {
        var stats = ArchiveStats.from(cafe.state().archive());
        assertTrue(cafe.state().active().isEmpty());
        assertEquals(Billing.ZERO, stats.revenue());
        assertEquals(Duration.ZERO, stats.average());
        assertTrue(stats.popular().isEmpty() && stats.profitable().isEmpty());
    }

    @ParameterizedTest @ValueSource(ints = {0, 11, -1})
    void rejectsTablesOutsideHall(int table) {
        assertThrows(IllegalArgumentException.class, () -> cafe.open(table));
        assertThrows(IllegalArgumentException.class, () -> cafe.close(table));
    }

    @Test
    void allTenCanBeOccupiedAndListed() throws IOException {
        for (int n = 1; n <= Billing.TABLES; n++) cafe.open(n);
        clock.seconds(1);
        assertEquals(10, cafe.state().active().size());
        assertEquals(new BigDecimal("25.00"), ViewText.outstanding(cafe.state(), cafe.now()));
    }

    @Test
    void doubleOpenAndDoubleCloseLeaveOneReceipt() throws IOException {
        cafe.open(1);
        assertThrows(IllegalStateException.class, () -> cafe.open(1));
        cafe.close(1);
        assertThrows(IllegalStateException.class, () -> cafe.close(1));
        assertEquals(1, cafe.state().archive().size());
    }

    @Test
    void tariffIsFixedForTheOpenVisit() throws IOException {
        cafe.open(2);
        cafe.setRate("4,00");
        clock.seconds(60);
        cafe.open(7);
        clock.seconds(90);
        assertEquals(new BigDecimal("9.00"), ViewText.outstanding(cafe.state(), cafe.now()));
        assertEquals(new BigDecimal("5.00"), cafe.close(2).amount());
        assertEquals(new BigDecimal("4.00"), cafe.close(7).amount());
    }

    @Test
    void individualPriceAppliesToOneCompanyAndArchivesOnlyOnPayment() throws IOException {
        cafe.setRate("3");
        Visit first = cafe.open(2, "4,25");
        cafe.open(7);
        clock.seconds(70);
        assertEquals(new BigDecimal("4.25"), first.rate());
        assertEquals(new BigDecimal("14.50"), ViewText.outstanding(cafe.state(), cafe.now()));
        assertEquals(0, ArchiveStats.from(cafe.state().archive()).count());
        assertEquals(new BigDecimal("8.50"), cafe.close(2).amount());
        cafe.open(2, "1.10");
        var archive = ArchiveStats.from(cafe.state().archive());
        assertEquals(1, archive.count());
        assertEquals(new BigDecimal("8.50"), archive.revenue());
        assertEquals(Duration.ofSeconds(70), archive.average());
        assertEquals(List.of(2), archive.popular());
        assertEquals(List.of(2), archive.profitable());
        assertEquals(new BigDecimal("3.00"), cafe.state().rate());
        assertEquals(new BigDecimal("3.00"), cafe.state().active().get(7).rate());
        assertEquals(new BigDecimal("1.10"), cafe.state().active().get(2).rate());
    }

    @Test
    void rejectedIndividualPricesAndBusyTablesKeepTheOriginalState() throws IOException {
        cafe.open(2, "5");
        Ledger before = cafe.state();
        assertThrows(IllegalArgumentException.class, () -> cafe.open(7, "0"));
        assertThrows(IllegalArgumentException.class, () -> cafe.open(7, "2,001"));
        assertThrows(IllegalStateException.class, () -> cafe.open(2, "7"));
        assertSame(before, cafe.state());
        assertSame(before, store.saved);
    }

    @Test
    void failedIndividualSeatingCanBeRetriedWithAnotherPrice() throws IOException {
        Ledger before = cafe.state();
        store.fail = true;
        assertThrows(IOException.class, () -> cafe.open(7, "4.25"));
        assertSame(before, cafe.state());
        store.fail = false;
        assertEquals(new BigDecimal("3.15"), cafe.open(7, "3,15").rate());
        assertEquals(Billing.DEFAULT_RATE, store.saved.rate());
        assertTrue(store.saved.archive().isEmpty());
    }

    @Test
    void archiveSeparatesPopularityAndRevenue() throws IOException {
        cafe.open(2); clock.seconds(30); cafe.close(2);
        cafe.open(2); clock.seconds(60); cafe.close(2);
        cafe.open(7); clock.seconds(360); cafe.close(7);
        cafe.open(1);
        var stats = ArchiveStats.from(cafe.state().archive());
        assertEquals(new BigDecimal("17.50"), stats.revenue());
        assertEquals(Duration.ofSeconds(120), stats.average());
        assertEquals(List.of(2), stats.popular());
        assertEquals(List.of(7), stats.profitable());
        assertEquals(3, stats.count());
    }

    @Test
    void bothRankingsPreserveTiesInNumericOrder() throws IOException {
        cafe.open(7); cafe.open(2); clock.seconds(42);
        cafe.close(7); cafe.close(2);
        var stats = ArchiveStats.from(cafe.state().archive());
        assertEquals(List.of(2, 7), stats.popular());
        assertEquals(List.of(2, 7), stats.profitable());
        assertEquals(Duration.ofSeconds(42), stats.average());
    }

    @Test
    void zeroLengthVisitCostsZeroButCountsAsAVisit() throws IOException {
        cafe.open(3);
        assertEquals(Billing.ZERO, cafe.close(3).amount());
        assertEquals(List.of(3), ArchiveStats.from(cafe.state().archive()).popular());
    }

    @Test
    void unpaidVisitsStayOutOfRevenue() throws IOException {
        cafe.open(2); clock.seconds(150);
        assertEquals(new BigDecimal("7.50"), ViewText.outstanding(cafe.state(), cafe.now()));
        assertEquals(Billing.ZERO, ArchiveStats.from(cafe.state().archive()).revenue());
    }

    @Test
    void clockRollbackKeepsTheVisitOpen() throws IOException {
        cafe.open(4); clock.seconds(-10);
        assertThrows(IllegalStateException.class, () -> cafe.close(4));
        assertThrows(IllegalStateException.class, () -> ViewText.outstanding(cafe.state(), cafe.now()));
        assertTrue(cafe.state().active().containsKey(4));
        assertTrue(cafe.state().archive().isEmpty());
    }

    @Test
    void rollbackCannotOverlapPreviousVisit() throws IOException {
        cafe.open(4); clock.seconds(60); cafe.close(4); clock.seconds(30);
        assertThrows(IllegalStateException.class, () -> cafe.open(4));
        assertTrue(cafe.state().active().isEmpty());
    }

    @Test
    void failedWriteRollsBackAllThreeCommandsAndCanBeRetried() throws IOException {
        cafe.open(3);
        Ledger before = cafe.state();
        store.fail = true;
        assertThrows(IOException.class, () -> cafe.close(3));
        assertThrows(IOException.class, () -> cafe.open(4));
        assertThrows(IOException.class, () -> cafe.setRate("7"));
        assertSame(before, cafe.state());
        assertSame(before, store.saved);
        store.fail = false;
        cafe.close(3);
        assertEquals(1, cafe.state().archive().size());
    }

    @Test
    void crossesMidnightAndWinterClockChangeUsingInstants() {
        var in = Instant.parse("2026-10-24T22:55:00Z");
        var out = Instant.parse("2026-10-25T02:05:00Z");
        var receipt = new Receipt(new Visit(1, in, Billing.DEFAULT_RATE), out);
        assertEquals(Duration.ofMinutes(190), receipt.elapsed());
        assertEquals(new BigDecimal("475.00"), receipt.amount());
    }
}
