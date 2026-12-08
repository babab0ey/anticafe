package ru.spbgut.anticafe;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** Операции кассы; изменения публикуются в памяти после успешной записи. */
public final class CafeService {
    /** Журнал подтверждённых кассовых действий. */
    private static final Logger LOG = LogManager.getLogger(CafeService.class);
    /** Источник времени для посадки, счёта и текущего обзора. */
    private final Clock clock;
    /** Получатель нового состояния. */
    private final Store store;
    /** Последнее подтверждённое состояние. */
    private Ledger ledger;

    /** Восстанавливает зал из хранилища.
     * @param store долговременное хранилище
     * @param clock часы кассы
     * @throws IOException если не удалось прочитать снимок
     */
    public CafeService(Store store, Clock clock) throws IOException {
        this.clock = clock;
        this.store = store;
        ledger = store.load();
    }

    /** Возвращает состояние для чтения.
     * @return неизменяемый снимок
     */
    public synchronized Ledger state() {
        return ledger;
    }

    /** Выдаёт общий момент для расчёта всех строк текущего обзора.
     * @return показание часов UTC
     */
    public Instant now() {
        return clock.instant();
    }

    /** Меняет ставку, предлагаемую при новой посадке.
     * @param text десятичное представление тарифа
     * @throws IOException если тариф не удалось сохранить
     */
    public synchronized void setRate(String text) throws IOException {
        BigDecimal rate = Billing.parseRate(text);
        commit(new Ledger(rate, ledger.active(), ledger.archive()));
        LOG.info("Установлен тариф {}", rate);
    }

    /** Регистрирует посадку по предложенной по умолчанию ставке.
     * @param table выбранный столик
     * @throws IOException если не удалось сохранить посещение
     */
    public synchronized void open(int table) throws IOException {
        seat(table, ledger.rate());
    }

    /** Открывает счёт по цене, согласованной с конкретной компанией.
     * @param table выбранный столик
     * @param rateText цена минуты для этой посадки, с точкой или запятой
     * @return зарегистрированное посещение с зафиксированной ставкой
     * @throws IOException если не удалось сохранить посещение
     * @throws IllegalArgumentException при недопустимой цене или номере столика
     * @throws IllegalStateException если столик занят или время посадки некорректно
     */
    public synchronized Visit open(int table, String rateText) throws IOException {
        return seat(table, Billing.parseRate(rateText));
    }

    /** Проверяет столик и одной записью сохраняет визит по переданной ставке.
     * @param table номер выбранного столика
     * @param rate согласованная положительная цена минуты
     * @return сохранённое посещение
     * @throws IOException при отказе хранилища
     */
    private Visit seat(int table, BigDecimal rate) throws IOException {
        Billing.checkTable(table);
        if (ledger.active().containsKey(table)) {
            throw new IllegalStateException("Столик № " + table + " уже занят.");
        }
        Instant start = now();
        boolean conflict = ledger.archive().stream().anyMatch(r ->
                r.visit().table() == table && r.end().isAfter(start));
        if (conflict) {
            throw new IllegalStateException("Время посадки раньше прошлого закрытия. Проверьте системные часы.");
        }
        Visit visit = new Visit(table, start, rate);
        Map<Integer, Visit> active = new HashMap<>(ledger.active());
        active.put(table, visit);
        commit(new Ledger(ledger.rate(), active, ledger.archive()));
        LOG.info("Посадка за столик № {}, тариф {}", table, visit.rate());
        return visit;
    }

    /** Фиксирует оплату и освобождает столик одной операцией.
     * @param table номер занятого столика
     * @return подтверждённый счёт
     * @throws IOException если оплату не удалось сохранить
     */
    public synchronized Receipt close(int table) throws IOException {
        Billing.checkTable(table);
        Visit visit = ledger.active().get(table);
        if (visit == null) {
            throw new IllegalStateException("Столик № " + table + " уже свободен.");
        }
        Receipt receipt = new Receipt(visit, now());
        Map<Integer, Visit> active = new HashMap<>(ledger.active());
        active.remove(table);
        List<Receipt> archive = new ArrayList<>(ledger.archive());
        archive.add(receipt);
        commit(new Ledger(ledger.rate(), active, archive));
        LOG.info("Закрыт столик № {}, оплачено {} руб.", table, receipt.amount());
        return receipt;
    }

    /** Записывает снимок до изменения текущего указателя.
     * @param next подготовленное состояние
     * @throws IOException при отказе хранилища
     */
    private void commit(Ledger next) throws IOException {
        store.save(next);
        ledger = next;
    }
}
