package com.mogomarket.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class DidYouKnowTest {

    @Test
    public void everyTipHasBothLanguages() {
        assertTrue(DidYouKnow.TIPS.size() >= 40);
        Set<String> seen = new HashSet<>();
        for (DidYouKnow.Tip tip : DidYouKnow.TIPS) {
            assertTrue(tip.en.trim().length() > 20);
            assertTrue(tip.he.trim().length() > 20);
            assertTrue("Hebrew text: " + tip.en, tip.he.matches("(?s).*[\\u05D0-\\u05EA].*"));
            assertTrue("English text: " + tip.en, tip.en.matches("(?s).*[A-Za-z].*"));
            assertTrue("duplicate tip: " + tip.en, seen.add(tip.en));
        }
    }

    @Test
    public void theOrderShowsEveryTipOnceAndDependsOnlyOnTheSeed() {
        int n = DidYouKnow.TIPS.size();
        int[] a = DidYouKnow.order(12345L, n);
        int[] b = DidYouKnow.order(12345L, n);
        Set<Integer> all = new HashSet<>();
        for (int i = 0; i < n; i++) {
            assertEquals(a[i], b[i]);
            all.add(a[i]);
        }
        assertEquals(n, all.size());
    }
}
