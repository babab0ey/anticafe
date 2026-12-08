package ru.spbgut.anticafe;

import java.util.*;
import java.util.function.Function;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.scene.control.*;
import javafx.scene.layout.*;

/** Архив закрытых счетов с проверяемой построчной детализацией. */
final class ArchiveView extends VBox {
    /** Сводка по всем закрытым посещениям. */
    private final Label summary = new Label();
    /** Детализация в порядке от последней операции к первой. */
    private final TableView<Receipt> history = new TableView<>();

    /** Размещает журнал посещений и итоги под ним. */
    ArchiveView() {
        getStyleClass().add("page");
        summary.setId("archive-summary");
        summary.setWrapText(true);
        summary.setMinHeight(Region.USE_PREF_SIZE);
        history.setId("archive-table");
        history.setAccessibleText("Закрытые посещения");
        history.setPlaceholder(new Label("Закрытых посещений пока нет."));
        history.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        history.getColumns().add(column("Столик", 60, r -> "№ " + r.visit().table()));
        history.getColumns().add(column("Посадка", 134, r -> ViewText.stamp(r.visit().start())));
        history.getColumns().add(column("Закрытие", 134, r -> ViewText.stamp(r.end())));
        history.getColumns().add(column("Время в зале", 102, r -> ViewText.elapsed(r.elapsed())));
        history.getColumns().add(column("Минут к оплате", 112, r -> Long.toString(Billing.minutes(r.elapsed()))));
        history.getColumns().add(column("Тариф", 70, r -> ViewText.money(r.visit().rate())));
        history.getColumns().add(column("Сумма", 75, r -> ViewText.money(r.amount())));
        VBox.setVgrow(history, Priority.ALWAYS);
        getChildren().addAll(history, summary);
    }

    /** Создаёт строковое представление одного поля чека.
     * @param name заголовок столбца
     * @param width минимальная ширина
     * @param format извлечение и форматирование значения
     * @return столбец истории
     */
    private static TableColumn<Receipt, String> column(String name, int width, Function<Receipt, String> format) {
        return DeskView.column(name, width, receipt -> new ReadOnlyStringWrapper(format.apply(receipt)));
    }

    /** Пересчитывает сводку при переходе в архив.
     * @param receipts все закрытые посещения
     */
    void refresh(List<Receipt> receipts) {
        ArchiveStats stats = ArchiveStats.from(receipts);
        String average = stats.count() == 0 ? "—" : ViewText.elapsed(stats.average());
        summary.setText("Закрыто счетов: " + stats.count() + "     Выручка: " + ViewText.money(stats.revenue())
                + "     Среднее время: " + average
                + "\nЧаще всего выбирали: " + ViewText.tables(stats.popular())
                + "\nБольше всего выручки: " + ViewText.tables(stats.profitable()));
        List<Receipt> newest = new ArrayList<>(receipts);
        Collections.reverse(newest);
        history.setItems(FXCollections.observableArrayList(newest));
    }
}
