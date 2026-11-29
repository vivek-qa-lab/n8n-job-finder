package jobfinder;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fetches the five job APIs and turns their JSON into Job objects.
 * A source that fails (network error, bad JSON, unexpected shape) is recorded as FAILED
 * instead of crashing the whole run.
 */
public final class Sources {
    public static final class Result {
        public final List<Job> jobs;
        public final Map<String, String> status; // source name -> "ok" or "FAILED"
        Result(List<Job> jobs, Map<String, String> status) { this.jobs = jobs; this.status = status; }
    }

    /** Where the raw JSON text comes from. Tests replace this with fake data. */
    public interface Fetcher {
        String get(String url, Map<String, String> headers) throws Exception;
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static Fetcher httpFetcher() {
        HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(20)).build();
        return (url, headers) -> {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(60)).GET();
            for (Map.Entry<String, String> h : headers.entrySet()) b.header(h.getKey(), h.getValue());
            HttpResponse<String> r = client.send(b.build(), HttpResponse.BodyHandlers.ofString());
            if (r.statusCode() / 100 != 2) throw new IllegalStateException("HTTP " + r.statusCode());
            return r.body();
        };
    }

    public static Result fetchAll(Fetcher f) {
        return fetchAll(f, new ArrayList<>());
    }

    /** A company career page hosted on Greenhouse, Lever or Ashby (public JSON, no key). */
    public static final class Board {
        public final String platform; // greenhouse | lever | ashby
        public final String slug;
        public Board(String platform, String slug) { this.platform = platform; this.slug = slug; }
        String label() { return platform + ":" + slug; }
    }

    public static Result fetchAll(Fetcher f, List<Board> boards) {
        Map<String, String> status = new LinkedHashMap<>();
        List<Job> all = new ArrayList<>();
        Map<String, String> noHeaders = new LinkedHashMap<>();
        Map<String, String> ua = new LinkedHashMap<>();
        ua.put("User-Agent", "Mozilla/5.0 java-job-finder");

        run(status, all, "Remotive QA", () -> remotive(f.get("https://remotive.com/api/remote-jobs?search=qa&limit=50", noHeaders)));
        run(status, all, "Remotive SDET", () -> remotive(f.get("https://remotive.com/api/remote-jobs?search=test%20automation&limit=50", noHeaders)));
        run(status, all, "Arbeitnow", () -> arbeitnow(f.get("https://www.arbeitnow.com/api/job-board-api", noHeaders)));
        run(status, all, "RemoteOK", () -> remoteOk(f.get("https://remoteok.com/api", ua)));
        run(status, all, "Jobicy India", () -> jobicy(f.get("https://jobicy.com/api/v2/remote-jobs?count=100&geo=india", noHeaders)));

        for (Board b : boards) {
            run(status, all, b.label(), () -> board(f, b));
        }

        // Same listing can appear twice (two Remotive searches): keep the first by URL.
        Set<String> seenUrls = new LinkedHashSet<>();
        List<Job> unique = new ArrayList<>();
        for (Job j : all) {
            if (seenUrls.add(j.getUrl())) unique.add(j.getFit().isEmpty() ? Qualify.assess(j, "") : j);
        }
        return new Result(unique, status);
    }

    private interface Parser { List<Job> parse() throws Exception; }

    private static void run(Map<String, String> status, List<Job> out, String name, Parser p) {
        try {
            out.addAll(p.parse());
            status.put(name, "ok");
        } catch (Exception e) {
            status.put(name, "FAILED");
            System.err.println(name + " failed: " + e);
        }
    }

    static List<Job> remotive(String json) throws Exception {
        JsonNode jobs = MAPPER.readTree(json).get("jobs");
        if (jobs == null || !jobs.isArray()) throw new IllegalStateException("no jobs array");
        List<Job> out = new ArrayList<>();
        for (JsonNode x : jobs) {
            add(out, Filter.toJob(text(x, "title"), text(x, "company_name"),
                    text(x, "candidate_required_location"), text(x, "url"), "Remotive",
                    text(x, "publication_date"), join(x.get("tags"))));
        }
        return out;
    }

    static List<Job> arbeitnow(String json) throws Exception {
        JsonNode data = MAPPER.readTree(json).get("data");
        if (data == null || !data.isArray()) throw new IllegalStateException("no data array");
        List<Job> out = new ArrayList<>();
        for (JsonNode x : data) {
            String date = x.hasNonNull("created_at")
                    ? Instant.ofEpochSecond(x.get("created_at").asLong()).toString() : "";
            add(out, Filter.toJob(text(x, "title"), text(x, "company_name"), text(x, "location"),
                    text(x, "url"), "Arbeitnow", date, join(x.get("tags"))));
        }
        return out;
    }

    static List<Job> remoteOk(String json) throws Exception {
        JsonNode root = MAPPER.readTree(json);
        if (!root.isArray()) throw new IllegalStateException("not an array");
        List<Job> out = new ArrayList<>();
        for (JsonNode x : root) {
            if (!x.hasNonNull("position")) continue; // first element is a legal notice
            add(out, Filter.toJob(text(x, "position"), text(x, "company"), text(x, "location"),
                    text(x, "url"), "RemoteOK", text(x, "date"), join(x.get("tags"))));
        }
        return out;
    }

    static List<Job> jobicy(String json) throws Exception {
        JsonNode jobs = MAPPER.readTree(json).get("jobs");
        if (jobs == null || !jobs.isArray()) throw new IllegalStateException("no jobs array");
        List<Job> out = new ArrayList<>();
        for (JsonNode x : jobs) {
            add(out, Filter.toJob(text(x, "jobTitle"), text(x, "companyName"), join(x.get("jobGeo")),
                    text(x, "url"), "Jobicy", text(x, "pubDate"), join(x.get("jobIndustry"))));
        }
        return out;
    }


    private static List<Job> board(Fetcher f, Board b) throws Exception {
        Map<String, String> none = new LinkedHashMap<>();
        switch (b.platform) {
            case "greenhouse": return greenhouse(b.slug, f.get("https://boards-api.greenhouse.io/v1/boards/" + b.slug + "/jobs?content=true", none));
            case "lever": return lever(b.slug, f.get("https://api.lever.co/v0/postings/" + b.slug + "?mode=json", none));
            case "ashby": return ashby(b.slug, f.get("https://api.ashbyhq.com/posting-api/job-board/" + b.slug, none));
            default: throw new IllegalArgumentException("unknown platform " + b.platform);
        }
    }

    static List<Job> greenhouse(String company, String json) throws Exception {
        JsonNode jobs = MAPPER.readTree(json).get("jobs");
        if (jobs == null || !jobs.isArray()) throw new IllegalStateException("no jobs array");
        List<Job> out = new ArrayList<>();
        for (JsonNode x : jobs) {
            JsonNode loc = x.get("location");
            Job j = Filter.toJob(text(x, "title"), company, loc == null ? "" : text(loc, "name"),
                    text(x, "absolute_url"), "Greenhouse", text(x, "updated_at"), "");
            if (j != null) out.add(Qualify.assess(j, unescape(text(x, "content"))));
        }
        return out;
    }

    static List<Job> lever(String company, String json) throws Exception {
        JsonNode root = MAPPER.readTree(json);
        if (!root.isArray()) throw new IllegalStateException("not an array");
        List<Job> out = new ArrayList<>();
        for (JsonNode x : root) {
            JsonNode cat = x.get("categories");
            String created = x.hasNonNull("createdAt")
                    ? Instant.ofEpochMilli(x.get("createdAt").asLong()).toString() : "";
            Job j = Filter.toJob(text(x, "text"), company, cat == null ? "" : text(cat, "location"),
                    text(x, "hostedUrl"), "Lever", created, "");
            if (j != null) out.add(Qualify.assess(j, text(x, "descriptionPlain") + " " + text(x, "additionalPlain")));
        }
        return out;
    }

    static List<Job> ashby(String company, String json) throws Exception {
        JsonNode jobs = MAPPER.readTree(json).get("jobs");
        if (jobs == null || !jobs.isArray()) throw new IllegalStateException("no jobs array");
        List<Job> out = new ArrayList<>();
        for (JsonNode x : jobs) {
            List<String> locs = new ArrayList<>();
            if (!text(x, "location").isEmpty()) locs.add(text(x, "location"));
            JsonNode more = x.get("secondaryLocations");
            if (more != null && more.isArray()) {
                for (JsonNode m : more) if (!text(m, "location").isEmpty()) locs.add(text(m, "location"));
            }
            if (x.hasNonNull("isListed") && !x.get("isListed").asBoolean()) continue;
            Job j = Filter.toJob(text(x, "title"), company, String.join(", ", locs),
                    text(x, "jobUrl"), "Ashby", text(x, "publishedAt"), "");
            if (j != null) out.add(Qualify.assess(j, text(x, "descriptionPlain")));
        }
        return out;
    }

    /** Greenhouse sends the description as escaped HTML; undo the escaping so tags can be stripped. */
    static String unescape(String s) {
        return s.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("&quot;", "\"");
    }

    private static void add(List<Job> out, Job j) { if (j != null) out.add(j); }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.get(field);
        return v == null || v.isNull() ? "" : v.asText();
    }

    /** Arrays become "a, b, c"; plain strings stay as they are. */
    private static String join(JsonNode n) {
        if (n == null || n.isNull()) return "";
        if (!n.isArray()) return n.asText();
        List<String> parts = new ArrayList<>();
        for (JsonNode e : n) parts.add(e.asText());
        return String.join(", ", parts);
    }
}
