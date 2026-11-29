package jobfinder;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Turns one run's results into the markdown digest and decides what is "new"
 * (not in the seen map). Pure logic, no file or network access, so it is easy to test.
 */
public final class Digest {
    public final String markdown;
    public final List<Job> newJobs;
    public final boolean allFailed;

    private Digest(String markdown, List<Job> newJobs, boolean allFailed) {
        this.markdown = markdown;
        this.newJobs = newJobs;
        this.allFailed = allFailed;
    }

    /** seen maps listing URL -> date first reported. It is NOT modified here. */
    public static Digest build(String today, List<Job> jobs, Map<String, String> status,
                               Map<String, String> seen) {
        List<String> failed = new ArrayList<>();
        for (Map.Entry<String, String> e : status.entrySet()) {
            if (!"ok".equals(e.getValue())) failed.add(e.getKey());
        }
        StringBuilder md = new StringBuilder("# QA job finder " + today + "\n\n");

        boolean allFailed = !status.isEmpty() && failed.size() == status.size();
        if (allFailed) {
            md.append("ALL SOURCES FAILED: ").append(String.join(", ", failed))
              .append(". This is NOT a zero-results day.\n");
            return new Digest(md.toString(), new ArrayList<>(), true);
        }
        if (!failed.isEmpty()) {
            md.append("WARNING: these sources failed or were unavailable today: ")
              .append(String.join(", ", failed)).append(". Results below are incomplete.\n\n");
        } else {
            md.append("Sources checked: ").append(status.size()).append(" of ")
              .append(status.size()).append(" ok.\n\n");
        }

        List<Job> fresh = new ArrayList<>();
        List<Job> sure = new ArrayList<>();
        List<Job> maybe = new ArrayList<>();
        List<Job> stretch = new ArrayList<>();
        int tooSenior = 0;
        for (Job j : jobs) {
            if (seen.containsKey(j.getUrl())) continue;
            fresh.add(j);
            if (Qualify.TOO_SENIOR.equals(j.getFit())) { tooSenior++; continue; }
            if (Qualify.STRETCH.equals(j.getFit())) { stretch.add(j); continue; }
            if (j.isUncertain()) maybe.add(j); else sure.add(j);
        }
        md.append("Discovered (QA keyword + location ok): ").append(jobs.size())
          .append(" | new: ").append(fresh.size())
          .append(" | candidates (automated guess, needs review): ").append(sure.size() + maybe.size())
          .append(" (confirmed ").append(sure.size()).append(", uncertain ").append(maybe.size()).append(")")
          .append(" | stretch: ").append(stretch.size())
          .append(" | too senior (hidden): ").append(tooSenior).append("\n\n");
        if (!sure.isEmpty()) {
            md.append("## CANDIDATES, location confirmed (India or worldwide remote). Automated guess, read the posting\n\n").append(list(sure)).append("\n");
        }
        if (!maybe.isEmpty()) {
            md.append("## CANDIDATES, location uncertain (check India eligibility)\n\n").append(list(maybe)).append("\n");
        }
        if (!stretch.isEmpty()) {
            md.append("## STRETCH (senior/lead title or more than 3 years asked)\n\n").append(list(stretch)).append("\n");
        }
        if (fresh.isEmpty()) {
            md.append("No new QA/SDET listings today")
              .append(failed.isEmpty() ? "." : " from the sources that worked.").append("\n");
        }
        md.append("\nReview and apply manually. Nothing is applied automatically.\n");
        return new Digest(md.toString(), fresh, false);
    }

    private static String list(List<Job> jobs) {
        StringBuilder sb = new StringBuilder();
        int n = 1;
        for (Job j : jobs) {
            sb.append(n++).append(". ").append(j.getTitle()).append(" | ").append(j.getCompany())
              .append(" | ").append(j.getLocation().isEmpty() ? "n/a" : j.getLocation())
              .append(" | ").append(j.getEligibility()).append(" | ").append(j.getSource())
              .append("\n   ").append(j.getUrl());
            if (!j.getNote().isEmpty()) sb.append("\n   (").append(j.getNote()).append(")");
            sb.append("\n\n");
        }
        return sb.toString();
    }
}
