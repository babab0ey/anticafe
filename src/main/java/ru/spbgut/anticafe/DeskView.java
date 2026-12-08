package ru.spbgut.anticafe;

import java.io.IOException;
import java.net.URL;
import java.util.function.Function;
import javafx.animation.*;
import javafx.beans.value.ObservableValue;
import javafx.css.PseudoClass;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.util.Duration;
import org.apache.logging.log4j.LogManager;

/** Объединяет тариф, зал, архив и обратную связь в одном рабочем окне. */
final class DeskView extends BorderPane {
    /** Выделение диагностического сообщения в строке состояния. */
    private static final PseudoClass ERROR = PseudoClass.getPseudoClass("error");
    /** Касса обоих экранов. */
    private final CafeService service;
    /** Обзор десяти столиков. */
    private final HallView hall;
    /** Архивные показатели и история операций. */
    private final ArchiveView archive = new ArchiveView();
    /** Сообщения о выполнении действий. */
    private final Label status = new Label();
    /** Отмечает сообщение о сбое часов до следующего успешного расчёта. */
    private boolean clockWarning;
    /** Тариф для последующих посадок. */
    private final TextField rate = new TextField();
    /** Обновление текущей стоимости без записи на диск. */
    private final Timeline ticker;

    /** Настраивает панели и секундное обновление.
     * @param service открытая касса
     */
    DeskView(CafeService service) {
        this.service = service;
        hall = new HallView(service, this::perform, this::showStatus);
        URL css = DeskView.class.getResource("/desk.css");
        getStylesheets().add(java.util.Objects.requireNonNull(css).toExternalForm());
        setTop(header());
        setCenter(tabs());
        status.setId("status");
        status.setMaxWidth(Double.MAX_VALUE);
        status.setWrapText(true);
        setBottom(status);
        refreshHall();
        ticker = new Timeline(new KeyFrame(Duration.seconds(1), e -> refreshHall()));
        ticker.setCycleCount(Animation.INDEFINITE);
        ticker.play();
    }

    /** Создаёт форму изменения тарифа для новых посещений.
     * @return строка ввода тарифа
     */
    private HBox header() {
        Label label = new Label("Тариф по умолчанию, ₽/мин");
        label.setLabelFor(rate);
        rate.setId("rate");
        rate.setPrefColumnCount(6);
        rate.setText(service.state().rate().toPlainString().replace('.', ','));
        Button save = new Button("Сохранить тариф");
        save.setId("save-rate");
        save.setOnAction(e -> perform(() -> {
            service.setRate(rate.getText());
            return "Тариф по умолчанию — " + ViewText.money(service.state().rate()) + "/мин.";
        }));
        rate.setOnAction(e -> save.fire());
        HBox box = new HBox(8, label, rate, save);
        box.getStyleClass().add("rate-bar");
        box.setAlignment(Pos.CENTER_LEFT);
        return box;
    }

    /** Создаёт столбец с заголовком и привязывает его к данным строки.
     * @param <T> тип записи в таблице
     * @param title подпись столбца
     * @param width минимальная ширина в пикселях
     * @param value получение отображаемого текста
     * @return столбец с исходным порядком строк
     */
    static <T> TableColumn<T, String> column(String title, int width, Function<T, ObservableValue<String>> value) {
        TableColumn<T, String> column = new TableColumn<>(title);
        column.setMinWidth(width);
        column.setPrefWidth(width);
        column.setSortable(false);
        column.setCellValueFactory(cell -> value.apply(cell.getValue()));
        return column;
    }

    /** Создаёт переключатель зала и архива.
     * @return панель с двумя вкладками
     */
    private TabPane tabs() {
        Tab live = new Tab("Зал", hall);
        Tab history = new Tab("Архив", archive);
        history.setOnSelectionChanged(e -> {
            if (history.isSelected()) {
                archive.refresh(service.state().archive());
            }
        });
        TabPane result = new TabPane(live, history);
        result.setId("tabs");
        result.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
        return result;
    }

    /** Выполняет действие и отображает результат или причину отказа.
     * @param action действие оператора
     */
    private void perform(Action action) {
        try {
            String message = action.apply();
            showStatus(message);
            refreshHall();
        } catch (IllegalArgumentException | IllegalStateException | IOException ex) {
            showError(ex.getMessage());
            LogManager.getLogger(DeskView.class).warn("Действие отклонено: {}", ex.getMessage());
        }
    }

    /** Пересчитывает показания на один момент; обнаруживает сбой часов. */
    private void refreshHall() {
        try {
            hall.refresh();
            if (clockWarning) showStatus("Время расчёта восстановлено.");
        } catch (IllegalStateException ex) {
            showError(ex.getMessage());
        }
    }

    /** Подтверждает действие или выбор строки под вкладками.
     * @param message текст для администратора
     */
    private void showStatus(String message) {
        clockWarning = false;
        status.setText(message);
        status.pseudoClassStateChanged(ERROR, false);
    }

    /** Показывает диагностическое сообщение под вкладками.
     * @param message причина отказа
     */
    private void showError(String message) {
        clockWarning = Billing.CLOCK_ERROR.equals(message);
        status.setText("Ошибка: " + message);
        status.pseudoClassStateChanged(ERROR, true);
    }

    /** Останавливает секундное обновление при закрытии окна. */
    void stop() {
        ticker.stop();
    }

    /** Одно действие администратора, способное обратиться к хранилищу. */
    @FunctionalInterface
    interface Action {
        /** Выполняет операцию.
         * @return подтверждение для оператора
         * @throws IOException при отказе записи
         */
        String apply() throws IOException;
    }
}
