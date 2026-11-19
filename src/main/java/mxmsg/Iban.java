package mxmsg;

import java.math.BigInteger;
import java.util.Map;

/** ISO 13616. Check digit is mod 97, remainder 1. */
public final class Iban {
    private static final Map<String, Integer> LENGTH = Map.ofEntries(
            Map.entry("AT", 20),
            Map.entry("BE", 16),
            Map.entry("BG", 22),
            Map.entry("CH", 21),
            Map.entry("CZ", 24),
            Map.entry("DE", 22),
            Map.entry("DK", 18),
            Map.entry("EE", 20),
            Map.entry("ES", 24),
            Map.entry("FI", 18),
            Map.entry("FR", 27),
            Map.entry("GB", 22),
            Map.entry("GR", 27),
            Map.entry("HR", 21),
            Map.entry("HU", 28),
            Map.entry("IE", 22),
            Map.entry("IS", 26),
            Map.entry("IT", 27),
            Map.entry("LI", 21),
            Map.entry("LT", 20),
            Map.entry("LU", 20),
            Map.entry("LV", 21),
            Map.entry("NL", 18),
            Map.entry("NO", 15),
            Map.entry("PL", 28),
            Map.entry("PT", 25),
            Map.entry("RO", 24),
            Map.entry("SA", 24),
            Map.entry("SE", 24),
            Map.entry("SI", 19),
            Map.entry("SK", 24),
            Map.entry("UA", 29));

    private Iban() {}

    public static String normalize(String raw) {
        if (raw == null) {
            throw new MxException("BAD_IBAN", "missing");
        }
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == ' ' || c == '\t') {
                continue;
            }
            if (c >= 'a' && c <= 'z') {
                c = (char) (c - 'a' + 'A');
            }
            sb.append(c);
        }
        return sb.toString();
    }

    public static String validate(String raw) {
        String iban = normalize(raw);
        if (iban.length() < 5 || !iban.substring(0, 2).matches("[A-Z]{2}") || !iban.substring(2, 4).matches("[0-9]{2}")) {
            throw new MxException("BAD_IBAN", "shape");
        }
        Integer expected = LENGTH.get(iban.substring(0, 2));
        if (expected == null || iban.length() != expected) {
            throw new MxException("BAD_IBAN", "length");
        }
        for (int i = 4; i < iban.length(); i++) {
            char c = iban.charAt(i);
            if (!((c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9'))) {
                throw new MxException("BAD_IBAN", "character");
            }
        }
        if (mod97(iban) != 1) {
            throw new MxException("BAD_IBAN", "check digits");
        }
        return iban;
    }

    /** country is two letters, bban is the national part without the check digits. */
    public static String withCheck(String country, String bban) {
        if (country == null || !country.matches("[A-Z]{2}")) {
            throw new MxException("BAD_IBAN", "country");
        }
        Integer expected = LENGTH.get(country);
        if (expected == null || bban == null || bban.length() != expected - 4) {
            throw new MxException("BAD_IBAN", "bban length");
        }
        int check = 98 - mod97(country + "00" + bban);
        return validate(country + (check < 10 ? "0" : "") + check + bban);
    }

    static int mod97(String iban) {
        String moved = iban.substring(4) + iban.substring(0, 4);
        StringBuilder digits = new StringBuilder(moved.length() * 2);
        for (int i = 0; i < moved.length(); i++) {
            char c = moved.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            } else if (c >= 'A' && c <= 'Z') {
                digits.append(c - 'A' + 10);
            } else {
                throw new MxException("BAD_IBAN", "character");
            }
        }
        return new BigInteger(digits.toString()).mod(BigInteger.valueOf(97)).intValue();
    }
}
