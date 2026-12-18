package bank;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A checking or savings account. Only the bank can change it. */
public class Account {
    /** One line of a statement. The amount is negative when money leaves the account. */
    public record Entry(Instant time, String description, Money amount, Money balance) {}

    private Money balance = Money.ZERO;
    private final List<Entry> entries = new ArrayList<>();

    public Money balance() {
        return balance;
    }

    public List<Entry> entries() {
        return Collections.unmodifiableList(entries);
    }

    void add(Instant time, String description, Money amount) {
        Money newBalance = balance.plus(amount);
        if (newBalance.cents() < 0) {
            throw new BankException("There isn't enough money in the account.");
        }
        balance = newBalance;
        entries.add(new Entry(time, description, amount, balance));
    }
}
