package jobfinder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.*;
import org.junit.jupiter.api.Test;

/** Tests. Run with: mvn test */
public final class JobFinderTest {
    static void check(String name, boolean ok) { assertTrue(ok, name); }
    static void eq(String name, Object expected, Object actual) { assertEquals(expected, actual, name); }

    @Test
    void filterTests() {
        eq("India city", "India", Filter.eligibility("Hyderabad, India"));
        eq("Indian city only", "India", Filter.eligibility("Pune"));
        eq("worldwide", "Worldwide remote", Filter.eligibility("Worldwide"));
        eq("anywhere", "Worldwide remote", Filter.eligibility("Anywhere in the world"));
        eq("APAC alone is uncertain", "Uncertain (regional only, India not stated)", Filter.eligibility("APAC"));
        eq("blank is uncertain", "Uncertain (location not stated)", Filter.eligibility(""));
        eq("remote is uncertain", "Uncertain (location not stated)", Filter.eligibility("Remote"));
        eq("USA dropped", null, Filter.eligibility("USA Only"));
        eq("Europe dropped", null, Filter.eligibility("Germany"));
        eq("excluding India dropped", null, Filter.eligibility("Worldwide excluding India"));
        eq("not eligible dropped", null, Filter.eligibility("Asia not eligible"));
        check("keyword qa", Filter.matchesKeywords("QA Engineer", ""));
        check("keyword SDET", Filter.matchesKeywords("Senior SDET", ""));
        check("keyword via tags", Filter.matchesKeywords("Engineer", "selenium"));
        check("no partial word (aqua)", !Filter.matchesKeywords("Aqua Designer", ""));
        check("not a QA job", !Filter.matchesKeywords("Java Developer", "backend"));
        check("toJob drops missing url", Filter.toJob("QA Engineer", "A", "India", "", "T", "", "") == null);
        check("toJob keeps good listing", Filter.toJob("QA Engineer", "A", "India", "u", "T", "", "") != null);
    }

    static final String REMOTIVE = "{\"jobs\":[{\"title\":\"QA Engineer\",\"company_name\":\"A\","
            + "\"candidate_required_location\":\"Worldwide\",\"url\":\"u1\",\"publication_date\":\"d\",\"tags\":[\"qa\"]},"
            + "{\"title\":\"Chef\",\"company_name\":\"B\",\"candidate_required_location\":\"Worldwide\",\"url\":\"u2\",\"tags\":[]}]}";
    static final String ARBEIT = "{\"data\":[{\"title\":\"Tester\",\"company_name\":\"C\",\"location\":\"Berlin\",\"url\":\"u3\",\"created_at\":1700000000,\"tags\":[]}]}";
    static final String REMOTEOK = "[{\"legal\":\"notice\"},{\"position\":\"SDET\",\"company\":\"D\",\"location\":\"\",\"url\":\"u4\",\"date\":\"x\",\"tags\":[]}]";
    static final String JOBICY = "{\"jobs\":[{\"jobTitle\":\"QA Analyst\",\"companyName\":\"E\",\"jobGeo\":\"India\",\"url\":\"u5\",\"pubDate\":\"p\",\"jobIndustry\":[\"Engineering\"]}]}";

    static Sources.Fetcher fake(Set<String> failingHosts) {
        return (url, h) -> {
            for (String f : failingHosts) if (url.contains(f)) throw new IllegalStateException("HTTP 503");
            if (url.contains("remotive")) return REMOTIVE;
            if (url.contains("arbeitnow")) return ARBEIT;
            if (url.contains("remoteok")) return REMOTEOK;
            return JOBICY;
        };
    }

    @Test
    void parsingTests() {
        Sources.Result r = Sources.fetchAll(fake(new HashSet<>()));
        eq("all five sources ok", 5L, r.status.values().stream().filter("ok"::equals).count());
        // Remotive appears twice (two searches) with the same url: kept once.
        List<String> urls = new ArrayList<>();
        for (Job j : r.jobs) urls.add(j.getUrl());
        Collections.sort(urls);
        eq("jobs kept (Berlin and Chef dropped, duplicate removed)", Arrays.asList("u1", "u4", "u5"), urls);
    }

