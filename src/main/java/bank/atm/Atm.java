package bank.atm;

import bank.Account;
import bank.AccountType;
import bank.Bank;
import bank.BankException;
import bank.Customer;
import bank.Money;
import java.io.UncheckedIOException;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** The menus. All of the rules are in Bank. */
final class Atm {
    private static final int MAX_ADMIN_TRIES = 3;
    private static final int STATEMENT_LENGTH = 10;
    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("MMM d, yyyy HH:mm", Locale.US).withZone(ZoneId.systemDefault());

    private record Choice(String label, Runnable action) {}

    /** Thrown when the input ends, to leave every menu at once. */
    private static final class EndOfInput extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private final Bank bank;
    private final Terminal terminal;
    private int wrongAdminPins;

    Atm(Bank bank, Terminal terminal) {
        this.bank = bank;
        this.terminal = terminal;
    }

    void run() {
        try {
            terminal.print("Welcome to Gadatia Bank");
            while (!bank.hasAdminPin()) {
                terminal.print("\nThis is a new bank. Choose a PIN for the admin, with 4 to 12 digits.");
                attempt(() -> bank.setAdminPin(readNewPin()));
            }
            showMenu("Main menu", "Quit", List.of(
                    new Choice("Customer", this::logInCustomer),
                    new Choice("Admin", this::logInAdmin)));
        } catch (EndOfInput e) {
            terminal.print("");
        }
        terminal.print("Goodbye!");
    }

    private void logInCustomer() {
        Customer customer = bank.logIn(read("Customer number: "), readPin("PIN: "));
        String number = customer.number();
        showMenu("Customer " + number, "Log out", List.of(
                new Choice("Balances", () -> printBalances(customer)),
                new Choice("Deposit", () -> {
                    AccountType account = chooseAccount("Deposit into");
                    bank.deposit(number, account, readAmount());
                    printBalances(customer);
                }),
                new Choice("Withdraw", () -> {
                    AccountType account = chooseAccount("Withdraw from");
                    bank.withdraw(number, account, readAmount());
                    printBalances(customer);
                }),
                new Choice("Move money between my accounts", () -> {
                    AccountType from = chooseAccount("Move from");
                    AccountType to = from == AccountType.CHECKING ? AccountType.SAVINGS : AccountType.CHECKING;
                    bank.transfer(number, from, number, to, readAmount());
                    printBalances(customer);
                }),
                new Choice("Send money to another customer", () -> {
                    AccountType from = chooseAccount("Send from");
                    String to = read("Their customer number: ");
                    bank.transfer(number, from, to, AccountType.CHECKING, readAmount());
                    printBalances(customer);
                }),
                new Choice("Statement", () -> printStatement(customer.account(chooseAccount("Statement for"))))));
    }

    private void logInAdmin() {
        if (wrongAdminPins >= MAX_ADMIN_TRIES) {
            throw new BankException("Too many wrong PINs. Restart the ATM to try again.");
        }
        if (!bank.isAdminPin(readPin("Admin PIN: "))) {
            ++wrongAdminPins;
            throw new BankException("Wrong PIN.");
        }
        wrongAdminPins = 0;
        showMenu("Admin", "Log out", List.of(
                new Choice("Add a customer", () -> {
                    String number = read("New customer number: ");
                    bank.addCustomer(number, readNewPin());
                    terminal.print("Added customer " + number + ".");
                }),
                new Choice("Remove a customer", () -> {
                    String number = read("Customer number: ");
                    bank.removeCustomer(number);
                    terminal.print("Removed customer " + number + ".");
                }),
                new Choice("Unlock a customer", () -> {
                    String number = read("Customer number: ");
                    bank.unlockCustomer(number);
                    terminal.print("Unlocked customer " + number + ".");
                }),
                new Choice("List customers", this::printCustomers),
                new Choice("Add interest to savings", () -> {
                    int months = parseMonths(read("Months, from 1 to " + Bank.MAX_INTEREST_MONTHS + ": "));
                    bank.addInterest(months);
                    terminal.print("Added interest to every savings account.");
                })));
    }

    private void showMenu(String title, String exit, List<Choice> choices) {
        while (true) {
            terminal.print("\n" + title);
            for (int i = 0; i < choices.size(); ++i) {
                terminal.print("  " + (i + 1) + ". " + choices.get(i).label());
            }
            terminal.print("  0. " + exit);
            String answer = read("> ");
            if (answer.equals("0")) {
                return;
            }
            int index = answer.matches("[1-9]") ? Integer.parseInt(answer) - 1 : choices.size();
            if (index < choices.size()) {
                attempt(choices.get(index).action());
            } else {
                terminal.print("Please enter a number from 0 to " + choices.size() + ".");
            }
        }
    }

    /** Runs an action, and explains any problem instead of stopping the ATM. */
    private void attempt(Runnable action) {
        try {
            action.run();
        } catch (BankException e) {
            terminal.print(e.getMessage());
        } catch (UncheckedIOException e) {
            terminal.print("This couldn't be saved, so nothing was changed.");
        }
    }

    private AccountType chooseAccount(String question) {
        return switch (read(question + " (c)hecking or (s)avings: ").toLowerCase(Locale.ROOT)) {
            case "c", "checking" -> AccountType.CHECKING;
            case "s", "savings" -> AccountType.SAVINGS;
            default -> throw new BankException("Please enter c or s.");
        };
    }

    private Money readAmount() {
        return Money.parse(read("Amount: $"));
    }

    private String readNewPin() {
        String pin = readPin("New PIN: ");
        if (!pin.equals(readPin("Same PIN again: "))) {
            throw new BankException("The PINs are different.");
        }
        return pin;
    }

    private static int parseMonths(String text) {
        return text.matches("\\d{1,2}") ? Integer.parseInt(text) : 0;  // The bank rejects 0
    }

    private void printBalances(Customer customer) {
        for (AccountType type : AccountType.values()) {
            terminal.print(String.format("  %-10s %15s", type, customer.account(type).balance()));
        }
    }

    private void printStatement(Account account) {
        List<Account.Entry> entries = account.entries();
        if (entries.isEmpty()) {
            terminal.print("There are no transactions yet.");
            return;
        }
        for (Account.Entry entry : entries.subList(Math.max(0, entries.size() - STATEMENT_LENGTH), entries.size())) {
            terminal.print(String.format("  %-19s %-16s %15s %15s", TIME.format(entry.time()), entry.description(),
                    entry.amount(), entry.balance()));
        }
    }

    private void printCustomers() {
        if (bank.customers().isEmpty()) {
            terminal.print("There are no customers yet.");
        }
        for (Customer customer : bank.customers()) {
            terminal.print("  " + customer.number() + (customer.isLocked() ? " (locked)" : ""));
        }
    }

    private String read(String prompt) {
        return requireInput(terminal.read(prompt)).strip();
    }

    private String readPin(String prompt) {
        return requireInput(terminal.readPin(prompt)).strip();
    }

    private static String requireInput(String text) {
        if (text == null) {
            throw new EndOfInput();
        }
        return text;
    }
}
