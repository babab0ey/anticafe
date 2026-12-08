package ru.spbgut.anticafe;

import java.io.IOException;
import java.time.*;

final class Fixtures {
    static final Instant ORIGIN = Instant.parse("2026-11-24T12:00:00Z");

    static final class Time extends Clock {
        Instant at = ORIGIN;
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(at, zone); }
        @Override public Instant instant() { return at; }
        void seconds(long offset) { at = ORIGIN.plusSeconds(offset); }
    }

    static final class Memory implements Store {
        Ledger saved = Ledger.empty();
        boolean fail;
        @Override public Ledger load() { return saved; }
        @Override public void save(Ledger ledger) throws IOException {
            if (fail) throw new IOException("Тестовый отказ записи");
            saved = ledger;
        }
    }
}
