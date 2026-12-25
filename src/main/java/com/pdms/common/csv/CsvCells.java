package com.pdms.common.csv;

public final class CsvCells {
    private CsvCells() {}

    // CSV quoting alone does not prevent spreadsheets interpreting a cell as a formula.
    public static String safe(String value) {
        if (value == null || value.isEmpty()) return value;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if ("\t\r\n".indexOf(c) >= 0) return "'" + value;
            if (Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\uFEFF') continue;
            if ("=+-@＝＋－＠".indexOf(c) >= 0) return "'" + value;
            break;
        }
        return value;
    }
}
