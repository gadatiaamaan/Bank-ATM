package bank;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * An amount of money in whole cents. A double can't hold most amounts exactly: 0.10 + 0.20 gives
 * 0.30000000000000004.
 */
public record Money(long cents) implements Comparable<Money> {
    public static final Money ZERO = new Money(0);

    private static final Pattern AMOUNT = Pattern.compile("\\d{1,9}(\\.\\d{1,2})?");

    /** Reads an amount such as 20, 20.5, or 20.50. */
    public static Money parse(String text) {
        if (!AMOUNT.matcher(text).matches()) {
            throw new BankException("Please enter an amount like 20 or 20.50.");
        }
        return new Money(new BigDecimal(text).movePointRight(2).longValueExact());
    }

    public Money plus(Money other) {
        return new Money(Math.addExact(cents, other.cents));
    }

    public Money minus(Money other) {
        return new Money(Math.subtractExact(cents, other.cents));
    }

    /** One month of interest. Half cents go to the nearest even cent, so rounding doesn't favor either side. */
    public Money monthlyInterest(BigDecimal yearlyRate) {
        BigDecimal interest = BigDecimal.valueOf(cents).multiply(yearlyRate)
                .divide(BigDecimal.valueOf(12), 0, RoundingMode.HALF_EVEN);
        return new Money(interest.longValueExact());
    }

    public boolean isPositive() {
        return cents > 0;
    }

    @Override
    public int compareTo(Money other) {
        return Long.compare(cents, other.cents);
    }

    /** For example $1,234.50 or -$20.00. */
    @Override
    public String toString() {
        return (cents < 0 ? "-" : "") + String.format(Locale.US, "$%,.2f", BigDecimal.valueOf(cents, 2).abs());
    }
}
