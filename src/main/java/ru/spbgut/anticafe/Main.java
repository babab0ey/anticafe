package ru.spbgut.anticafe;

import java.io.*;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import javafx.application.Application;
import org.apache.logging.log4j.LogManager;

/** Точка входа исполняемого JAR для графического и текстового режимов. */
public final class Main {
    /** Строка справки по запуску. */
    private static final String USAGE = "java -jar anticafe.jar [--cli] [--data <каталог>]";

    /** Приложение запускается статическим методом. */
    private Main() {}

    /** Разбирает аргументы, выбирает интерфейс и настраивает каталог журнала.
     * @param args параметры командной строки
     */
    public static void main(String[] args) {
        try {
            Path directory = Path.of("data");
            boolean cli = false;
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--help" -> { output().println(USAGE); return; }
                    case "--cli" -> cli = true;
                    case "--data" -> {
                        if (++i == args.length || args[i].startsWith("--") || args[i].isBlank()) {
                            throw new IllegalArgumentException("После --data укажите каталог.");
                        }
                        directory = Path.of(args[i]);
                    }
                    default -> throw new IllegalArgumentException("Неизвестный параметр " + args[i]);
                }
            }
            directory = directory.toAbsolutePath().normalize();
            try {
                Files.createDirectories(directory.resolve("logs"));
            } catch (IOException ex) {
                new PrintWriter(System.err, true, consoleCharset()).println(
                        "Ошибка запуска: проверьте каталог данных и возможность записи: " + directory);
                System.exit(1);
                return;
            }
            start(directory, cli);
        } catch (IllegalArgumentException ex) {
            new PrintWriter(System.err, true, consoleCharset())
                    .println(ex.getMessage() + System.lineSeparator() + USAGE);
            System.exit(2);
        } catch (IOException | RuntimeException ex) {
            LogManager.getLogger(Main.class).error("Ошибка запуска: {}", ex.getMessage());
            System.exit(1);
        }
    }

    /** Выбирает кодировку диагностики для терминала или перенаправления.
     * @return кодировка потока ошибок
     */
    private static Charset consoleCharset() {
        return System.console() == null ? StandardCharsets.UTF_8
                : Charset.forName(System.getProperty("sun.stderr.encoding", Charset.defaultCharset().name()));
    }

    /** Выбирает вывод для интерактивной работы или перенаправления в UTF-8.
     * @return поток сообщений оператору
     */
    private static PrintWriter output() {
        return System.console() == null ? new PrintWriter(System.out, true, StandardCharsets.UTF_8)
                : System.console().writer();
    }

    /** Запускает выбранный режим с единым хранилищем.
     * @param directory абсолютный путь к данным
     * @param cli признак текстового режима
     * @throws IOException при ошибке чтения или закрытия хранилища
     */
    private static void start(Path directory, boolean cli) throws IOException {
        System.setProperty("anticafe.data", directory.toString());
        System.setProperty("anticafe.logs", directory.resolve("logs").toString());
        System.setProperty("anticafe.console.encoding", consoleCharset().name());
        if (!cli) {
            Application.launch(DeskApp.class);
            return;
        }
        try (FileStore store = FileStore.open(directory)) {
            var service = new CafeService(store, Clock.systemUTC());
            var console = System.console();
            Reader input = console == null
                    ? new InputStreamReader(System.in, StandardCharsets.UTF_8) : console.reader();
            new ConsoleDesk(service, new BufferedReader(input), output()).run();
        }
    }
}
