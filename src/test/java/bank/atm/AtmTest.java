package bank.atm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import bank.Bank;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Uses the ATM the way a person would, with a new program for each visit. */
class AtmTest {
    private static final String SET_UP = "4321 4321 2 4321 1 1001 1234 1234 1 1002 9876 9876 0 0";

    @TempDir
    private Path folder;

    /** Types each word on its own line, and returns everything that was shown. */
    private String visit(String input) throws IOException {
        Deque<String> words = new ArrayDeque<>(List.of(input.split(" ")));
        StringBuilder screen = new StringBuilder();
        try (Bank bank = Bank.open(folder.resolve("bank.ledger"))) {
            new Atm(bank, new Terminal() {
                @Override
                public String read(String prompt) {
                    screen.append(prompt).append('\n');
                    return words.poll();
                }

                @Override
                public String readPin(String prompt) {
                    return read(prompt);
                }

                @Override
                public void print(String line) {
                    screen.append(line).append('\n');
                }
            }).run();
        }
        assertTrue(words.isEmpty(), "Not used: " + words);
        assertTrue(screen.toString().endsWith("Goodbye!\n"));
        return screen.toString();
    }

    @Test
    void remembersMoneyBetweenVisits() throws IOException {
        visit(SET_UP);
        visit("1 1001 1234 2 c 100.50 5 c 1002 25 0 0");
        String screen = visit("1 1002 9876 1 6 c 0 0");
        assertTrue(screen.contains("checking            $25.00"), screen);
        assertTrue(screen.contains("From 1001"), screen);
    }

    @Test
    void explainsMistakesAndCarriesOn() throws IOException {
        visit(SET_UP);
        String screen = visit("9 abc 1 1001 1234 2 c abc 3 c -500 3 c 5 2 x 4 c 1 0 0");
        for (String message : List.of("Please enter a number from 0 to 2.", "Please enter an amount like 20 or 20.50.",
                "There isn't enough money in the account.", "Please enter c or s.")) {
            assertTrue(screen.contains(message), message);
        }
        assertFalse(screen.contains("$5"), screen);
    }

    @Test
    void asksForTheAdminPinAgainIfItIsNotAccepted() throws IOException {
        String screen = visit("12 12 1234 1235 4321 4321 0");
        assertTrue(screen.contains("A PIN needs 4 to 12 digits."));
        assertTrue(screen.contains("The PINs are different."));
    }

    @Test
    void limitsWrongAdminPins() throws IOException {
        visit(SET_UP);
        String screen = visit("2 0000 2 00000 2 12345 2 0");
        assertEquals(3, screen.split("Wrong PIN\\.", -1).length - 1);
        assertTrue(screen.contains("Too many wrong PINs."));
    }

    @Test
    void letsTheAdminManageCustomers() throws IOException {
        visit(SET_UP);
        visit("1 1001 0000 1 1001 0000 1 1001 0000 0");
        String screen = visit("2 4321 4 3 1001 5 12 5 x 2 1002 4 0 0");
        for (String message : List.of("1001 (locked)", "Unlocked customer 1001.", "Added interest to every savings account.",
                "Please choose from 1 to 12 months.", "Removed customer 1002.")) {
            assertTrue(screen.contains(message), message);
        }
    }

    @Test
    void stopsWhenTheInputEnds() throws IOException {
        visit(SET_UP);
        visit("1 1001 1234 2 c");
    }
}
