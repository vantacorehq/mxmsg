package mxmsg;

public final class Rules {
    private Rules() {}

    public static String bic(String raw) {
        if (raw == null) {
            throw new MxException("BAD_BIC", "missing");
        }
        String bic = raw.trim();
        if (!bic.equals(raw) || !bic.matches("[A-Z]{4}[A-Z]{2}[A-Z0-9]{2}([A-Z0-9]{3})?")) {
            throw new MxException("BAD_BIC", raw);
        }
        return bic;
    }

    public static String uetr(String raw) {
        if (raw == null) {
            throw new MxException("BAD_UETR", "missing");
        }
        String u = raw.toLowerCase();
        if (!u.equals(raw.toLowerCase()) || !u.matches("[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}")) {
            throw new MxException("BAD_UETR", raw);
        }
        return u;
    }

    public static String token(String raw, int max, String code) {
        if (raw == null || raw.isEmpty() || raw.length() > max || !raw.equals(raw.trim())) {
            throw new MxException(code, "length");
        }
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < 0x20 || c == 0x7f) {
                throw new MxException(code, "control character");
            }
        }
        return raw;
    }

    public static String country(String raw) {
        if (raw == null || !raw.matches("[A-Z]{2}")) {
            throw new MxException("BAD_ADDRESS", "country");
        }
        return raw;
    }

    public static String date(String raw) {
        if (raw == null || !raw.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
            throw new MxException("BAD_DATE", raw);
        }
        int y = Integer.parseInt(raw.substring(0, 4));
        int m = Integer.parseInt(raw.substring(5, 7));
        int d = Integer.parseInt(raw.substring(8, 10));
        if (y < 2000 || y > 2100 || m < 1 || m > 12 || d < 1 || d > days(y, m)) {
            throw new MxException("BAD_DATE", raw);
        }
        return raw;
    }

    public static String dateTime(String raw) {
        if (raw == null || !raw.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z")) {
            throw new MxException("BAD_DATE", raw);
        }
        date(raw.substring(0, 10));
        int h = Integer.parseInt(raw.substring(11, 13));
        int min = Integer.parseInt(raw.substring(14, 16));
        int s = Integer.parseInt(raw.substring(17, 19));
        if (h > 23 || min > 59 || s > 59) {
            throw new MxException("BAD_DATE", raw);
        }
        return raw;
    }

    public static String optional(String raw, int max, String code) {
        if (raw == null) {
            return null;
        }
        return token(raw, max, code);
    }

    private static int days(int y, int m) {
        return switch (m) {
            case 1, 3, 5, 7, 8, 10, 12 -> 31;
            case 4, 6, 9, 11 -> 30;
            case 2 -> leap(y) ? 29 : 28;
            default -> 0;
        };
    }

    private static boolean leap(int y) {
        return y % 4 == 0 && (y % 100 != 0 || y % 400 == 0);
    }
}
