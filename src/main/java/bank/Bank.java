package bank;

import java.io.Closeable;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;

/**
 * The rules of the bank. Each change is checked first, then saved to the ledger, and only then applied.
 * If it can't be saved, nothing changes.
 *
 * <p>Methods throw a BankException when a request isn't allowed, and an UncheckedIOException when the
 * ledger can't be saved.
 */
public final class Bank implements Closeable {
    public static final BigDecimal YEARLY_SAVINGS_RATE = new BigDecimal("0.05");
    public static final int MAX_INTEREST_MONTHS = 12;

    private static final Pattern CUSTOMER_NUMBER = Pattern.compile("\\d{4,10}");

    private final Ledger ledger;
    private final Clock clock;
    private final int pinRounds;
    private final Map<String, Customer> customers = new TreeMap<>();
    private PinHash adminPin;

    private Bank(Ledger ledger, Clock clock, int pinRounds) {
        this.ledger = ledger;
        this.clock = clock;
        this.pinRounds = pinRounds;
    }

    /** Opens the bank, and creates the ledger if there isn't one. */
    public static Bank open(Path path) throws IOException {
        return open(path, Clock.systemUTC(), PinHash.DEFAULT_ROUNDS);
    }

    static Bank open(Path path, Clock clock, int pinRounds) throws IOException {
        Ledger ledger = Ledger.open(path);
        try {
            Bank bank = new Bank(ledger, clock, pinRounds);
            List<Event> events = ledger.readAll();
            for (int i = 0; i < events.size(); ++i) {
                try {
                    bank.apply(events.get(i));
                } catch (RuntimeException e) {
                    throw new IOException("line " + (i + 1) + " doesn't match the lines before it", e);
                }
            }
            return bank;
        } catch (IOException e) {
            ledger.close();
            throw e;
        }
    }

    // Admin

    public boolean hasAdminPin() {
        return adminPin != null;
    }

    public void setAdminPin(String pin) {
        if (hasAdminPin()) {
            throw new BankException("There is already an admin PIN.");
        }
        record(new Event.AdminPinSet(PinHash.create(pin, pinRounds)));
    }

    public boolean isAdminPin(String pin) {
        return hasAdminPin() && adminPin.matches(pin);
    }

    public void addCustomer(String number, String pin) {
        if (!CUSTOMER_NUMBER.matcher(number).matches()) {
            throw new BankException("A customer number needs 4 to 10 digits.");
        }
        if (customers.containsKey(number)) {
            throw new BankException("There is already a customer " + number + ".");
        }
        record(new Event.CustomerAdded(number, PinHash.create(pin, pinRounds)));
    }

    public void removeCustomer(String number) {
        Customer customer = find(number);
        for (AccountType type : AccountType.values()) {
            if (customer.account(type).balance().isPositive()) {
                throw new BankException("Customer " + number + " still has money in " + type + ".");
            }
        }
        record(new Event.CustomerRemoved(number));
    }

    public void unlockCustomer(String number) {
        if (!find(number).isLocked()) {
            throw new BankException("Customer " + number + " isn't locked.");
        }
        record(new Event.WrongPinsCleared(number));
    }

    /** In order of customer number. */
    public Collection<Customer> customers() {
        return Collections.unmodifiableCollection(customers.values());
    }

    /** Adds interest to every savings account, compounded monthly. */
    public void addInterest(int months) {
        if (months < 1 || months > MAX_INTEREST_MONTHS) {
            throw new BankException("Please choose from 1 to " + MAX_INTEREST_MONTHS + " months.");
        }
        record(new Event.Interest(now(), YEARLY_SAVINGS_RATE, months));
    }

    // Customers

