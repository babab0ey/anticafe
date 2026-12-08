package ru.spbgut.anticafe;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

/** Общие форматы денег, времени и перечней столиков для обоих интерфейсов. */
final class ViewText {
    /** Представление локального времени оператора. */
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("dd.MM.yy HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    /** Форматы используются как статические функции. */
    private ViewText() {}

    /** Форматирует сумму без двоичных преобразований.
     * @param value сумма в рублях
     * @return рубли с двумя знаками и символом валюты
     */
    static String money(BigDecimal value) {
        return value.toPlainString().replace('.', ',') + " ₽";
    }

    /** Показывает полные минуты и остаток секунд.
     * @param value фактическая длительность
     * @return время для оператора
     */
    static String elapsed(Duration value) {
        return String.format(Locale.ROOT, "%d мин %02d с", value.toMinutes(), value.toSecondsPart());
    }

    /** Переводит UTC в локальное календарное время.
     * @param instant момент события
     * @return локальные дата и время
     */
    static String stamp(Instant instant) {
        return STAMP.format(instant);
    }

    /** Перечисляет столики, разделяющие первое место.
     * @param tables отсортированные номера столиков
     * @return номера или прочерк для пустой выборки
     */
    static String tables(List<Integer> tables) {
        return tables.isEmpty() ? "—" : tables.stream().map(n -> "№ " + n).collect(Collectors.joining(", "));
    }

    /** Проверяет, возможно ли рассчитать все открытые счета на один момент.
     * @param ledger состояние зала
     * @param at общий момент обзора
     * @return истина, если хотя бы одна посадка оказалась позже показания часов
     */
    static boolean hasFutureVisit(Ledger ledger, Instant at) {
        return ledger.active().values().stream().anyMatch(visit -> at.isBefore(visit.start()));
    }

    /** Суммирует текущие счета на одну временную отметку.
     * @param ledger состояние зала
     * @param at общий момент расчёта
     * @return общая сумма открытых счетов
     */
    static BigDecimal outstanding(Ledger ledger, Instant at) {
        return ledger.active().values().stream().map(v -> v.amountAt(at)).reduce(Billing.ZERO, BigDecimal::add);
    }
}