    @Test
    void failureTests() {
        Sources.Result one = Sources.fetchAll(fake(new HashSet<>(Arrays.asList("arbeitnow"))));
        eq("one source FAILED", "FAILED", one.status.get("Arbeitnow"));
        eq("others still ok", "ok", one.status.get("RemoteOK"));
        Sources.Result badJson = Sources.fetchAll((url, h) -> "<html>not json</html>");
        eq("garbage response counts as FAILED", 5L, badJson.status.values().stream().filter("FAILED"::equals).count());
        Sources.Result wrongShape = Sources.fetchAll((url, h) -> "{\"error\":\"rate limit\"}");
        eq("error JSON counts as FAILED", 5L, wrongShape.status.values().stream().filter("FAILED"::equals).count());
    }

    @Test
    void digestTests() {
        Sources.Result ok = Sources.fetchAll(fake(new HashSet<>()));
        Map<String, String> seen = new LinkedHashMap<>();
        Digest d = Digest.build("2026-01-01", ok.jobs, ok.status, seen);
        check("header says 5 of 5 ok", d.markdown.contains("Sources checked: 5 of 5 ok."));
        eq("3 new", 3, d.newJobs.size());
        check("confirmed section", d.markdown.contains("## CANDIDATES, location confirmed"));
        check("uncertain section", d.markdown.contains("## CANDIDATES, location uncertain"));

        for (Job j : d.newJobs) seen.put(j.getUrl(), "2026-01-01");
        Digest again = Digest.build("2026-01-02", ok.jobs, ok.status, seen);
        eq("second run: nothing new", 0, again.newJobs.size());
        check("second run says no new listings", again.markdown.contains("No new QA/SDET listings today."));

        Sources.Result part = Sources.fetchAll(fake(new HashSet<>(Arrays.asList("arbeitnow"))));
        Digest p = Digest.build("2026-01-03", part.jobs, part.status, new LinkedHashMap<>());
        check("partial failure warns and names the source",
                p.markdown.contains("WARNING") && p.markdown.contains("Arbeitnow") && !p.allFailed);

        Sources.Result none = Sources.fetchAll((url, h) -> { throw new IllegalStateException("down"); });
        Digest f = Digest.build("2026-01-04", none.jobs, none.status, new LinkedHashMap<>());
        check("all failed is flagged, not a zero day", f.allFailed && f.markdown.contains("NOT a zero-results day"));
        check("all failed has no listings section", !f.markdown.contains("Matched this run"));
    }

    @Test
    void companyBoardTests() throws Exception {
        String gh = "{\"jobs\":[{\"title\":\"Senior SDET\",\"location\":{\"name\":\"Bengaluru, India\"},\"absolute_url\":\"g1\",\"updated_at\":\"t\"},"
                + "{\"title\":\"SDET\",\"location\":{\"name\":\"New York\"},\"absolute_url\":\"g2\"},"
                + "{\"title\":\"Account Executive\",\"location\":{\"name\":\"Pune\"},\"absolute_url\":\"g3\"}]}";
        List<Job> g = Sources.greenhouse("acme", gh);
        eq("greenhouse keeps only QA role in India", 1, g.size());
        eq("greenhouse company name from slug", "acme", g.get(0).getCompany());
        eq("greenhouse url", "g1", g.get(0).getUrl());

        String lv = "[{\"text\":\"QA Engineer\",\"categories\":{\"location\":\"Hyderabad\"},\"hostedUrl\":\"l1\",\"createdAt\":1700000000000},"
                + "{\"text\":\"Test Engineer\",\"categories\":{\"location\":\"Berlin\"},\"hostedUrl\":\"l2\"}]";
        List<Job> l = Sources.lever("acme", lv);
        eq("lever keeps only India QA role", 1, l.size());
        eq("lever date converted", "2023-11-14T22:13:20Z", l.get(0).getDate());

        String ab = "{\"jobs\":[{\"title\":\"SDET II\",\"location\":\"London\",\"secondaryLocations\":[{\"location\":\"Bangalore\"}],\"jobUrl\":\"a1\"},"
                + "{\"title\":\"QA Lead\",\"location\":\"Remote\",\"jobUrl\":\"a2\"}]}";
        List<Job> a = Sources.ashby("acme", ab);
        eq("ashby: secondary location Bangalore counts", "India", a.get(0).getEligibility());
        eq("ashby: plain Remote is Uncertain", "Uncertain (location not stated)", a.get(1).getEligibility());

        // One board down: marked FAILED, the others still work.
        Sources.Fetcher f = (url, h) -> {
            if (url.contains("greenhouse") && url.contains("/broken/")) throw new IllegalStateException("HTTP 404");
            if (url.contains("greenhouse")) return gh;
            return "{}";
        };
        List<Sources.Board> boards = Arrays.asList(new Sources.Board("greenhouse", "good"),
                new Sources.Board("greenhouse", "broken"));
        Sources.Result r = Sources.fetchAll(f, boards);
        eq("good board ok", "ok", r.status.get("greenhouse:good"));
        eq("broken board FAILED", "FAILED", r.status.get("greenhouse:broken"));
        check("good board job present", r.jobs.stream().anyMatch(j -> j.getUrl().equals("g1")));
    }

