package jobfinder;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rough "is this worth a look for ~3 years of QA experience?" check.
 * It only reads the title and, when the source gives one, the description text.
 * It is a heuristic, not a promise: always read the posting.
 */
public final class Qualify {
    public static final String MATCH = "Candidate";
    public static final String STRETCH = "Stretch";
    public static final String TOO_SENIOR = "Too senior";

    private static final Pattern TOO_SENIOR_TITLE = Pattern.compile(
            "(^|[^a-z])(principal|staff|architect|director|head|manager|vp|distinguished|fellow)([^a-z]|$)");
    private static final Pattern STRETCH_TITLE = Pattern.compile(
            "(^|[^a-z])(senior|sr|lead|iii|iv)([^a-z]|$)");
    private static final Pattern YEARS = Pattern.compile(
            "(\\d{1,2})\\s*(?:\\+|\\s*-\\s*\\d{1,2}|\\s*to\\s*\\d{1,2})?\\s*\\+?\\s*(?:years|yrs|year)");
    private static final int USER_YEARS = 3;

    private Qualify() { }

    private static final Pattern OPTIONAL_LINE = Pattern.compile(
            "preferred|nice to have|good to have|bonus|a plus|desirable|optional|not required");

    /**
     * Years of experience the posting asks for, or -1 when none found. Approximate.
     * - "2-4 years" counts as 2 (the lower bound is the requirement).
     * - "4+ years" counts as 4.
     * - Lines that say preferred / nice to have / bonus / plus are ignored.
     * - The largest remaining figure (1..15) wins, so "3 years Java, 5 years overall" gives 5.
     */
    public static int requiredYears(String description) {
        if (description == null || description.isEmpty()) return -1;
        String text = description.replaceAll("<[^>]*>", "\n").toLowerCase(Locale.ROOT);
        int best = -1;
        for (String line : text.split("\\r?\\n")) {
            if (OPTIONAL_LINE.matcher(line).find()) continue;
            Matcher m = YEARS.matcher(line);
            while (m.find()) {
                int n = Integer.parseInt(m.group(1));
                if (n >= 1 && n <= 15 && n > best) best = n;
            }
        }
        return best;
    }

    /** Returns a copy of the job with fit and note set. */
    public static Job assess(Job j, String description) {
        String title = j.getTitle().toLowerCase(Locale.ROOT);
        int years = requiredYears(description);
        String yearsNote = years < 0 ? "years not stated" : "posting asks about " + years + "+ years (automated read, approx)";
        if (TOO_SENIOR_TITLE.matcher(title).find()) {
            return j.withFit(TOO_SENIOR, "senior-level title; " + yearsNote);
        }
        if (years >= 8) return j.withFit(TOO_SENIOR, yearsNote);
        if (STRETCH_TITLE.matcher(title).find() || years > USER_YEARS) {
            return j.withFit(STRETCH, (STRETCH_TITLE.matcher(title).find() ? "senior/lead title; " : "") + yearsNote);
        }
        return j.withFit(MATCH, yearsNote);
    }
}
