package br.asthen.essentials.core;

import java.util.regex.Pattern;

public final class Names {
    /** Letters (accents included), digits, _ and -, up to 24 characters. */
    private static final Pattern PLACE = Pattern.compile("^[\\p{L}\\p{N}_-]{1,24}$");

    private static final Pattern CLAN = Pattern.compile("^[\\p{L}\\p{N}_-]{1,25}$");
    private static final Pattern TAG = Pattern.compile("^[\\p{L}\\p{N}]{1,6}$");
    /** Colour/format codes: § (or &) plus a digit or letter, as in Minecraft. */
    private static final Pattern CODE = Pattern.compile("§[0-9a-fk-orA-FK-OR]");

    private Names() {
    }

    public static boolean validPlace(String s) {
        return s != null && PLACE.matcher(s).matches();
    }

    /** Clan name: letters (accents included), digits, _ and -, up to 25 characters, no spaces. */
    public static boolean validClan(String s) {
        return s != null && CLAN.matcher(s).matches();
    }

    /** Turns & colour codes into §, so both can be typed. */
    public static String normalizeTag(String s) {
        return s == null ? "" : s.trim().replaceAll("&(?=[0-9a-fk-orA-FK-OR])", "§");
    }

    /** The tag without colour codes (what Java players and the tag-uniqueness check see). */
    public static String plainTag(String s) {
        return s == null ? "" : CODE.matcher(s).replaceAll("");
    }

    /** Clan tag: up to 6 letters/digits, optionally with colour codes (§6, &c...) that do not count as characters. */
    public static boolean validTag(String s) {
        return s != null && TAG.matcher(plainTag(normalizeTag(s))).matches() && !plainTag(normalizeTag(s)).contains("§");
    }
}
