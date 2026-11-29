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
    private final String fit;
    private final String note;

    public Job(String title, String company, String location, String eligibility,
               String url, String source, String date) {
        this(title, company, location, eligibility, url, source, date, "", "");
    }

    public Job(String title, String company, String location, String eligibility,
               String url, String source, String date, String fit, String note) {
        this.fit = fit;
        this.note = note;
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

    /** "Match", "Stretch", "Too senior", or "" when not assessed. */
    public String getFit() { return fit; }
    /** Why that fit was chosen, plus the application-link check result. */
    public String getNote() { return note; }

    public Job withFit(String newFit, String newNote) {
        return new Job(title, company, location, eligibility, url, source, date, newFit, newNote);
    }

    public Job withNote(String newNote) {
        return new Job(title, company, location, eligibility, url, source, date, fit, newNote);
    }

    public boolean isUncertain() { return eligibility.startsWith("Uncertain"); }
}
