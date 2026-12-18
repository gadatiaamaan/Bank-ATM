package bank;

import static bank.AccountType.CHECKING;
import static bank.AccountType.SAVINGS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BankTest {
    private static final Instant NOW = Instant.parse("2026-01-02T03:04:05Z");
    private static final String ANN = "1001";
    private static final String BOB = "1002";

    @TempDir
    private Path folder;
    private Path file;
    private Bank bank;

    @BeforeEach
    void openBank() throws IOException {
        file = folder.resolve("bank.ledger");
        bank = open(file);
        bank.addCustomer(ANN, "1234");
        bank.addCustomer(BOB, "9876");
    }

    @AfterEach
    void closeBank() throws IOException {
        bank.close();
    }

    private static Bank open(Path path) throws IOException {
        return Bank.open(path, Clock.fixed(NOW, ZoneOffset.UTC), 1);  // One round, to keep the tests fast
    }

    private void reopen() throws IOException {
        bank.close();
        bank = open(file);
    }

    private static Money dollars(String amount) {
        return Money.parse(amount);
    }

    private static Customer find(Bank bank, String number) {
        return bank.customers().stream().filter(c -> c.number().equals(number)).findFirst().orElseThrow();
    }

    private Money balance(String number, AccountType type) {
        return find(bank, number).account(type).balance();
    }

    /** Everything that a customer could see, as text. */
    private static String describe(Bank bank) {
        StringBuilder text = new StringBuilder();
        for (Customer customer : bank.customers()) {
            text.append(customer.number()).append(customer.isLocked());
            for (AccountType type : AccountType.values()) {
                text.append(customer.account(type).balance()).append(customer.account(type).entries());
            }
        }
        return text.toString();
    }

    private static void assertRejected(String message, Runnable action) {
        assertEquals(message, assertThrows(BankException.class, action::run).getMessage());
    }

    @Test
    void depositsAndWithdraws() {
        bank.deposit(ANN, CHECKING, dollars("100"));
        bank.withdraw(ANN, CHECKING, dollars("30.25"));
        assertEquals(dollars("69.75"), balance(ANN, CHECKING));
        assertEquals(Money.ZERO, balance(ANN, SAVINGS));
        assertEquals(List.of(
                new Account.Entry(NOW, "Deposit", dollars("100"), dollars("100")),
                new Account.Entry(NOW, "Withdrawal", new Money(-3025), dollars("69.75"))),
                find(bank, ANN).account(CHECKING).entries());
    }

    @Test
    void rejectsAmountsThatAreNotPositive() {
        bank.deposit(ANN, CHECKING, dollars("10"));
        for (Money amount : List.of(Money.ZERO, new Money(-500))) {
            String message = "The amount has to be more than $0.00.";
            assertRejected(message, () -> bank.deposit(ANN, CHECKING, amount));
            assertRejected(message, () -> bank.withdraw(ANN, CHECKING, amount));
            assertRejected(message, () -> bank.transfer(ANN, CHECKING, BOB, CHECKING, amount));
        }
        assertEquals(dollars("10"), balance(ANN, CHECKING));
    }

    @Test
    void neverGoesBelowZero() {
        bank.deposit(ANN, CHECKING, dollars("10"));
        String message = "There isn't enough money in the account.";
        assertRejected(message, () -> bank.withdraw(ANN, CHECKING, dollars("10.01")));
        assertRejected(message, () -> bank.transfer(ANN, CHECKING, BOB, CHECKING, dollars("10.01")));
        bank.withdraw(ANN, CHECKING, dollars("10"));
        assertEquals(Money.ZERO, balance(ANN, CHECKING));
    }

    @Test
    void transfersMoney() {
        bank.deposit(ANN, CHECKING, dollars("100"));
        bank.transfer(ANN, CHECKING, ANN, SAVINGS, dollars("40"));
        bank.transfer(ANN, CHECKING, BOB, CHECKING, dollars("25"));
        assertEquals(dollars("35"), balance(ANN, CHECKING));
        assertEquals(dollars("40"), balance(ANN, SAVINGS));
        assertEquals(dollars("25"), balance(BOB, CHECKING));
        assertEquals("From checking", find(bank, ANN).account(SAVINGS).entries().get(0).description());
        assertEquals("From " + ANN, find(bank, BOB).account(CHECKING).entries().get(0).description());

        assertRejected("Please choose two different accounts.",
                () -> bank.transfer(ANN, CHECKING, ANN, CHECKING, dollars("1")));
        assertRejected("There is no customer 5555.", () -> bank.transfer(ANN, CHECKING, "5555", CHECKING, dollars("1")));
        assertEquals(dollars("35"), balance(ANN, CHECKING));
    }

    @Test
    void addsYearlyInterestInMonthlyParts() {
        bank.deposit(ANN, SAVINGS, dollars("1000"));
        bank.deposit(ANN, CHECKING, dollars("1000"));
        bank.addInterest(12);
        assertEquals(dollars("1051.16"), balance(ANN, SAVINGS));  // 1000 * (1 + 0.05 / 12)^12 = 1051.16
        assertEquals(dollars("1000"), balance(ANN, CHECKING));
        assertEquals(Money.ZERO, balance(BOB, SAVINGS));
        assertThrows(BankException.class, () -> bank.addInterest(0));
        assertThrows(BankException.class, () -> bank.addInterest(13));
    }

    @Test
    void protectsExistingCustomers() {
        bank.deposit(ANN, SAVINGS, dollars("5"));
        assertRejected("There is already a customer 1001.", () -> bank.addCustomer(ANN, "0000"));
        assertRejected("Customer 1001 still has money in savings.", () -> bank.removeCustomer(ANN));
        bank.withdraw(ANN, SAVINGS, dollars("5"));
        bank.removeCustomer(ANN);
        assertEquals(1, bank.customers().size());
        assertRejected("There is no customer 1001.", () -> bank.removeCustomer(ANN));
    }

    @Test
    void checksNewNumbersAndPins() {
        for (String number : List.of("", "123", "12345678901", "12a4", "1234 5")) {
            assertRejected("A customer number needs 4 to 10 digits.", () -> bank.addCustomer(number, "1234"));
        }
        for (String pin : List.of("", "123", "1234567890123", "12a4")) {
            assertRejected("A PIN needs 4 to 12 digits.", () -> bank.addCustomer("2000", pin));
        }
    }

    @Test
    void locksAfterThreeWrongPins() throws IOException {
        String wrong = "Wrong customer number or PIN.";
        assertRejected(wrong, () -> bank.logIn("5555", "1234"));
        assertRejected(wrong, () -> bank.logIn(ANN, "0000"));
        assertRejected(wrong, () -> bank.logIn(ANN, "0000"));
        assertEquals(ANN, bank.logIn(ANN, "1234").number());  // Starts the count again

        assertRejected(wrong, () -> bank.logIn(ANN, "0000"));
        assertRejected(wrong, () -> bank.logIn(ANN, "0000"));
        reopen();  // Restarting doesn't give more tries
        assertRejected(wrong, () -> bank.logIn(ANN, "0000"));
        assertRejected("This account is locked. Please ask an admin to unlock it.", () -> bank.logIn(ANN, "1234"));

        bank.unlockCustomer(ANN);
        assertEquals(ANN, bank.logIn(ANN, "1234").number());
        assertRejected("Customer 1001 isn't locked.", () -> bank.unlockCustomer(ANN));
    }

    @Test
    void setsTheAdminPinOnce() throws IOException {
        assertFalse(bank.hasAdminPin());
        assertFalse(bank.isAdminPin(""));
        bank.setAdminPin("4321");
        reopen();
        assertTrue(bank.isAdminPin("4321"));
        assertFalse(bank.isAdminPin("12345"));
        assertThrows(BankException.class, () -> bank.setAdminPin("1111"));
    }

    @Test
    void neverStoresPins() throws IOException {
        bank.addCustomer("2001", "77777777");
        bank.addCustomer("2002", "77777777");
        List<String> lines = Files.readAllLines(file);
        assertTrue(lines.stream().noneMatch(line -> line.contains("77777777")));
        assertFalse(lines.get(2).split(" ")[2].equals(lines.get(3).split(" ")[2]));
    }

    /** Runs random requests, and checks that money is never created or lost. */
    @Test
    void keepsTrackOfEveryCent() throws IOException {
        Random random = new Random(42);
        long expected = 0;
        for (int i = 0; i < 1000; ++i) {
            String from = random.nextBoolean() ? ANN : BOB;
            String to = random.nextBoolean() ? ANN : BOB;
            AccountType fromAccount = random.nextBoolean() ? CHECKING : SAVINGS;
            AccountType toAccount = random.nextBoolean() ? CHECKING : SAVINGS;
            Money amount = new Money(random.nextInt(20000) - 1000);
            try {
                switch (random.nextInt(3)) {
                    case 0 -> {
                        bank.deposit(from, fromAccount, amount);
                        expected += amount.cents();
                    }
                    case 1 -> {
                        bank.withdraw(from, fromAccount, amount);
                        expected -= amount.cents();
                    }
                    default -> bank.transfer(from, fromAccount, to, toAccount, amount);
                }
            } catch (BankException e) {
                // Not allowed, so nothing should have changed
            }
            long total = 0;
            for (Customer customer : bank.customers()) {
                for (AccountType type : AccountType.values()) {
                    long cents = customer.account(type).balance().cents();
                    assertTrue(cents >= 0);
                    total += cents;
                }
            }
            assertEquals(expected, total);
        }
        String before = describe(bank);
        reopen();
        assertEquals(before, describe(bank));
    }

    /** Cuts the ledger off at every byte, as if the power had gone out while saving. */
    @Test
    void recoversFromACrashAtAnyMoment() throws IOException {
        bank.deposit(ANN, CHECKING, dollars("100"));
        bank.transfer(ANN, CHECKING, BOB, SAVINGS, dollars("60"));
        bank.addInterest(2);
        bank.withdraw(BOB, SAVINGS, dollars("10"));
        bank.close();
        byte[] ledger = Files.readAllBytes(file);

        // What the bank should look like after each complete line
        List<String> states = new ArrayList<>();
        List<String> lines = Files.readAllLines(file);
        for (int count = 0; count <= lines.size(); ++count) {
            Path copy = folder.resolve("lines" + count);
            Files.write(copy, lines.subList(0, count));
            try (Bank partial = open(copy)) {
                states.add(describe(partial));
            }
        }

        int completeLines = 0;
        for (int length = 0; length <= ledger.length; ++length) {
            if (length > 0 && ledger[length - 1] == '\n') {
                ++completeLines;
            }
            Path copy = folder.resolve("cut");
            Files.write(copy, Arrays.copyOf(ledger, length));
            try (Bank recovered = open(copy)) {
                assertEquals(states.get(completeLines), describe(recovered));
                recovered.addCustomer("3000", "1234");  // Still works afterwards
            }
            try (Bank again = open(copy)) {
                assertEquals("3000", find(again, "3000").number());
            }
        }
        bank = open(file);
    }

    @Test
    void refusesADamagedLedger() throws IOException {
        bank.deposit(ANN, CHECKING, dollars("10"));
        bank.close();
        List<String> good = Files.readAllLines(file);
        for (String bad : List.of(
                "nonsense",
                "",
                "DEPOSIT 2026-01-02T03:04:05Z 1001 CHECKING -500",
                "DEPOSIT 2026-01-02T03:04:05Z 1001 CHECKING 500 extra",
                "DEPOSIT 2026-01-02T03:04:05Z 1001 CHECKING",
                "DEPOSIT 2026-01-02T03:04:05Z 5555 CHECKING 500",
                "WITHDRAW 2026-01-02T03:04:05Z 1001 CHECKING 1001",
                good.get(0))) {
            List<String> lines = new ArrayList<>(good);
            lines.add(bad);
            Files.write(file, lines);
            IOException error = assertThrows(IOException.class, () -> open(file), bad);
            assertTrue(error.getMessage().startsWith("line 4 "), error.getMessage());
            assertEquals(lines, Files.readAllLines(file));  // Left as it was, for someone to look at
        }
        Files.write(file, good);
        bank = open(file);
    }

    @Test
    void changesNothingIfSavingFails() throws IOException {
        bank.deposit(ANN, CHECKING, dollars("10"));
        Customer ann = find(bank, ANN);
        bank.close();  // Makes every later save fail
        assertThrows(UncheckedIOException.class, () -> bank.withdraw(ANN, CHECKING, dollars("10")));
        assertEquals(dollars("10"), ann.account(CHECKING).balance());
    }

    @Test
    void allowsOneAtmAtATime() {
        assertThrows(IOException.class, () -> open(file));
    }
}
