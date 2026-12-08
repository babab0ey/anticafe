package ru.spbgut.anticafe;

import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

/** Записывает и проверяет версию, структуру и хронологию строк снимка. */
final class LedgerCodec {
    /** Сигнатура и версия текстового формата. */
    private static final String HEADER = "ANTICAFE\t1";

    /** Экземпляр кодека не хранит состояния. */
    private LedgerCodec() {}

    /** Сериализует состояние в воспроизводимом порядке.
     * @param ledger сохраняемое состояние
     * @return строки без завершающих переводов строки
     */
    static List<String> lines(Ledger ledger) {
        List<String> result = new ArrayList<>();
        result.add(HEADER);
        result.add("RATE\t" + ledger.rate().toPlainString());
        ledger.active().values().stream().sorted(Comparator.comparingInt(Visit::table))
                .forEach(visit -> result.add("OPEN\t" + fields(visit)));
        ledger.archive().forEach(r -> result.add("PAID\t" + fields(r.visit()) + "\t" + r.end()));
        // Контроль числа записей обнаруживает в том числе обрыв по границе строк.
        result.add("END\t" + ledger.active().size() + "\t" + ledger.archive().size());
        return result;
    }

    /** Кодирует общие поля открытой и закрытой записи.
     * @param visit посещение компании
     * @return три поля с табуляцией
     */
    private static String fields(Visit visit) {
        return visit.table() + "\t" + visit.start() + "\t" + visit.rate().toPlainString();
    }

    /** Читает снимок; первая ошибка прерывает загрузку всего файла.
     * @param reader источник UTF-8
     * @return проверенное состояние
     * @throws IOException при ошибке чтения или несогласованности полей
     */
    static Ledger read(BufferedReader reader) throws IOException {
        if (!HEADER.equals(reader.readLine())) {
            throw new IOException("Неизвестный формат или повреждён заголовок снимка.");
        }
        Map<Integer, Visit> active = new HashMap<>();
        List<Receipt> archive = new ArrayList<>();
        int lineNumber = 2;
        try {
            BigDecimal rate = readRate(reader.readLine());
            String line;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (line.startsWith("END\t")) {
                    checkEnd(line, active.size(), archive.size(), reader);
                    checkOrder(active, archive);
                    return new Ledger(rate, active, archive);
                }
                readVisit(line.split("\t", -1), active, archive);
            }
            throw new IllegalArgumentException("Отсутствует завершающая запись END.");
        } catch (RuntimeException ex) {
            throw new IOException("Некорректный снимок, строка " + lineNumber + ". " + ex.getMessage(), ex);
        }
    }

    /** Читает действующую ставку из второй строки.
     * @param line строка тарифа
     * @return положительная ставка
     */
    private static BigDecimal readRate(String line) {
        if (line == null || !line.startsWith("RATE\t")) {
            throw new IllegalArgumentException("Отсутствует запись RATE.");
        }
        return Billing.parseRate(line.substring(5));
    }

    /** Добавляет распознанную запись в соответствующую коллекцию.
     * @param parts поля строки
     * @param active открытые посещения
     * @param archive закрытые счета
     */
    private static void readVisit(String[] parts, Map<Integer, Visit> active, List<Receipt> archive) {
        boolean open = parts[0].equals("OPEN") && parts.length == 4;
        boolean paid = parts[0].equals("PAID") && parts.length == 5;
        if (!open && !paid) {
            throw new IllegalArgumentException("Неизвестная или неполная запись посещения.");
        }
        Visit visit = new Visit(Integer.parseInt(parts[1]), Instant.parse(parts[2]), Billing.parseRate(parts[3]));
        if (paid) {
            archive.add(new Receipt(visit, Instant.parse(parts[4])));
        } else if (active.putIfAbsent(visit.table(), visit) != null) {
            throw new IllegalArgumentException("Две открытые записи за одним столиком.");
        }
    }

    /** Сверяет счётчики и проверяет физический конец файла.
     * @param line завершающая строка
     * @param active число открытых посещений
     * @param paid число оплаченных счетов
     * @param reader поток после завершающей строки
     * @throws IOException при ошибке чтения
     */
    private static void checkEnd(String line, int active, int paid, BufferedReader reader) throws IOException {
        if (!line.equals("END\t" + active + "\t" + paid) || reader.readLine() != null) {
            throw new IllegalArgumentException("Число записей или конец файла не совпадает с END.");
        }
    }

    /** Выявляет пересечения посещений одного столика.
     * @param active открытые посещения
     * @param archive архив в порядке закрытия
     */
    private static void checkOrder(Map<Integer, Visit> active, List<Receipt> archive) {
        Map<Integer, Instant> lastEnd = new HashMap<>();
        archive.forEach(receipt -> {
            Visit visit = receipt.visit();
            checkStart(visit, lastEnd.get(visit.table()));
            lastEnd.put(visit.table(), receipt.end());
        });
        active.forEach((table, visit) -> checkStart(visit, lastEnd.get(table)));
    }

    /** Сопоставляет начало визита с предыдущим освобождением столика.
     * @param visit проверяемый визит
     * @param previousEnd предыдущее закрытие либо null
     */
    private static void checkStart(Visit visit, Instant previousEnd) {
        if (previousEnd != null && visit.start().isBefore(previousEnd)) {
            throw new IllegalArgumentException("Пересечение посещений столика № " + visit.table() + ".");
        }
    }
}
