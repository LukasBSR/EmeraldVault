package dev.lukasbsr.emeraldvault.util;

public class AmountParser {

    public static long parse(String input, long max) {
        if (input == null) return -1;
        String s = input.trim().toLowerCase();

        if (s.equals("all")) return max;
        if (s.equals("half")) return max / 2;

        try {
            long result;
            if (s.endsWith("m")) {
                double val = Double.parseDouble(s.substring(0, s.length() - 1)) * 1_000_000;
                if (!Double.isFinite(val) || val <= 0 || val > Long.MAX_VALUE) return -1;
                result = (long) val;
            } else if (s.endsWith("k")) {
                double val = Double.parseDouble(s.substring(0, s.length() - 1)) * 1_000;
                if (!Double.isFinite(val) || val <= 0 || val > Long.MAX_VALUE) return -1;
                result = (long) val;
            } else {
                // Use Long.parseLong for exact integer parsing — throws on overflow automatically
                result = Long.parseLong(s);
            }
            return result > 0 ? result : -1;
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
