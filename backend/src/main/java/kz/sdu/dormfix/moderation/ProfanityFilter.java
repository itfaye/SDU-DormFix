package kz.sdu.dormfix.moderation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * First level of chat moderation: a fast word filter for obscene language in Russian, Kazakh and
 * English (also transliterated, e.g. "blyat", "suka").
 * <p>
 * Plain word lists are easy to get around, so the text is normalised first:
 * <ul>
 *   <li>look-alike letters are unified (a Latin "x" or "y" inside a Russian word, "0" for "о", "3" for "з");</li>
 *   <li>Kazakh letters are folded to their Russian relatives (ә → а, қ → к, і → и …);</li>
 *   <li>stretched letters are collapsed ("хуууй" → "хуй");</li>
 *   <li>letters split by spaces or dots ("х у й", "х.у.й") are joined again;</li>
 *   <li>a mask character stands for any one letter ("х*й", "п#зда").</li>
 * </ul>
 * Entries are matched per word, so an innocent word that only contains a bad stem ("скипидар",
 * "мандарин", "педикюр", "переборка") is not blocked. In the lists a leading {@code ^} means "the word
 * starts with this", {@code =} means "exactly this word", no marker means "anywhere in the word".
 * Insults without obscene words are left to the second (AI) level.
 */
public final class ProfanityFilter {

    private ProfanityFilter() {}

    private enum Mode { CONTAINS, PREFIX, EXACT }

    private record Entry(String stem, Mode mode, boolean keepDoubles) {}

    // ---------- word lists ----------

    private static final String[] CYRILLIC = {
            // Russian
            "хуй", "^хуе", "^хуя", "охуе", "нахуя", "похуя", "ахуе", "прихуе",
            "пизд", "заеб", "наеб", "уеб", "поеб", "ъеб", "ьеб", "выеб", "доеб", "проеб", "долбоеб", "долбаеб",
            "^ебан", "^ебат", "^ебал", "^ебл", "^ебуч", "^ебну", "^ебаш", "^ебис", "^ебен", "^ебыр", "^ебут", "=ебать", "=ебаться",
            "^бляд", "^блят", "^бляц", "=бля",
            "^пидор", "^пидар", "^пидр", "^педераст", "=педик", "=педики", "=педика", "=педиков",
            "^мудак", "^мудил", "^мудач", "^мудоз", "^мудла",
            "^залуп", "^гандон", "^гондон", "^шлюх", "^дроч", "^говн", "^гавн", "^дерьм",
            "=манда", "=манду", "=манды", "=сука", "=суки", "=суку", "=суке", "=сукой", "=сучка", "=сучки", "=сучку", "^сучар",
            "=хер", "=хера", "=херу", "=нахер", "=похер", "^херн",
            "^ублюд", "=мразь", "=мрази", "=тварь", "=твари", "=чмо", "^сволоч", "^выродок", "^подонок", "=урод", "=уроды",
            // Kazakh (after folding қ→к, і→и, ә→а, ө→о, ү→у, ұ→у, ғ→г, ң→н, һ→х)
            "^сикт", "^сикпе", "^сикей", "^сигейин", "^амшык", "^амсик", "^котак", "^жезокш", "^ананды",
    };

    private static final String[] LATIN = {
            // English
            "fuck", "^bullshit", "^cunt", "^motherf", "=shit", "=shits", "^shitt", "^shithead", "^shithole", "^shitshow", "^shitf", "^bitch", "^bastard", "^asshole", "^whore", "=slut", "=sluts", "=slutty", "=douche", "=douchebag",
            "=retard", "=retarded", "=retards", "^wanker", "=twat", "=pussy", "=dick", "=dicks", "^dickhead", "=fag", "=fags",
            "^nigg", "^faggot",
            // Russian and Kazakh written in Latin letters
            "xuy", "huyn", "huev", "huel", "huyl", "nahuy", "pohuy", "ohuen", "ohuet", "ahuen", "huesos", "huila",
            "pizd", "^pidor", "^pidar", "^pidr", "^blyad", "^blyat", "^blya", "=blya", "zaeb", "naeb", "^ebat", "^ebal", "^eban", "^ebuch", "^ebl",
            "=suka", "=suki", "^mudak", "^mudil", "^gandon", "^gondon", "^zalup", "^dolboeb", "^dolbaeb",
            "^sikt", "^sikpe", "^sikey", "^amshyk",
    };

    private static final List<Entry> CYR_ENTRIES = parse(CYRILLIC);
    private static final List<Entry> LAT_ENTRIES = parse(LATIN);

    private static List<Entry> parse(String[] raw) {
        List<Entry> list = new ArrayList<>();
        for (String s : raw) {
            Mode mode = Mode.CONTAINS;
            String stem = s;
            if (s.startsWith("^")) { mode = Mode.PREFIX; stem = s.substring(1); }
            else if (s.startsWith("=")) { mode = Mode.EXACT; stem = s.substring(1); }
            // A stem written with a double letter ("nigg", "faggot") is compared with the word as typed
            // (runs longer than two shortened to two); all other stems with every run shortened to one letter.
            list.add(new Entry(stem, mode, hasDouble(stem)));
        }
        return List.copyOf(list);
    }

    // ---------- public API ----------

