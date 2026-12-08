package ru.spbgut.anticafe;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import static java.nio.file.StandardCopyOption.*;
import static java.nio.file.StandardOpenOption.*;

/** Хранит снимок в UTF-8 и удерживает исключительную блокировку каталога. */
public final class FileStore implements Store, AutoCloseable {
    /** Основной файл кассы. */
    private final Path file;
    /** Закрытие канала освобождает блокировку операционной системы. */
    private final FileChannel guard;

    /** Связывает открытый канал с файлом данных.
     * @param directory каталог кассы
     * @param guard канал с захваченной блокировкой
     */
    private FileStore(Path directory, FileChannel guard) {
        this.file = directory.resolve("ledger.tsv");
        this.guard = guard;
    }

    /** Подготавливает каталог и получает право единоличной записи.
     * @param directory каталог данных приложения
     * @return открытое хранилище
     * @throws IOException если каталог недоступен или занят
     */
    public static FileStore open(Path directory) throws IOException {
        Files.createDirectories(directory);
        FileChannel channel = FileChannel.open(directory.resolve("ledger.lock"), CREATE, WRITE);
        try {
            if (channel.tryLock() == null) {
                throw new IOException("Каталог уже открыт в другом экземпляре приложения.");
            }
            return new FileStore(directory, channel);
        } catch (OverlappingFileLockException ex) {
            channel.close();
            throw new IOException("Каталог уже открыт в другом экземпляре приложения.", ex);
        } catch (IOException | RuntimeException ex) {
            channel.close();
            throw ex;
        }
    }

    /** {@inheritDoc} */
    @Override
    public Ledger load() throws IOException {
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            return LedgerCodec.read(reader);
        } catch (NoSuchFileException ex) {
            return Ledger.empty();
        }
    }

    /** {@inheritDoc} */
    @Override
    public void save(Ledger ledger) throws IOException {
        Path temp = Files.createTempFile(file.getParent(), "ledger-", ".tmp");
        try {
            Files.write(temp, LedgerCodec.lines(ledger), StandardCharsets.UTF_8);
            try (var channel = FileChannel.open(temp, WRITE)) {
                channel.force(true);
            }
            Files.move(temp, file, ATOMIC_MOVE, REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            throw new IOException("Файловая система не поддерживает атомарную замену снимка.", ex);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    /** Освобождает блокировку каталога.
     * @throws IOException при ошибке закрытия канала
     */
    @Override
    public void close() throws IOException {
        guard.close();
    }
}
