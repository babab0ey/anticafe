package ru.spbgut.anticafe;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/** Сводка по закрытым счетам, включая все столики с равным максимумом.
 * @param count количество закрытых посещений
 * @param revenue выручка в рублях
 * @param average среднее фактическое время посещения
 * @param popular номера лидеров по количеству посещений
 * @param profitable номера лидеров по выручке
 */
public record ArchiveStats(int count, BigDecimal revenue, Duration average,
                           List<Integer> popular, List<Integer> profitable) {
    /** Агрегирует завершённые посещения по номеру столика.
     * @param receipts закрытые счета
     * @return сводка с упорядоченными списками лидеров
     */
    public static ArchiveStats from(List<Receipt> receipts) {
        var counts = receipts.stream().collect(Collectors.groupingBy(
                r -> r.visit().table(), Collectors.counting()));
        var amounts = receipts.stream().collect(Collectors.groupingBy(
                r -> r.visit().table(), Collectors.reducing(Billing.ZERO, Receipt::amount, BigDecimal::add)));
        BigDecimal total = amounts.values().stream().reduce(Billing.ZERO, BigDecimal::add);
        Duration time = receipts.stream().map(Receipt::elapsed).reduce(Duration.ZERO, Duration::plus);
        Duration average = receipts.isEmpty() ? Duration.ZERO : time.dividedBy(receipts.size());
        return new ArchiveStats(receipts.size(), total, average, leaders(counts), leaders(amounts));
    }

    /** Возвращает все номера, значение которых совпадает с максимумом.
     * @param values значение показателя по каждому посещённому столику
     * @param <T> сравнимое значение показателя
     * @return номера по возрастанию, для пустого архива список пуст
     */
    private static <T extends Comparable<T>> List<Integer> leaders(Map<Integer, T> values) {
        if (values.isEmpty()) {
            return List.of();
        }
        T max = Collections.max(values.values());
        return values.entrySet().stream().filter(e -> e.getValue().compareTo(max) == 0)
                .map(Map.Entry::getKey).sorted().toList();
    }
}
