package dev.bananakeyboard;

/** A language's letters: three rows, and the accents a held letter offers (its own language's first). */
final class Layout {
    final String id, name; final String[] rows; private final String[] alts;
    private Layout(String id, String name, String rows, String... alts) { this.id = id; this.name = name; this.rows = rows.split(" "); this.alts = alts; }

    static final Layout[] ALL = {
        new Layout("en", "English", "qwertyuiop asdfghjkl zxcvbnm"),
        new Layout("pt", "Português", "qwertyuiop asdfghjklç zxcvbnm", "aãáâà", "eéê", "ií", "oõóô", "uúü"),
        new Layout("es", "Español", "qwertyuiop asdfghjklñ zxcvbnm"),
        new Layout("fr", "Français", "azertyuiop qsdfghjklm wxcvbn'", "aàâæ", "eéèêë", "iîï", "oôœ", "uùûü"),
        new Layout("de", "Deutsch", "qwertzuiopü asdfghjklöä yxcvbnm", "aäàâ", "oöôó", "uüùû") };
    private static final String[] COMMON = { "aáàâãäåæ", "eéêèë", "iíìîï", "oóôõòöøœ", "uúüùû", "cç", "nñ", "sß", "yýÿ" };

    /** The accents of a (lower case) letter; "" for none. */
    String alts(String letter) {
        for (String a : alts) if (a.startsWith(letter)) return a.substring(1);
        for (String a : COMMON) if (a.startsWith(letter)) return a.substring(1);
        return "";
    }
    /** One letter as a capital: always one letter (Java makes "SS" of "ß"), whatever the device's language. */
    static String upper(String s) { return s.equals("ß") ? "ẞ" : s.toUpperCase(java.util.Locale.ROOT); }
}