    @Test
    void qualifyTests() {
        Job base = new Job("QA Engineer", "A", "India", "India", "u", "T", "");
        eq("plain title, no years", Qualify.MATCH, Qualify.assess(base, "").getFit());
        eq("3 years is a candidate", Qualify.MATCH, Qualify.assess(base, "We need 2-3 years of Selenium").getFit());
        eq("4+ years is stretch for a 3-year profile", Qualify.STRETCH, Qualify.assess(base, "4+ years of experience in testing").getFit());
        eq("range uses lower bound", 2, Qualify.requiredYears("2-4 years of QA"));
        eq("range with to", 3, Qualify.requiredYears("3 to 5 years"));
        eq("preferred years ignored", -1, Qualify.requiredYears("Preferred: 8 years of Java"));
        eq("required kept, preferred dropped", 4, Qualify.requiredYears("<li>4+ years testing</li><li>6 years of cloud is a plus</li>"));
        eq("largest required wins", 5, Qualify.requiredYears("3 years Java\n5 years overall"));
        eq("5+ years is stretch", Qualify.STRETCH, Qualify.assess(base, "5+ years of automation experience").getFit());
        eq("10 years is too senior", Qualify.TOO_SENIOR, Qualify.assess(base, "10+ years in QA").getFit());
        eq("years parsed from html", 6, Qualify.requiredYears("<p>6 years</p>"));
        eq("no years", -1, Qualify.requiredYears("great team"));
        eq("20 years of company history ignored", -1, Qualify.requiredYears("founded 20 years ago"));
        Job pr = new Job("Principal SDET", "A", "India", "India", "u", "T", "");
        eq("principal is too senior", Qualify.TOO_SENIOR, Qualify.assess(pr, "").getFit());
        Job st = new Job("Staff Engineer, QA", "A", "India", "India", "u", "T", "");
        eq("staff is too senior", Qualify.TOO_SENIOR, Qualify.assess(st, "").getFit());
        Job sr = new Job("Senior SDET", "A", "India", "India", "u", "T", "");
        eq("senior is stretch", Qualify.STRETCH, Qualify.assess(sr, "").getFit());
        Job sdet2 = new Job("SDET II", "A", "India", "India", "u", "T", "");
        eq("SDET II is a match", Qualify.MATCH, Qualify.assess(sdet2, "").getFit());

        Job a = Qualify.assess(base, "");
        java.util.List<Job> jobs = Arrays.asList(a, Qualify.assess(pr, ""), Qualify.assess(sr, ""));
        Digest d = Digest.build("2026-01-01", jobs, java.util.Collections.singletonMap("s", "ok"), new java.util.HashMap<>());
        check("digest hides too-senior", !d.markdown.contains("Principal SDET"));
        check("digest shows stretch section", d.markdown.contains("## STRETCH") && d.markdown.contains("Senior SDET"));
        check("digest counts hidden", d.markdown.contains("too senior (hidden): 1"));
    }
}
