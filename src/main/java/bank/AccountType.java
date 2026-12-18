package bank;

public enum AccountType {
    CHECKING, SAVINGS;

    @Override
    public String toString() {
        return name().toLowerCase();
    }
}
