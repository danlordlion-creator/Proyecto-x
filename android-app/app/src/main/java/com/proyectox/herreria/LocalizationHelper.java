package com.proyectox.herreria;

import java.util.Locale;

public class LocalizationHelper {

    public static class LanguageEntry {
        public final String displayName;
        public final String defaultCurrencyCode;
        public final String defaultCurrencySymbol;

        public LanguageEntry(String displayName, String code, String symbol) {
            this.displayName = displayName;
            this.defaultCurrencyCode = code;
            this.defaultCurrencySymbol = symbol;
        }

        @Override
        public String toString() {
            return displayName;
        }
    }

    public static final LanguageEntry[] LANGUAGES = new LanguageEntry[]{
            new LanguageEntry("Español (ES/MX)", "MXN", "$"),
            new LanguageEntry("English (US)", "USD", "$"),
            new LanguageEntry("English (UK)", "GBP", "£"),
            new LanguageEntry("Français", "EUR", "€"),
            new LanguageEntry("Deutsch", "EUR", "€"),
            new LanguageEntry("Português (BR)", "BRL", "R$"),
            new LanguageEntry("Italiano", "EUR", "€"),
            new LanguageEntry("中文 (简体)", "CNY", "¥"),
            new LanguageEntry("日本語", "JPY", "¥"),
            new LanguageEntry("한국어", "KRW", "₩"),
            new LanguageEntry("العربية", "AED", "د.إ"),
            new LanguageEntry("Русский", "RUB", "₽"),
            new LanguageEntry("हिन्दी", "INR", "₹"),
            new LanguageEntry("Nederlands", "EUR", "€"),
            new LanguageEntry("Polski", "PLN", "zł"),
            new LanguageEntry("Türkçe", "TRY", "₺"),
            new LanguageEntry("Українська", "UAH", "₴"),
            new LanguageEntry("Tiếng Việt", "VND", "₫"),
            new LanguageEntry("Bahasa Indonesia", "IDR", "Rp"),
            new LanguageEntry("ไทย", "THB", "฿"),
            new LanguageEntry("Svenska", "SEK", "kr")
    };

    public static final String[] CURRENCIES = new String[]{
            "MXN $", "USD $", "EUR €", "GBP £", "BRL R$", "CAD CA$",
            "CNY ¥", "JPY ¥", "KRW ₩", "AED د.إ", "RUB ₽", "INR ₹",
            "PLN zł", "TRY ₺", "UAH ₴", "VND ₫", "IDR Rp", "THB ฿", "SEK kr"
    };

    public static String currencySymbolFromItem(String item) {
        if (item == null) return "$";
        int idx = item.indexOf(' ');
        return (idx > 0 && idx + 1 < item.length()) ? item.substring(idx + 1).trim() : "$";
    }

    public static String currencyCodeFromItem(String item) {
        if (item == null) return "MXN";
        int idx = item.indexOf(' ');
        return (idx > 0) ? item.substring(0, idx).trim() : item.trim();
    }

    public static String formatLength(double cm, ProjectModel.UnitSystem system) {
        if (system == ProjectModel.UnitSystem.IMPERIAL) {
            return String.format(Locale.US, "%.2f in", cm / 2.54);
        }
        return String.format(Locale.US, "%.2f cm", cm);
    }

    public static String formatShortLength(double cm, ProjectModel.UnitSystem system) {
        if (system == ProjectModel.UnitSystem.IMPERIAL) {
            return String.format(Locale.US, "%.1f in", cm / 2.54);
        }
        return String.format(Locale.US, "%.1f cm", cm);
    }

    public static String formatProfileDims(double sideAIn, double sideBIn, boolean edgeOn, ProjectModel.UnitSystem system) {
        double faceCm = (edgeOn ? sideBIn : sideAIn) * 2.54;
        double depthCm = (edgeOn ? sideAIn : sideBIn) * 2.54;
        return formatShortLength(faceCm, system) + " x " + formatShortLength(depthCm, system);
    }

    public static String formatStockLength(double stockLenM, ProjectModel.UnitSystem system) {
        if (system == ProjectModel.UnitSystem.IMPERIAL) {
            double feet = (stockLenM * 100.0) / 30.48;
            return String.format(Locale.US, "%.1f ft", feet);
        }
        return String.format(Locale.US, "%.2f m", stockLenM);
    }

    public static double toCmFromInput(double val, ProjectModel.UnitSystem system) {
        return (system == ProjectModel.UnitSystem.IMPERIAL) ? (val * 2.54) : val;
    }

    public static double fromCmToInput(double cm, ProjectModel.UnitSystem system) {
        return (system == ProjectModel.UnitSystem.IMPERIAL) ? (cm / 2.54) : cm;
    }

    public static String formatMoney(double amount, ProjectModel m) {
        return String.format(Locale.US, "%s%.2f %s", m.currencySymbol, amount, m.currencyCode);
    }
}


