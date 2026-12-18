package bank;

/** Something the bank won't do. The message is written for the person at the ATM. */
public class BankException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public BankException(String message) {
        super(message);
    }
}
