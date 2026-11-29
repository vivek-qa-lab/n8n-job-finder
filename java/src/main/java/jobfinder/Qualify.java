package jobfinder;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rough "is this realistic for ~3 years of QA experience?" check.
 * It only reads the title and, when the source gives one, the description text.
 * It is a heuristic, not a promise: always read the posting.
 */
public final class Qualify {
    public static final String MATCH = "Match";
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

    /** Largest "N years" figure (1..15) found in the text, or -1 when none. Approximate. */
    public static int requiredYears(String description) {
        if (description == null || description.isEmpty()) return -1;
        String text = description.replaceAll("<[^>]*>", " ").toLowerCase(Locale.ROOT);
        Matcher m = YEARS.matcher(text);
        int best = -1;
        while (m.find()) {
            int n = Integer.parseInt(m.group(1));
            if (n >= 1 && n <= 15 && n > best) best = n;
        }
        return best;
    }

    /** Returns a copy of the job with fit and note set. */
    public static Job assess(Job j, String description) {
        String title = j.getTitle().toLowerCase(Locale.ROOT);
        int years = requiredYears(description);
        String yearsNote = years < 0 ? "years not stated" : "posting mentions up to " + years + " years (approx)";
        if (TOO_SENIOR_TITLE.matcher(title).find()) {
            return j.withFit(TOO_SENIOR, "senior-level title; " + yearsNote);
        }
        if (years >= 8) return j.withFit(TOO_SENIOR, yearsNote);
        if (STRETCH_TITLE.matcher(title).find() || years > USER_YEARS + 1) {
            return j.withFit(STRETCH, (STRETCH_TITLE.matcher(title).find() ? "senior/lead title; " : "") + yearsNote);
        }
        return j.withFit(MATCH, yearsNote);
    }
}
