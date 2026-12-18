package bank.atm;

/** Where the ATM reads and writes. Tests use their own, with no screen or keyboard. */
interface Terminal {
    /** Returns null when there is no more input. */
    String read(String prompt);

    /** Like read, but hides what is typed if it can. */
    String readPin(String prompt);

    void print(String line);
}
