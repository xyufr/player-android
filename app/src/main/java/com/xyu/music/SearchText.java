package com.xyu.music;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Search-only folding; original titles, artists and albums remain unchanged. */
final class SearchText {
    private static final Pattern MARKS=Pattern.compile("\\p{M}+");
    static String normalize(String text){
        return MARKS.matcher(Normalizer.normalize(text.trim().toLowerCase(Locale.ROOT),Normalizer.Form.NFD))
                .replaceAll("").replace("œ","oe").replace("æ","ae");
    }
}
