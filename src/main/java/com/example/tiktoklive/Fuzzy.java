package com.example.tiktoklive;

import java.util.Arrays;
import java.util.Collection;

/** Typo-tolerant matching ("netheire chestplat" -> netherite_chestplate). */
final class Fuzzy {
    record Match(String key, double score) {}

    /** How many typos we forgive for a word of this length. level 1 = strict, 2 = normal, 3 = loose. */
    static int allowed(int len, int level) {
        switch (level) {
            case 1:  return len <= 5 ? 0 : len <= 9 ? 1 : 2;
            case 2:  return len <= 3 ? 0 : len <= 5 ? 1 : len <= 9 ? 2 : 3;
            case 3:  return len <= 3 ? 1 : len <= 5 ? 2 : len <= 9 ? 3 : 4;
            default: return 0;
        }
    }

    /** Edit distance where swapping two neighbouring letters counts as one typo. */
    static int dist(String a, String b) {
        int n = a.length(), m = b.length();
        int[][] d = new int[n + 1][m + 1];
        for (int i = 0; i <= n; i++) d[i][0] = i;
        for (int j = 0; j <= m; j++) d[0][j] = j;
        for (int i = 1; i <= n; i++) {
            for (int j = 1; j <= m; j++) {
                int cost = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[i][j] = Math.min(Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1), d[i - 1][j - 1] + cost);
                if (i > 1 && j > 1 && a.charAt(i - 1) == b.charAt(j - 2) && a.charAt(i - 2) == b.charAt(j - 1)) {
                    d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
                }
            }
        }
        return d[n][m];
    }

    private static String sortTokens(String s) {
        String[] t = s.split("_");
        Arrays.sort(t);
        return String.join("_", t);
    }

    /** Best candidate within the typo allowance, or null. Handles prefixes ("chestplat") and swapped word order. */
    static Match best(String key, Collection<String> candidates, int level) {
        if (level <= 0 || key.length() < 3) return null;
        int allowed = allowed(key.length(), level);
        String sortedKey = sortTokens(key);
        Match best = null;
        for (String c : candidates) {
            int dl = Math.abs(c.length() - key.length());
            double score;
            if (key.length() >= 5 && c.startsWith(key)) {
                score = 1 + dl * 0.01;                       // they typed the start of the name
            } else {
                if (dl > allowed) continue;
                int d = dist(key, c);
                if (c.indexOf('_') > 0) d = Math.min(d, dist(sortedKey, sortTokens(c)));
                if (d > allowed) continue;
                if (d >= 2 && key.charAt(0) != c.charAt(0)) continue;   // bigger typos must at least start right
                score = d + dl * 0.001;
            }
            if (best == null || score < best.score() || (score == best.score() && c.length() < best.key().length())) {
                best = new Match(c, score);
            }
        }
        return best;
    }
    private Fuzzy() {}
}
