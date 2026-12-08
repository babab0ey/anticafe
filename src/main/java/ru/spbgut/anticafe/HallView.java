package ru.spbgut.anticafe;

import java.io.IOException;
import java.time.Instant;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.IntStream;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.event.ActionEvent;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import org.apache.logging.log4j.LogManager;

/** Список столиков с текущими счетами и действиями для выбранной строки. */
final class HallView extends VBox {
    /** Источник состояния и времени. */
    private final CafeService service;
    /** Общий обработчик кассовых действий. */
    private final Consumer<DeskView.Action> perform;
    /** По одной постоянной строке на столик. */
    private final TableView<TableLine> tables = new TableView<>();
    /** Количество занятых мест и общий долг. */
    private final Label totals = new Label();
    /** Кнопка посадки за свободный столик. */
    private final Button open = new Button("Посадить гостей");
    /** Кнопка оплаты и освобождения столика. */
    private final Button close = new Button("Закрыть счёт");

    /** Размещает таблицу и операции с выбранным местом.
     * @param service кассовая служба
     * @param perform исполнитель действий с обработкой ошибок
     * @param status показывает выбор строки внизу окна
     */
    HallView(CafeService service, Consumer<DeskView.Action> perform, Consumer<String> status) {
        this.service = service;
        this.perform = perform;
        getStyleClass().add("page");
        configureTable();
        VBox.setVgrow(tables, Priority.ALWAYS);
        getChildren().addAll(tables, actions());
        tables.getSelectionModel().selectedItemProperty().addListener((obs, old, selected) -> {
            updateActions();
            status.accept(selected == null ? "" : "Выбран столик № " + selected.number + ".");
        });
        tables.getSelectionModel().selectFirst();
    }

    /** Связывает столбцы с данными десяти столиков в порядке номеров. */
    private void configureTable() {
        tables.setId("hall-table");
        tables.setAccessibleText("Столики зала");
        tables.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tables.getColumns().add(DeskView.column("Столик", 62, row -> new ReadOnlyStringWrapper("№ " + row.number)));
        tables.getColumns().add(DeskView.column("Состояние", 98, row -> row.state));
        tables.getColumns().add(DeskView.column("Время посадки", 140, row -> row.start));
        tables.getColumns().add(DeskView.column("Время в зале", 108, row -> row.elapsed));
        tables.getColumns().add(DeskView.column("Тариф за минуту", 122, row -> row.rate));
        tables.getColumns().add(DeskView.column("К оплате", 90, row -> row.amount));
        IntStream.rangeClosed(1, Billing.TABLES).mapToObj(TableLine::new).forEach(tables.getItems()::add);
    }

    /** Размещает операции со столиком и общий итог под таблицей.
     * @return строка управления залом
     */
    private HBox actions() {
        open.setId("open");
        close.setId("close");
        totals.setId("hall-totals");
        open.setOnAction(e -> openSelected());
        close.setOnAction(e -> perform.accept(this::closeSelected));
        Region space = new Region();
        HBox.setHgrow(space, Priority.ALWAYS);
        HBox bar = new HBox(8, open, close, space, totals);
        bar.setAlignment(Pos.CENTER_LEFT);
        return bar;
    }

    /** Спрашивает цену новой компании и открывает счёт после подтверждения. */
    private void openSelected() {
        int number = tables.getSelectionModel().getSelectedItem().number;
        askRate(number).ifPresent(price -> perform.accept(() -> {
            Visit visit = service.open(number, price);
            return "Гости заняли столик № " + number + ". Цена за минуту: " + ViewText.money(visit.rate()) + ".";
        }));
    }

