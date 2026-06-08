package com.peerpay.util;

import java.math.BigDecimal;

public class Validators {

    public static void requireNotBlank(String s, String msg) {
        if (s == null || s.trim().isEmpty()) throw new IllegalArgumentException(msg);
    }

    public static void requirePhone(String phone) {
        requireNotBlank(phone, "Phone is required.");
        String p = phone.replaceAll("\\s+","");
        if (!p.matches("^\\+\\d{8,15}$"))
            throw new IllegalArgumentException("Phone must look like +4072xxxxxxx.");
    }

    public static void requireIbanMasked(String iban) {
        requireNotBlank(iban, "IBAN is required.");
        String x = iban.replaceAll("\\s+","");
        if (!x.matches("^[A-Z]{2}[A-Z0-9*]{6,}$"))
            throw new IllegalArgumentException("Masked IBAN must start like ROxx****…");
    }

    public static void requireAmount(String amountText) {
        requireNotBlank(amountText, "Amount is required.");
        BigDecimal v;
        try { v = new BigDecimal(amountText.trim()); }
        catch (Exception e) { throw new IllegalArgumentException("Invalid amount."); }
        if (v.compareTo(BigDecimal.ZERO) <= 0)
            throw new IllegalArgumentException("Amount must be > 0.");
        if (v.scale() > 2)
            throw new IllegalArgumentException("Amount must have max 2 decimals.");
    }

    public static void requireSqlSafe(String sql) {
        requireNotBlank(sql, "Write SQL first.");
        String s = sql.trim().toLowerCase();

        if (s.startsWith("drop ") || s.contains(" drop "))
            throw new IllegalArgumentException("DROP is blocked in UI.");
        if (s.startsWith("truncate ") || s.contains(" truncate "))
            throw new IllegalArgumentException("TRUNCATE is blocked in UI.");
    }
}
