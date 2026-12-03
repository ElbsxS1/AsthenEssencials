package br.asthen.essentials.core;

import java.util.regex.Pattern;

public final class Names {
    /** Letters (accents included), digits, _ and -, up to 24 characters. */
    private static final Pattern PLACE = Pattern.compile("^[\\p{L}\\p{N}_-]{1,24}$");

    private static final Pattern CLAN = Pattern.compile("^[\\p{L}\\p{N}_-]{1,25}$");
    private static final Pattern TAG = Pattern.compile("^[\\p{L}\\p{N}]{1,6}$");

    private Names() {
    }

    public static boolean validPlace(String s) {
        return s != null && PLACE.matcher(s).matches();
    }

    /** Clan name: letters (accents included), digits, _ and -, up to 25 characters, no spaces. */
    public static boolean validClan(String s) {
        return s != null && CLAN.matcher(s).matches();
    }

    /** Clan tag: letters and digits, up to 6 characters. */
    public static boolean validTag(String s) {
        return s != null && TAG.matcher(s).matches();
    }
}
