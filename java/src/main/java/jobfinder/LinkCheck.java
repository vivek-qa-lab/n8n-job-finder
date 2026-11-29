package jobfinder;

import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Opens a listing URL once and reports what came back. This proves the page answered,
 * not that the job is still open: some career sites show "job closed" with HTTP 200.
 */
public final class LinkCheck {
    private LinkCheck() { }

    public static String check(String url) {
        try {
            HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
            c.setInstanceFollowRedirects(true);
            c.setConnectTimeout(10000);
            c.setReadTimeout(15000);
            c.setRequestProperty("User-Agent", "Mozilla/5.0 java-job-finder");
            int code = c.getResponseCode();
            String finalUrl = c.getURL().toString();
            if (code >= 400) return "link check: HTTP " + code;
            if (finalUrl.contains("error=true")) return "link check: redirected to an error page (probably closed)";
            return "link check: page answers (HTTP " + code + ")";
        } catch (Exception e) {
            return "link check: could not verify (" + e.getClass().getSimpleName() + ")";
        }
    }
}
