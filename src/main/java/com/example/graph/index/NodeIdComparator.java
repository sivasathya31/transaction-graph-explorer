package com.example.graph.index;

import java.util.Comparator;

/**
 * Orders ids "naturally": a shared text prefix is compared as text and a trailing
 * number as a number, so N2 sorts before N10. Ids are never assumed to arrive sorted.
 */
public final class NodeIdComparator implements Comparator<String> {

    public static final NodeIdComparator INSTANCE = new NodeIdComparator();

    private NodeIdComparator() {
    }

    @Override
    public int compare(String a, String b) {
        int splitA = digitSuffixStart(a);
        int splitB = digitSuffixStart(b);
        int byPrefix = a.substring(0, splitA).compareTo(b.substring(0, splitB));
        if (byPrefix != 0) {
            return byPrefix;
        }
        String numA = a.substring(splitA);
        String numB = b.substring(splitB);
        if (numA.isEmpty() || numB.isEmpty()) {
            return a.compareTo(b);
        }
        // Compare digit strings by length first (after dropping leading zeros), so no overflow.
        String trimmedA = numA.replaceFirst("^0+(?=.)", "");
        String trimmedB = numB.replaceFirst("^0+(?=.)", "");
        int byLength = Integer.compare(trimmedA.length(), trimmedB.length());
        if (byLength != 0) {
            return byLength;
        }
        int byValue = trimmedA.compareTo(trimmedB);
        return byValue != 0 ? byValue : a.compareTo(b);
    }

    private static int digitSuffixStart(String s) {
        int i = s.length();
        while (i > 0 && Character.isDigit(s.charAt(i - 1))) {
            i--;
        }
        return i;
    }
}
