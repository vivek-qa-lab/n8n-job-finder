package jobfinder;

/** One job listing. Plain Java class: fields plus getters, like a normal POJO. */
public final class Job {
    private final String title;
    private final String company;
    private final String location;
    private final String eligibility;
    private final String url;
    private final String source;
    private final String date;

    public Job(String title, String company, String location, String eligibility,
               String url, String source, String date) {
        this.title = title;
        this.company = company;
        this.location = location;
        this.eligibility = eligibility;
        this.url = url;
        this.source = source;
        this.date = date;
    }

    public String getTitle() { return title; }
    public String getCompany() { return company; }
    public String getLocation() { return location; }
    public String getEligibility() { return eligibility; }
    public String getUrl() { return url; }
    public String getSource() { return source; }
    public String getDate() { return date; }

    public boolean isUncertain() { return eligibility.startsWith("Uncertain"); }
}