    /** The first obscene word found in the text (as typed), or empty if the text is clean. */
    public static Optional<String> find(String text) {
        if (text == null || text.isBlank()) return Optional.empty();
        for (String word : words(text.toLowerCase(Locale.ROOT))) {
            String cyr = toCyrillic(word);
            String lat = toLatin(word);
            // The Cyrillic lists are used only for words that really contain a Cyrillic letter, so an ordinary
            // Latin word that merely looks like one ("Kotak") is not mistaken for it.
            if ((hasCyrillic(word) && hit(cyr, CYR_ENTRIES)) || hit(lat, LAT_ENTRIES)) {
                return Optional.of(word.replace('?', '*'));
            }
        }
        return Optional.empty();
    }

    // ---------- tokenising ----------

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || "*@#$%".indexOf(c) >= 0;
    }

    /** Words of the text, plus the words made by joining runs of three or more single letters ("х у й"). */
    private static Set<String> words(String s) {
        List<String> tokens = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (isWordChar(c)) {
                cur.append(c);
            } else if (cur.length() > 0) {
                tokens.add(cur.toString());
                cur.setLength(0);
            }
        }
        if (cur.length() > 0) tokens.add(cur.toString());

        Set<String> out = new LinkedHashSet<>(tokens);
        StringBuilder run = new StringBuilder();
        int runLen = 0;
        for (int i = 0; i <= tokens.size(); i++) {
            String t = i < tokens.size() ? tokens.get(i) : null;
            if (t != null && t.length() == 1) {
                run.append(t);
                runLen++;
            } else {
                if (runLen >= 3) out.add(run.toString());
                run.setLength(0);
                runLen = 0;
            }
        }
        return out;
    }

    // ---------- normalising ----------

    private static String toCyrillic(String w) {
        StringBuilder b = new StringBuilder(w.length());
        for (char c : w.toCharArray()) {
            b.append(switch (c) {
                case 'a' -> 'а';
                case 'c' -> 'с';
                case 'e' -> 'е';
                case 'h' -> 'н';
                case 'k' -> 'к';
                case 'm' -> 'м';
                case 'o', '0' -> 'о';
                case 'p' -> 'р';
                case 't' -> 'т';
                case 'x' -> 'х';
                case 'y' -> 'у';
                case '3' -> 'з';
                case '6' -> 'б';
                case '@' -> 'а';
                case '$' -> 'с';
                case '*', '#', '%' -> '?';
                case 'ё' -> 'е';
                case 'ә' -> 'а';
                case 'ө' -> 'о';
                case 'ү', 'ұ' -> 'у';
                case 'і' -> 'и';
                case 'ғ' -> 'г';
                case 'қ' -> 'к';
                case 'ң' -> 'н';
                case 'һ' -> 'х';
                default -> c;
            });
        }
        return b.toString();
    }

    private static String toLatin(String w) {
        StringBuilder b = new StringBuilder(w.length());
        for (char c : w.toCharArray()) {
            b.append(switch (c) {
                case 'а' -> 'a';
                case 'е', 'ё' -> 'e';
                case 'о' -> 'o';
                case 'р' -> 'p';
                case 'с' -> 'c';
                case 'х' -> 'x';
                case 'у' -> 'y';
                case 'к' -> 'k';
                case 'м' -> 'm';
                case 'т' -> 't';
                case 'і' -> 'i';
                case '0' -> 'o';
                case '1' -> 'i';
                case '3' -> 'e';
                case '4' -> 'a';
                case '5' -> 's';
                case '7' -> 't';
                case '@' -> 'a';
                case '$' -> 's';
                case '*', '#', '%' -> '?';
                default -> c;
            });
        }
        return b.toString();
    }

    /** Every run of the same letter shortened to {@code max} letters (mask characters are kept as they are). */
    private static String squeeze(String w, int max) {
        StringBuilder b = new StringBuilder(w.length());
        int run = 0;
        char prev = 0;
        for (char c : w.toCharArray()) {
            if (c == prev && c != '?') {
                if (++run > max) continue;
            } else {
                run = 1;
                prev = c;
            }
            b.append(c);
        }
        return b.toString();
    }

    private static boolean hasCyrillic(String w) {
        for (int i = 0; i < w.length(); i++) {
            if (Character.UnicodeScript.of(w.charAt(i)) == Character.UnicodeScript.CYRILLIC) return true;
        }
        return false;
    }

    private static boolean hasDouble(String s) {
        for (int i = 1; i < s.length(); i++) if (s.charAt(i) == s.charAt(i - 1)) return true;
        return false;
    }

    // ---------- matching ----------

    private static boolean hit(String word, List<Entry> entries) {
        String single = squeeze(word, 1);
        String two = squeeze(word, 2);
        for (Entry e : entries) {
            if (matches(e.keepDoubles() ? two : single, e)) return true;
        }
        return false;
    }

    private static boolean matches(String word, Entry e) {
        String stem = e.stem();
        int n = stem.length();
        int len = word.length();
        if (len < n) return false;
        int first = 0;
        int last = len - n;
        if (e.mode() == Mode.PREFIX) last = 0;
        if (e.mode() == Mode.EXACT) {
            if (len != n) return false;
        }
        int maxMask = n >= 5 ? 2 : 1;
        for (int start = first; start <= last; start++) {
            int literal = 0;
            int mask = 0;
            boolean ok = true;
            for (int i = 0; i < n; i++) {
                char c = word.charAt(start + i);
                if (c == '?') { mask++; continue; }
                if (c != stem.charAt(i)) { ok = false; break; }
                literal++;
            }
            if (ok && literal >= 2 && mask <= maxMask) return true;
        }
        return false;
    }
}
