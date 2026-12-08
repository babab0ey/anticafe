package ru.spbgut.anticafe;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;

/** Посадка одной компании и ставка, принятая при открытии счёта.
 * @param table номер столика
 * @param start время посадки в UTC
 * @param rate рубли за минуту на всю компанию
 */
public record Visit(int table, Instant start, BigDecimal rate) {
    /** Проверяет столик, момент посадки и тариф.
     * @param table номер столика от 1 до 10
     * @param start момент посадки
     * @param rate ставка при посадке
     */
    public Visit {
        Billing.checkTable(table);
        Objects.requireNonNull(start);
        rate = Billing.validRate(rate);
    }

    /** Рассчитывает счёт на заданный момент.
     * @param at время расчёта
     * @return сумма в рублях
     */
    public BigDecimal amountAt(Instant at) {
        long minutes = Billing.minutes(Billing.elapsed(start, at));
        return rate.multiply(BigDecimal.valueOf(minutes));
    }
}
