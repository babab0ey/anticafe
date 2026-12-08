package ru.spbgut.anticafe;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;

/** Правила нумерации столиков, проверки тарифа и поминутной оплаты. */
public final class Billing {
    /** Количество столиков в зале. */
    public static final int TABLES = 10;
    /** Начальный тариф в рублях за минуту на один столик. */
    public static final BigDecimal DEFAULT_RATE = new BigDecimal("2.50");
    /** Нулевая сумма с точностью до копеек. */
    public static final BigDecimal ZERO = new BigDecimal("0.00");
    /** Сообщение о переводе часов за начало активного посещения. */
    static final String CLOCK_ERROR = "Время расчёта раньше посадки. Проверьте системные часы.";

    /** Все операции класса доступны без экземпляра. */
    private Billing() {}

    /** Проверяет, что столик входит в план зала.
     * @param table номер столика
     */
    public static void checkTable(int table) {
        if (table < 1 || table > TABLES) {
            throw new IllegalArgumentException("Выберите столик от 1 до 10.");
        }
    }

    /** Читает положительную десятичную ставку с запятой или точкой.
     * @param text ставка в рублях
     * @return тариф с двумя десятичными знаками
     */
    public static BigDecimal parseRate(String text) {
        String value = text.strip().replace(',', '.');
        if (!value.matches("[0-9]+(?:\\.[0-9]{1,2})?")) {
            throw new IllegalArgumentException("Введите тариф в рублях, например 2,50.");
        }
        return validRate(new BigDecimal(value));
    }

    /** Нормализует денежное значение и проверяет положительный знак.
     * @param rate тариф в рублях
     * @return тариф с точностью до копеек
     */
    public static BigDecimal validRate(BigDecimal rate) {
        if (rate.signum() <= 0) {
            throw new IllegalArgumentException("Тариф должен быть больше нуля.");
        }
        try {
            return rate.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException ex) {
            throw new IllegalArgumentException("Укажите тариф с точностью до копеек.", ex);
        }
    }

    /** Измеряет длительность и обнаруживает обратный ход часов.
     * @param start начало посещения
     * @param end момент расчёта
     * @return фактическая неотрицательная длительность
     */
    public static Duration elapsed(Instant start, Instant end) {
        if (end.isBefore(start)) {
            throw new IllegalStateException(CLOCK_ERROR);
        }
        return Duration.between(start, end);
    }

    /** Округляет каждую начатую минуту вверх, сохраняя точный ноль.
     * @param duration фактическая длительность
     * @return количество оплачиваемых минут
     */
    public static long minutes(Duration duration) {
        if (duration.isNegative()) {
            throw new IllegalArgumentException("Длительность не может быть отрицательной.");
        }
        long whole = duration.toMinutes();
        return duration.minusMinutes(whole).isZero() ? whole : whole + 1;
    }
}
