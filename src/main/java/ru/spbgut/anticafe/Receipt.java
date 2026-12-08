package ru.spbgut.anticafe;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;

/** Закрытый счёт, из которого воспроизводятся длительность и сумма.
 * @param visit исходные условия посещения
 * @param end момент закрытия
 */
public record Receipt(Visit visit, Instant end) {
    /** Проверяет порядок временных отметок.
     * @param visit закрываемое посещение
     * @param end время освобождения столика
     */
    public Receipt {
        Billing.elapsed(visit.start(), end);
    }

    /** Возвращает фактическое время пребывания.
     * @return длительность до округления
     */
    public Duration elapsed() {
        return Billing.elapsed(visit.start(), end);
    }

    /** Рассчитывает оплаченную сумму по зафиксированному тарифу.
     * @return сумма закрытого счёта
     */
    public BigDecimal amount() {
        return visit.amountAt(end);
    }
}
