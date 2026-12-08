package ru.spbgut.anticafe;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.layout.StackPane;
import javafx.stage.Stage;
import org.apache.logging.log4j.LogManager;

/** Окно рабочего места администратора и жизненный цикл хранилища. */
public final class DeskApp extends Application {
    /** Исключительный доступ к данным на время работы окна. */
    private FileStore store;
    /** Панель с обновляемыми текущими счетами. */
    private DeskView view;

    /** Создаёт оболочку для запуска средствами JavaFX. */
    public DeskApp() {}

    /** Загружает зал и показывает рабочее окно или причину отказа.
     * @param stage главное окно JavaFX
     */
    @Override
    public void start(Stage stage) {
        Path directory = Path.of(System.getProperty("anticafe.data"));
        stage.setTitle("Антикафе — рабочее место администратора");
        try {
            store = FileStore.open(directory);
            view = new DeskView(new CafeService(store, Clock.systemUTC()));
            stage.setScene(new Scene(view, 900, 490));
            stage.setMinWidth(800);
            stage.setMinHeight(475);
        } catch (IOException | RuntimeException ex) {
            LogManager.getLogger(DeskApp.class).error("Ошибка открытия кассы: {}", ex.getMessage());
            Label problem = new Label("Не удалось открыть кассу.\n\n" + ex.getMessage() + "\n\n" + directory);
            problem.setWrapText(true);
            stage.setScene(new Scene(new StackPane(problem), 630, 230));
        }
        stage.show();
    }

    /** Останавливает таймер и освобождает блокировку.
     * @throws IOException при ошибке закрытия хранилища
     */
    @Override
    public void stop() throws IOException {
        if (view != null) {
            view.stop();
        }
        if (store != null) {
            store.close();
        }
    }
}