    /** The message is the same for an unknown customer and a wrong PIN, so it doesn't reveal who has an account. */
    public Customer logIn(String number, String pin) {
        Customer customer = customers.get(number);
        if (customer != null && customer.isLocked()) {
            throw new BankException("This account is locked. Please ask an admin to unlock it.");
        }
        if (customer == null || !customer.pin().matches(pin)) {
            if (customer != null) {
                record(new Event.WrongPin(number));
            }
            throw new BankException("Wrong customer number or PIN.");
        }
        if (customer.hasWrongPins()) {
            record(new Event.WrongPinsCleared(number));
        }
        return customer;
    }

    public void deposit(String number, AccountType account, Money amount) {
        requirePositive(amount);
        find(number);
        record(new Event.Deposit(now(), number, account, amount));
    }

    public void withdraw(String number, AccountType account, Money amount) {
        requirePositive(amount);
        requireFunds(find(number).account(account), amount);
        record(new Event.Withdrawal(now(), number, account, amount));
    }

    public void transfer(String from, AccountType fromAccount, String to, AccountType toAccount, Money amount) {
        requirePositive(amount);
        Account source = find(from).account(fromAccount);
        if (source == find(to).account(toAccount)) {
            throw new BankException("Please choose two different accounts.");
        }
        requireFunds(source, amount);
        record(new Event.Transfer(now(), from, fromAccount, to, toAccount, amount));
    }

    @Override
    public void close() throws IOException {
        ledger.close();
    }

    private void record(Event event) {
        try {
            ledger.append(event);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        apply(event);
    }

    /** Makes the change that an event describes, whether it's new or read from the ledger. */
    private void apply(Event event) {
        switch (event) {
            case Event.AdminPinSet e -> adminPin = e.pin();
            case Event.CustomerAdded e -> {
                if (customers.putIfAbsent(e.number(), new Customer(e.number(), e.pin())) != null) {
                    throw new IllegalStateException("added twice");
                }
            }
            case Event.CustomerRemoved e -> {
                find(e.number());
                customers.remove(e.number());
            }
            case Event.WrongPin e -> find(e.number()).countWrongPin();
            case Event.WrongPinsCleared e -> find(e.number()).clearWrongPins();
            case Event.Deposit e -> find(e.number()).account(e.account()).add(e.time(), "Deposit", e.amount());
            case Event.Withdrawal e ->
                    find(e.number()).account(e.account()).add(e.time(), "Withdrawal", negative(e.amount()));
            case Event.Transfer e -> apply(e);
            case Event.Interest e -> apply(e);
        }
    }

    private void apply(Event.Transfer e) {
        boolean isOwn = e.from().equals(e.to());
        Account to = find(e.to()).account(e.toAccount());
        find(e.from()).account(e.fromAccount())
                .add(e.time(), "To " + (isOwn ? e.toAccount() : e.to()), negative(e.amount()));
        to.add(e.time(), "From " + (isOwn ? e.fromAccount() : e.from()), e.amount());
    }

    private void apply(Event.Interest e) {
        for (Customer customer : customers.values()) {
            Account savings = customer.account(AccountType.SAVINGS);
            for (int month = 0; month < e.months(); ++month) {
                Money interest = savings.balance().monthlyInterest(e.yearlyRate());
                if (interest.isPositive()) {
                    savings.add(e.time(), "Interest", interest);
                }
            }
        }
    }

    private Customer find(String number) {
        Customer customer = customers.get(number);
        if (customer == null) {
            throw new BankException("There is no customer " + number + ".");
        }
        return customer;
    }

    private Instant now() {
        return clock.instant().truncatedTo(ChronoUnit.SECONDS);
    }

    private static Money negative(Money amount) {
        return Money.ZERO.minus(amount);
    }

    private static void requirePositive(Money amount) {
        if (!amount.isPositive()) {
            throw new BankException("The amount has to be more than $0.00.");
        }
    }

    private static void requireFunds(Account account, Money amount) {
        if (account.balance().compareTo(amount) < 0) {
            throw new BankException("There isn't enough money in the account.");
        }
    }
}
