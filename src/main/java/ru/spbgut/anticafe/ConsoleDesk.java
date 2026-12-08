package ru.spbgut.anticafe;

import java.io.*;
import java.time.Instant;
import java.util.Locale;
import java.util.stream.IntStream;
import org.apache.logging.log4j.LogManager;

/** Диалог кассира в терминале, в том числе при перенаправлении UTF-8. */
final class ConsoleDesk {
    /** Перечень поддерживаемых команд. */
    private static final String HELP = "hall | open N [цена_за_минуту] | close N | rate X | archive | help | exit";
    /** Кассовые операции. */
    private final CafeService service;
    /** Поток введённых строк. */
    private final BufferedReader input;
    /** Ответы оператору. */
    private final PrintWriter out;

    /** Связывает диалог с кассой и потоками.
     * @param service кассовая служба
     * @param input ввод команд
     * @param out вывод результатов
     */
    ConsoleDesk(CafeService service, BufferedReader input, PrintWriter out) {
        this.service = service;
        this.input = input;
        this.out = out;
    }

    /** Обрабатывает строки до команды exit или конца потока.
     * @throws IOException при ошибке чтения терминала
     */
    void run() throws IOException {
        out.println("Антикафе. Команды: " + HELP);
        String line;
        while ((line = input.readLine()) != null) {
            String command = line.strip();
            if (command.equalsIgnoreCase("exit")) {
                break;
            }
            if (!command.isEmpty()) {
                execute(command);
            }
        }
    }

    /** Выполняет одну команду и сообщает о восстановимой ошибке.
     * @param line непустая строка пользователя
     */
    private void execute(String line) {
        String[] args = line.split("\\s+");
        String command = args[0].toLowerCase(Locale.ROOT);
        try {
            switch (command) {
                case "open" -> open(args);
                case "close" -> {
                    Receipt receipt = service.close(number(argument(args)));
                    out.println("Оплачено: " + ViewText.money(receipt.amount()));
                }
                case "rate" -> {
                    service.setRate(argument(args));
                    out.println("Тариф по умолчанию: " + ViewText.money(service.state().rate()));
                }
                case "hall", "archive", "help" -> show(command, args.length);
                default -> throw new IllegalArgumentException("Неизвестная команда. " + HELP);
            }
        } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
            out.println("Ошибка: " + ex.getMessage());
            LogManager.getLogger(ConsoleDesk.class).warn("Команда отклонена: {}", ex.getMessage());
        }
    }

    /** Открывает счёт по указанной цене или по сохранённому тарифу.
     * @param args команда, номер столика и необязательная цена минуты
     * @throws IOException если посадку не удалось сохранить
     */
    private void open(String[] args) throws IOException {
        if (args.length < 2 || args.length > 3) {
            throw new IllegalArgumentException("Введите open N или open N цена_за_минуту.");
        }
        int table = number(args[1]);
        String rate = args.length == 3 ? args[2] : service.state().rate().toPlainString();
        Visit visit = service.open(table, rate);
        out.println("Посадка зарегистрирована, столик № " + table + ". Цена за минуту: "
                + ViewText.money(visit.rate()));
    }

    /** Проверяет наличие ровно одного аргумента команды.
     * @param args слова введённой команды
     * @return второй элемент массива
     */
    private static String argument(String[] args) {
        if (args.length != 2) {
            throw new IllegalArgumentException("Команде нужен один аргумент. " + HELP);
        }
        return args[1];
    }

    /** Читает номер столика из команды.
     * @param text введённый номер
     * @return целое число
     */
    private static int number(String text) {
        try {
            int table = Integer.parseInt(text);
            Billing.checkTable(table);
            return table;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Номер столика должен быть целым числом.", ex);
        }
    }

    /** Выводит запрошенную справку или сводку.
     * @param command имя команды
     * @param words число слов
     */
    private void show(String command, int words) {
        if (words != 1) {
            throw new IllegalArgumentException("У этой команды нет аргументов.");
        }
        switch (command) {
            case "hall" -> hall();
            case "archive" -> archive();
            default -> out.println(HELP);
        }
    }

    /** Выводит десять столиков и общий долг на одну временную отметку. */
    private void hall() {
        Ledger state = service.state();
        Instant now = service.now();
        boolean timeError = ViewText.hasFutureVisit(state, now);
        String total = timeError ? "—" : ViewText.money(ViewText.outstanding(state, now));
        out.println("Тариф по умолчанию: " + ViewText.money(state.rate()) + "/мин");
        IntStream.rangeClosed(1, Billing.TABLES).forEach(table ->
                out.println("№ " + table + " — " + tableDetails(state.active().get(table), now)));
        out.println("Всего к оплате: " + total);
        if (timeError) out.println(Billing.CLOCK_ERROR);
    }

    /** Формирует строку одного столика, включая диагностику недоступного счёта.
     * @param visit текущее посещение или null, если столик свободен
     * @param now момент обзора зала
     * @return состояние места для вывода в терминал
     */
    private static String tableDetails(Visit visit, Instant now) {
        if (visit == null) return "свободен";
        String rate = "тариф " + ViewText.money(visit.rate()) + "/мин";
        if (now.isBefore(visit.start())) return "занят, сбой часов, " + rate + ", к оплате —";
        return "занят, " + ViewText.elapsed(Billing.elapsed(visit.start(), now))
                + ", " + rate + ", к оплате " + ViewText.money(visit.amountAt(now));
    }

    /** Выводит итоги только по закрытым счетам. */
    private void archive() {
        ArchiveStats stats = ArchiveStats.from(service.state().archive());
        out.println("Закрытых посещений: " + stats.count() + " | Выручка: " + ViewText.money(stats.revenue()));
        out.println("Среднее время: " + (stats.count() == 0 ? "—" : ViewText.elapsed(stats.average())));
        out.println("Чаще выбирают: " + ViewText.tables(stats.popular()));
        out.println("Лидеры по выручке: " + ViewText.tables(stats.profitable()));
    }
}
