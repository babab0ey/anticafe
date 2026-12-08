package ru.spbgut.anticafe;

import java.io.IOException;

/** Хранилище согласованного снимка кассы. */
public interface Store {
    /** Загружает последний снимок или новый зал при первом запуске.
     * @return состояние кассы
     * @throws IOException при ошибке чтения или формата
     */
    Ledger load() throws IOException;

    /** Фиксирует новое состояние целиком.
     * @param ledger подготовленный снимок
     * @throws IOException если запись не подтверждена
     */
    void save(Ledger ledger) throws IOException;
}
