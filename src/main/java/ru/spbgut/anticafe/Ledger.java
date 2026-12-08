package ru.spbgut.anticafe;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Неизменяемое состояние кассы после подтверждённой операции.
 * @param rate действующий тариф для новых компаний
 * @param active открытые посещения по номеру столика
 * @param archive закрытые счета в порядке регистрации
 */
public record Ledger(BigDecimal rate, Map<Integer, Visit> active, List<Receipt> archive) {
    /** Копирует коллекции, чтобы интерфейсы не могли менять состояние кассы.
     * @param rate ставка для новых посещений
     * @param active открытые посещения по номеру столика
     * @param archive архив в порядке закрытия
     */
    public Ledger {
        rate = Billing.validRate(rate);
        active = Map.copyOf(active);
        archive = List.copyOf(archive);
        active.forEach((table, visit) -> {
            if (table.intValue() != visit.table()) {
                throw new IllegalArgumentException("Номер столика в записи не совпадает с ключом.");
            }
        });
    }

    /** Создаёт зал перед первой операцией.
     * @return начальное состояние с десятью свободными столиками
     */
    public static Ledger empty() {
        return new Ledger(Billing.DEFAULT_RATE, Map.of(), List.of());
    }
}
