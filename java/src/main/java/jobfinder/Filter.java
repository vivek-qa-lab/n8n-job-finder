package jobfinder;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Decides two things for a raw listing:
 * 1) is it a QA / SDET job (keywords in title or tags)?
 * 2) can the user (in India) apply? India, Worldwide remote, Uncertain, or dropped.
 * These are the same rules as the "Filter QA jobs" node in the n8n version.
 */
public final class Filter {
    static final List<String> KEYWORDS = Arrays.asList(
            "qa", "sdet", "quality assurance", "test engineer", "tester", "automation test",
            "software test", "selenium", "quality engineer", "test automation");
    static final List<String> INDIA_WORDS = Arrays.asList(
            "india", "hyderabad", "bangalore", "bengaluru", "chennai", "pune", "mumbai",
            "delhi", "noida", "gurgaon", "gurugram", "telangana", "kolkata");
    static final List<String> WORLD_WORDS = Arrays.asList(
            "worldwide", "anywhere", "global", "any location");
    static final List<String> REGION_WORDS = Arrays.asList(
            "apac", "asia", "apj", "south asia", "emea", "mena");

    private static final Pattern EXCLUDES_1 = Pattern.compile(
            "(excluding|exclude|except|not|outside|no)\\s+(of\\s+)?(india|apac|asia)");
    private static final Pattern EXCLUDES_2 = Pattern.compile(
            "(india|apac|asia)\\s+(excluded|not eligible|not allowed)");

    private Filter() { }

    /** True when the title or tags contain a QA keyword as a whole word. */
    public static boolean matchesKeywords(String title, String tags) {
        String text = ((title == null ? "" : title) + " " + (tags == null ? "" : tags))
                .toLowerCase(Locale.ROOT);
        for (String k : KEYWORDS) {
            if (Pattern.compile("(^|[^a-z])" + Pattern.quote(k) + "([^a-z]|$)").matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the eligibility label, or null when the listing should be dropped.
     */
    public static String eligibility(String location) {
        String loc = (location == null ? "" : location).toLowerCase(Locale.ROOT);
        if (EXCLUDES_1.matcher(loc).find() || EXCLUDES_2.matcher(loc).find()) {
            return null;
        }
        if (containsAny(loc, INDIA_WORDS)) return "India";
        if (containsAny(loc, WORLD_WORDS)) return "Worldwide remote";
        if (containsAny(loc, REGION_WORDS)) return "Uncertain (regional only, India not stated)";
        String t = loc.trim();
        if (t.isEmpty() || t.equals("remote")) return "Uncertain (location not stated)";
        return null; // region-locked somewhere else (Europe, US, ...)
    }

    /** Builds a Job if it passes both checks, otherwise null. */
    public static Job toJob(String title, String company, String location, String url,
                            String source, String date, String tags) {
        if (isBlank(title) || isBlank(url)) return null;
        if (!matchesKeywords(title, tags)) return null;
        String elig = eligibility(location);
        if (elig == null) return null;
        return new Job(title, nz(company), nz(location), elig, url, source, nz(date));
    }

    private static boolean containsAny(String loc, List<String> words) {
        for (String w : words) if (loc.contains(w)) return true;
        return false;
    }
    private static boolean isBlank(String s) { return s == null || s.isEmpty(); }
    private static String nz(String s) { return s == null ? "" : s; }
}
