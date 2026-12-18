package bank;

import java.util.EnumMap;
import java.util.Map;

/** A customer with one checking and one savings account. Only the bank can change it. */
public class Customer {
    static final int MAX_WRONG_PINS = 3;

    private final String number;
    private final PinHash pin;
    private final Map<AccountType, Account> accounts = new EnumMap<>(AccountType.class);
    private int wrongPins;

    Customer(String number, PinHash pin) {
        this.number = number;
        this.pin = pin;
        for (AccountType type : AccountType.values()) {
            accounts.put(type, new Account());
        }
    }

    public String number() {
        return number;
    }

    public Account account(AccountType type) {
        return accounts.get(type);
    }

    public boolean isLocked() {
        return wrongPins >= MAX_WRONG_PINS;
    }

    boolean hasWrongPins() {
        return wrongPins > 0;
    }

    PinHash pin() {
        return pin;
    }

    void countWrongPin() {
        ++wrongPins;
    }

    void clearWrongPins() {
        wrongPins = 0;
    }
}