    /** Предлагает сохранённый тариф и позволяет ввести отдельную цену за столик.
     * @param number номер выбранного свободного столика
     * @return подтверждённая цена или пустой результат при отмене
     */
    private Optional<String> askRate(int number) {
        TextInputDialog dialog = new TextInputDialog(service.state().rate().toPlainString().replace('.', ','));
        dialog.initOwner(getScene().getWindow());
        dialog.setTitle("Посадка гостей");
        dialog.setHeaderText("Столик № " + number);
        dialog.setGraphic(null);
        dialog.setContentText("Цена за минуту, ₽");
        dialog.getEditor().setId("visit-rate");
        ButtonType confirm = new ButtonType("Посадить", ButtonBar.ButtonData.OK_DONE);
        ButtonType cancel = new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE);
        DialogPane pane = dialog.getDialogPane();
        pane.setId("seat-dialog");
        pane.getButtonTypes().setAll(confirm, cancel);
        pane.lookupButton(confirm).addEventFilter(ActionEvent.ACTION, event -> validateRate(dialog, number, event));
        return dialog.showAndWait();
    }

    /** Оставляет окно открытым, чтобы оператор мог исправить ошибочную цену.
     * @param dialog окно ввода цены
     * @param number столик новой компании
     * @param event попытка подтвердить посадку
     */
    private static void validateRate(TextInputDialog dialog, int number, ActionEvent event) {
        try {
            Billing.parseRate(dialog.getEditor().getText());
        } catch (IllegalArgumentException ex) {
            event.consume();
            dialog.setHeaderText("Столик № " + number + ". " + ex.getMessage());
            LogManager.getLogger(HallView.class).warn("Посадка за столик № {} отклонена: {}", number, ex.getMessage());
            dialog.getEditor().requestFocus();
            dialog.getEditor().selectAll();
        }
    }

    /** Закрывает выбранный счёт и сообщает фактически полученную сумму.
     * @return подтверждение оплаты
     * @throws IOException при отказе сохранения
     */
    private String closeSelected() throws IOException {
        int number = tables.getSelectionModel().getSelectedItem().number;
        Receipt receipt = service.close(number);
        return "Столик № " + number + " освобождён. Оплачено " + ViewText.money(receipt.amount()) + ".";
    }

    /** Разрешает только ту операцию, которая доступна для выбранной строки. */
    private void updateActions() {
        TableLine row = tables.getSelectionModel().getSelectedItem();
        boolean busy = row != null && service.state().active().containsKey(row.number);
        open.setDisable(row == null || busy);
        close.setDisable(!busy);
    }

    /** Обновляет текущие суммы и длительности на одно показание часов. */
    void refresh() {
        Ledger state = service.state();
        Instant now = service.now();
        tables.getItems().forEach(row -> row.update(state.active().get(row.number), now));
        boolean timeError = ViewText.hasFutureVisit(state, now);
        String total = timeError ? "—" : ViewText.money(ViewText.outstanding(state, now));
        totals.setText("Занято: " + state.active().size() + " из " + Billing.TABLES + "     К оплате: " + total);
        updateActions();
        if (timeError) {
            throw new IllegalStateException(Billing.CLOCK_ERROR);
        }
    }

    /** Обновляемые ячейки одного столика. Строка сохраняет выделение при пересчёте. */
    private static final class TableLine {
        /** Постоянный номер столика. */
        private final int number;
        /** Свободен или занят. */
        private final ReadOnlyStringWrapper state = new ReadOnlyStringWrapper();
        /** Местное время начала посещения. */
        private final ReadOnlyStringWrapper start = new ReadOnlyStringWrapper();
        /** Время с момента посадки. */
        private final ReadOnlyStringWrapper elapsed = new ReadOnlyStringWrapper();
        /** Ставка при посадке. */
        private final ReadOnlyStringWrapper rate = new ReadOnlyStringWrapper();
        /** Текущая сумма открытого счёта. */
        private final ReadOnlyStringWrapper amount = new ReadOnlyStringWrapper();

        /** Закрепляет за строкой номер столика.
         * @param number номер от одного до десяти
         */
        TableLine(int number) {
            this.number = number;
        }

        /** Выводит время и деньги, очищает ячейки после закрытия счёта.
         * @param visit открытый визит или null для свободного столика
         * @param now общий момент расчёта
         */
        void update(Visit visit, Instant now) {
            state.set(visit == null ? "Свободен" : "Занят");
            start.set(visit == null ? "" : ViewText.stamp(visit.start()));
            rate.set(visit == null ? "" : ViewText.money(visit.rate()));
            if (visit == null) {
                elapsed.set("");
                amount.set("");
            } else if (now.isBefore(visit.start())) {
                elapsed.set("Сбой часов");
                amount.set("—");
            } else {
                elapsed.set(ViewText.elapsed(Billing.elapsed(visit.start(), now)));
                amount.set(ViewText.money(visit.amountAt(now)));
            }
        }
    }
}
