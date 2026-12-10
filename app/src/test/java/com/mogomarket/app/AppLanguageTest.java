package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import org.junit.BeforeClass;
import org.junit.Test;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

public class AppLanguageTest {

    @BeforeClass
    public static void loadDictionary() throws IOException {
        try (InputStream in = new FileInputStream("src/main/assets/he.tsv")) {
            AppLanguage.loadForTest(in);
        }
    }

    @Test
    public void translatesTextWithValuesInIt() {
        assertEquals("AAPL מהווה 35.2% מהתיק",
                AppLanguage.tr("AAPL is 35.2% of your portfolio"));
        assertEquals("שליחה אל: name@example.com",
                AppLanguage.tr("Send to: name@example.com"));
        assertEquals("יובאו 12 עסקאות", AppLanguage.tr("12 trades imported"));
    }

    @Test
    public void translatesEveryLineOfALongerText() {
        assertEquals("לקנות 10 מניות\nשווי הפוזיציה: $1,500.00 (15.0% מהחשבון)",
                AppLanguage.tr("Buy 10 shares\nPosition value: $1,500.00 (15.0% of account)"));
    }

    @Test
    public void neverLeavesAHalfTranslatedSentence() {
        String unknown = "Some brand new sentence about the market and your trades today";
        assertEquals(unknown, AppLanguage.tr(unknown));
    }

    @Test
    public void screensThatUsedToBeMixedHaveNoEnglishWords() {
        String[] texts = {
                "My Stocks", "Don't have an account? Register now!", "Chart options",
                "Stop sharing?", "Delete ALL drawings", "Trading Simulator",
                "Cash / buying power: $1,000.00", "Close Position - AAPL",
        };
        List<String> mixed = new ArrayList<>();
        for (String text : texts) {
            String hebrew = AppLanguage.tr(text).replace("AAPL", "");
            if (hebrew.matches("(?s).*[A-Za-z].*")) mixed.add(hebrew);
        }
        assertFalse(mixed.toString(), !mixed.isEmpty());
    }
}
