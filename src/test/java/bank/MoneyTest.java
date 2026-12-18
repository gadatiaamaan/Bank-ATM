package bank;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {
    @ParameterizedTest
    @CsvSource({"20, 2000", "20.5, 2050", "20.05, 2005", "0.01, 1", "0, 0", "999999999.99, 99999999999"})
    void readsAmounts(String text, long cents) {
        assertEquals(new Money(cents), Money.parse(text));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "-5", "+5", "1.234", "1,000", "$5", "abc", "NaN", "1e3", ".5", "5.", "1000000000", " 5"})
    void rejectsAnythingElse(String text) {
        assertThrows(BankException.class, () -> Money.parse(text));
    }

    @Test
    void addsExactly() {
        assertEquals(Money.parse("0.30"), Money.parse("0.10").plus(Money.parse("0.20")));
        assertThrows(ArithmeticException.class, () -> new Money(Long.MAX_VALUE).plus(new Money(1)));
    }

    @ParameterizedTest
    @CsvSource({"120000, 500", "0, 0", "1, 0", "120, 0", "360, 2", "600, 2"})
    void roundsInterestToTheNearestEvenCent(long cents, long interest) {
        assertEquals(new Money(interest), new Money(cents).monthlyInterest(new BigDecimal("0.05")));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {"123450 | $1,234.50", "-2000 | -$20.00", "5 | $0.05", "0 | $0.00"})
    void printsDollars(long cents, String text) {
        assertEquals(text, new Money(cents).toString());
    }
}
