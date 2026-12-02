package mxmsg;

import java.util.Map;

/** Minor units. No floating point. Scale is the ISO 4217 exponent. */
public record Money(String currency, int scale, long minor) {
    private static final Map<String, Integer> SCALE = Map.ofEntries(
            Map.entry("EUR", 2),
            Map.entry("USD", 2),
            Map.entry("GBP", 2),
            Map.entry("CHF", 2),
            Map.entry("UAH", 2),
            Map.entry("PLN", 2),
            Map.entry("SEK", 2),
            Map.entry("NOK", 2),
            Map.entry("DKK", 2),
            Map.entry("CZK", 2),
            Map.entry("RON", 2),
            Map.entry("BGN", 2),
            Map.entry("JPY", 0));

    public Money {
        if (currency == null) {
            throw new MxException("BAD_MONEY", "currency is required");
        }
        Integer known = SCALE.get(currency);
        if (known == null || known != scale) {
            throw new MxException("BAD_MONEY", "unsupported currency " + currency);
        }
        if (minor < 0) {
            throw new MxException("BAD_MONEY", "negative amount");
        }
    }

    public static Money of(String currency, long minor) {
        if (currency == null) {
            throw new MxException("BAD_MONEY", "currency is required");
        }
        Integer scale = SCALE.get(currency);
        if (scale == null) {
            throw new MxException("BAD_MONEY", "unsupported currency " + currency);
        }
        return new Money(currency, scale, minor);
    }

    public static Money parse(String currency, String decimal) {
        Money probe = of(currency, 0);
        int scale = probe.scale;
        if (decimal == null || !decimal.matches(scale == 0
                ? "0|[1-9][0-9]*"
                : "(0|[1-9][0-9]*)\\.[0-9]{" + scale + "}")) {
            throw new MxException("BAD_MONEY", "amount " + decimal);
        }
        String digits = decimal.replace(".", "");
        if (digits.length() > 19) {
            throw new MxException("BAD_MONEY", "amount too long");
        }
        try {
            return new Money(currency, scale, Long.parseLong(digits));
        } catch (NumberFormatException e) {
            throw new MxException("BAD_MONEY", "amount overflow");
        }
    }

    public String format() {
        if (scale == 0) {
            return Long.toString(minor);
        }
        String s = Long.toString(minor);
        if (s.length() <= scale) {
            s = "0".repeat(scale + 1 - s.length()) + s;
        }
        int cut = s.length() - scale;
        return s.substring(0, cut) + "." + s.substring(cut);
    }

    public Money plus(Money other) {
        if (other == null) {
            throw new MxException("BAD_MONEY", "other amount is required");
        }
        if (!currency.equals(other.currency)) {
            throw new MxException("BAD_MONEY", "mixed currencies");
        }
        try {
            return new Money(currency, scale, Math.addExact(minor, other.minor));
        } catch (ArithmeticException e) {
            throw new MxException("BAD_MONEY", "sum overflow");
        }
    }
}
