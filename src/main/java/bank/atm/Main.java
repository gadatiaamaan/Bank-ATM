package bank.atm;

import bank.Bank;
import java.io.BufferedReader;
import java.io.Console;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.file.Path;

public final class Main {
    private Main() {}

    /** Usage: java -jar bank-atm.jar [ledger file] */
    public static void main(String[] args) {
        Path path = Path.of(args.length > 0 ? args[0] : "bank.ledger");
        try (Bank bank = Bank.open(path)) {
            new Atm(bank, terminal()).run();
        } catch (IOException e) {
            System.err.println("Couldn't open " + path + ": " + e.getMessage());
            System.exit(1);
        }
    }

    private static Terminal terminal() {
        Console console = System.console();
        if (console != null) {
            return new Terminal() {
                @Override
                public String read(String prompt) {
                    return console.readLine("%s", prompt);
                }

                @Override
                public String readPin(String prompt) {
                    char[] pin = console.readPassword("%s", prompt);
                    return pin == null ? null : new String(pin);
                }

                @Override
                public void print(String line) {
                    console.writer().println(line);
                    console.flush();
                }
            };
        }

        // The input comes from a file or another program, so there's nobody to hide a PIN from
        BufferedReader input = new BufferedReader(new InputStreamReader(System.in));
        return new Terminal() {
            @Override
            public String read(String prompt) {
                System.out.print(prompt);
                System.out.flush();
                try {
                    return input.readLine();
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }

            @Override
            public String readPin(String prompt) {
                return read(prompt);
            }

            @Override
            public void print(String line) {
                System.out.println(line);
            }
        };
    }
}
