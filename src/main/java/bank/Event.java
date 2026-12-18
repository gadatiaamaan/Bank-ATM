package bank;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Something that happened at the bank. The ledger stores each one as a line of words separated by
 * spaces, and the bank rebuilds every balance from them.
 */
sealed interface Event {
    record AdminPinSet(PinHash pin) implements Event {}

    record CustomerAdded(String number, PinHash pin) implements Event {}

    record CustomerRemoved(String number) implements Event {}

    record WrongPin(String number) implements Event {}

    record WrongPinsCleared(String number) implements Event {}

    record Deposit(Instant time, String number, AccountType account, Money amount) implements Event {}

    record Withdrawal(Instant time, String number, AccountType account, Money amount) implements Event {}

    /** Both sides of a transfer are one event, so it can't be saved halfway. */
    record Transfer(Instant time, String from, AccountType fromAccount, String to, AccountType toAccount, Money amount)
            implements Event {}

    record Interest(Instant time, BigDecimal yearlyRate, int months) implements Event {}

    default String toLine() {
        return switch (this) {
            case AdminPinSet e -> join("ADMIN_PIN", e.pin);
            case CustomerAdded e -> join("ADD", e.number, e.pin);
            case CustomerRemoved e -> join("REMOVE", e.number);
            case WrongPin e -> join("WRONG_PIN", e.number);
            case WrongPinsCleared e -> join("CLEAR_PINS", e.number);
            case Deposit e -> join("DEPOSIT", e.time, e.number, e.account.name(), e.amount.cents());
            case Withdrawal e -> join("WITHDRAW", e.time, e.number, e.account.name(), e.amount.cents());
            case Transfer e -> join("TRANSFER", e.time, e.from, e.fromAccount.name(), e.to, e.toAccount.name(),
                    e.amount.cents());
            case Interest e -> join("INTEREST", e.time, e.yearlyRate, e.months);
        };
    }

    /** Throws a RuntimeException if the line isn't an event. */
    static Event parse(String line) {
        String[] w = line.split(" ", -1);
        Event event = switch (w[0]) {
            case "ADMIN_PIN" -> new AdminPinSet(PinHash.parse(w[1]));
            case "ADD" -> new CustomerAdded(w[1], PinHash.parse(w[2]));
            case "REMOVE" -> new CustomerRemoved(w[1]);
            case "WRONG_PIN" -> new WrongPin(w[1]);
            case "CLEAR_PINS" -> new WrongPinsCleared(w[1]);
            case "DEPOSIT" -> new Deposit(Instant.parse(w[1]), w[2], AccountType.valueOf(w[3]), cents(w[4]));
            case "WITHDRAW" -> new Withdrawal(Instant.parse(w[1]), w[2], AccountType.valueOf(w[3]), cents(w[4]));
            case "TRANSFER" -> new Transfer(Instant.parse(w[1]), w[2], AccountType.valueOf(w[3]), w[4],
                    AccountType.valueOf(w[5]), cents(w[6]));
            case "INTEREST" -> new Interest(Instant.parse(w[1]), new BigDecimal(w[2]), Integer.parseInt(w[3]));
            default -> throw new IllegalArgumentException("unknown event");
        };
        if (!event.toLine().equals(line)) {
            throw new IllegalArgumentException("unexpected text");
        }
        return event;
    }

    private static Money cents(String text) {
        Money amount = new Money(Long.parseLong(text));
        if (!amount.isPositive()) {
            throw new IllegalArgumentException("not a positive amount");
        }
        return amount;
    }

    private static String join(Object... words) {
        StringBuilder line = new StringBuilder();
        for (Object word : words) {
            line.append(line.isEmpty() ? "" : " ").append(word);
        }
        return line.toString();
    }
}
