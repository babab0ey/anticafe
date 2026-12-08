package ru.spbgut.anticafe;

import java.io.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ConsoleDeskTest {
    @Test
    void acceptsPerVisitRatesAndRecoversFromMalformedOpenCommands() throws IOException {
        var service = new CafeService(new Fixtures.Memory(), new Fixtures.Time());
        String commands = "open\nopen 8 1 2\nopen 8 0\nopen 8 4,25\nopen 3\nhall\narchive\nexit\n";
        var text = new StringWriter();
        new ConsoleDesk(service, new BufferedReader(new StringReader(commands)), new PrintWriter(text, true)).run();
        String output = text.toString();
        assertTrue(output.contains("Введите open N"));
        assertTrue(output.contains("больше нуля"));
        assertTrue(output.contains("столик № 8. Цена за минуту: 4,25 ₽"));
        assertTrue(output.contains("столик № 3. Цена за минуту: 2,50 ₽"));
        assertTrue(output.contains("Закрытых посещений: 0"));
        assertEquals(2, service.state().active().size());
        assertEquals(Billing.DEFAULT_RATE, service.state().rate());
    }

    @Test
    void clockRollbackKeepsOtherTablesVisibleInTheConsole() throws IOException {
        var time = new Fixtures.Time();
        var service = new CafeService(new Fixtures.Memory(), time);
        service.open(2, "1");
        time.seconds(60);
        service.open(7, "4");
        time.seconds(30);
        var text = new StringWriter();
        new ConsoleDesk(service, new BufferedReader(new StringReader("hall\narchive\nexit\n")),
                new PrintWriter(text, true)).run();
        String output = text.toString();
        assertTrue(output.contains("№ 2 — занят, 0 мин 30 с, тариф 1,00 ₽/мин, к оплате 1,00 ₽"));
        assertTrue(output.contains("№ 7 — занят, сбой часов"));
        assertTrue(output.contains("№ 10 — свободен"));
        assertTrue(output.contains("Всего к оплате: —"));
        assertTrue(output.contains("Закрытых посещений: 0"));
    }

    @Test
    void badInputDoesNotBreakTheFollowingValidCommand() throws IOException {
        var service = new CafeService(new Fixtures.Memory(), new Fixtures.Time());
        String input = "open abc\nopen 0 abc\nopen 3\nopen 3\nclose 7\nrate 3.50\nhall\nclose 3\narchive\nexit\n";
        var text = new StringWriter();
        new ConsoleDesk(service, new BufferedReader(new StringReader(input)), new PrintWriter(text, true)).run();
        String output = text.toString();
        assertTrue(output.contains("должен быть целым"));
        assertTrue(output.contains("от 1 до 10"));
        assertTrue(output.contains("уже занят"));
        assertTrue(output.contains("уже свободен"));
        assertTrue(output.contains("№ 10 — свободен"));
        assertTrue(output.contains("Выручка: 0,00 ₽"));
        assertEquals(1, service.state().archive().size());
    }
}
