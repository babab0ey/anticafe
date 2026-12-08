package ru.spbgut.anticafe;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.*;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import static org.junit.jupiter.api.Assertions.*;

class FileStoreTest {
    @TempDir Path directory;

    @Test
    void restoresActiveArchiveAndRateAcrossRestarts() throws Exception {
        var time = new Fixtures.Time();
        Ledger expected;
        try (var store = FileStore.open(directory)) {
            var service = new CafeService(store, time);
            service.open(2); time.seconds(70); service.close(2);
            service.setRate("3.15"); service.open(10);
            expected = service.state();
        }
        try (var reopened = FileStore.open(directory)) {
            assertEquals(expected, new CafeService(reopened, time).state());
        }
    }

    @Test
    void oldSnapshotAndIndividualPricesSurviveAnotherRestart() throws IOException {
        Files.writeString(directory.resolve("ledger.tsv"), String.join("\n",
                "ANTICAFE\t1", "RATE\t2.50",
                "OPEN\t2\t2026-11-24T11:59:00Z\t1.75",
                "PAID\t1\t2026-11-24T11:55:00Z\t2.50\t2026-11-24T11:56:00Z",
                "END\t1\t1"));
        var time = new Fixtures.Time();
        try (var store = FileStore.open(directory)) {
            var service = new CafeService(store, time);
            service.open(7, "4,25");
            time.seconds(10);
            assertEquals(new BigDecimal("3.50"), service.close(2).amount());
        }
        try (var store = FileStore.open(directory)) {
            Ledger ledger = store.load();
            assertEquals(Billing.DEFAULT_RATE, ledger.rate());
            assertEquals(new BigDecimal("4.25"), ledger.active().get(7).rate());
            assertEquals(new BigDecimal("6.00"), ArchiveStats.from(ledger.archive()).revenue());
            assertEquals(2, ledger.archive().size());
        }
    }

    @Test
    void grantsExclusiveAccessUntilClose() throws IOException {
        try (var first = FileStore.open(directory)) {
            assertThrows(IOException.class, () -> FileStore.open(directory));
            assertEquals(Ledger.empty(), first.load());
        }
        try (var next = FileStore.open(directory)) {
            assertEquals(Ledger.empty(), next.load());
        }
    }

    @Test
    void reportsDirectoryWhereFileIsExpected() throws IOException {
        Files.createDirectory(directory.resolve("ledger.tsv"));
        try (var store = FileStore.open(directory)) {
            assertThrows(IOException.class, store::load);
        }
    }

    @ParameterizedTest @MethodSource("invalidSnapshots")
    void corruptionFailsWithoutRewritingOriginal(String data) throws IOException {
        Path file = directory.resolve("ledger.tsv");
        Files.writeString(file, data);
        try (var store = FileStore.open(directory)) {
            assertThrows(IOException.class, store::load);
        }
        assertEquals(data, Files.readString(file));
    }

    static Stream<String> invalidSnapshots() {
        String h = "ANTICAFE\t1\nRATE\t2.50\n";
        String o = "OPEN\t1\t2026-11-24T12:00:00Z\t2.50\n";
        String paid = "PAID\t1\t2026-11-24T12:00:00Z\t2.50\t2026-11-24T12:01:00Z\n";
        return Stream.of("", "ANTICAFE\t9", "ANTICAFE\t1\nRATE\t0\nEND\t0\t0",
                h + o, h + o + "END\t0\t0", h + o + o + "END\t2\t0",
                h + "OTHER\nEND\t0\t0", h + o + paid + "END\t1\t1",
                h + "PAID\t3\t2026-11-24T12:00:00Z\t2.50\t2026-11-23T12:00:00Z\nEND\t0\t1",
                h + "OPEN\t11\t2026-11-24T12:00:00Z\t2.50\nEND\t1\t0",
                h + "END\t0\t0\norphan");
    }
}
