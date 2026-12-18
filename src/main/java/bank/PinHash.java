package bank;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.regex.Pattern;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/**
 * Lets the bank check a PIN without storing it. Every hash has its own random salt, so two customers
 * with the same PIN have different hashes.
 */
public final class PinHash {
    /** Slow on purpose, so that trying many PINs takes a long time. */
    public static final int DEFAULT_ROUNDS = 600_000;

    private static final Pattern PIN = Pattern.compile("\\d{4,12}");
    private static final int SALT_BYTES = 16;
    private static final int HASH_BITS = 256;

    private final int rounds;
    private final byte[] salt;
    private final byte[] hash;

    private PinHash(int rounds, byte[] salt, byte[] hash) {
        this.rounds = rounds;
        this.salt = salt;
        this.hash = hash;
    }

    static PinHash create(String pin, int rounds) {
        if (!PIN.matcher(pin).matches()) {
            throw new BankException("A PIN needs 4 to 12 digits.");
        }
        byte[] salt = new byte[SALT_BYTES];
        new SecureRandom().nextBytes(salt);
        return new PinHash(rounds, salt, compute(pin, salt, rounds));
    }

    boolean matches(String pin) {
        // Takes the same time wherever the first difference is
        return MessageDigest.isEqual(hash, compute(pin, salt, rounds));
    }

    static PinHash parse(String text) {
        String[] parts = text.split(":", -1);
        if (parts.length != 3) {
            throw new IllegalArgumentException("not a PIN hash");
        }
        Base64.Decoder decoder = Base64.getDecoder();
        return new PinHash(Integer.parseInt(parts[0]), decoder.decode(parts[1]), decoder.decode(parts[2]));
    }

    @Override
    public String toString() {
        Base64.Encoder encoder = Base64.getEncoder();
        return rounds + ":" + encoder.encodeToString(salt) + ":" + encoder.encodeToString(hash);
    }

    private static byte[] compute(String pin, byte[] salt, int rounds) {
        try {
            PBEKeySpec spec = new PBEKeySpec(pin.toCharArray(), salt, rounds, HASH_BITS);
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);  // Every version of Java has this algorithm
        }
    }
}
