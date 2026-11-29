package jobfinder;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Entry point, like main() in any Java program.
 * Usage: java jobfinder.Main [seen.json] [results/latest.md] [boards.txt]
 * Exit code 1 only when every source failed.
 */
public final class Main {
    public static void main(String[] args) throws Exception {
        Path seenPath = Paths.get(args.length > 0 ? args[0] : "seen.json");
        Path outPath = Paths.get(args.length > 1 ? args[1] : "results/latest.md");
        ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);

        Map<String, String> seen = new LinkedHashMap<>();
        if (Files.exists(seenPath)) {
            seen = mapper.readValue(seenPath.toFile(), new TypeReference<LinkedHashMap<String, String>>() { });
        }

        Path boardsPath = Paths.get(args.length > 2 ? args[2] : "boards.txt");
        List<Sources.Board> boards = new ArrayList<>();
        if (Files.exists(boardsPath)) {
            for (String line : Files.readAllLines(boardsPath, StandardCharsets.UTF_8)) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                String[] parts = t.split("\\s+");
                if (parts.length == 2) boards.add(new Sources.Board(parts[0], parts[1]));
            }
        }

        Sources.Result result = Sources.fetchAll(Sources.httpFetcher(), boards);
        List<Job> checked = new ArrayList<>();
        for (Job j : result.jobs) {
            boolean show = !Qualify.TOO_SENIOR.equals(j.getFit());
            checked.add(show ? j.withNote((j.getNote() + "; " + LinkCheck.check(j.getUrl())).replaceFirst("^; ", "")) : j);
        }
        System.out.println("Boards configured: " + boards.size());
        String today = LocalDate.now().toString();
        Digest digest = Digest.build(today, checked, result.status, seen);

        if (outPath.getParent() != null) Files.createDirectories(outPath.getParent());
        Files.write(outPath, digest.markdown.getBytes(StandardCharsets.UTF_8));
        System.out.println(digest.markdown);

        if (digest.allFailed) System.exit(1);

        for (Job j : digest.newJobs) seen.put(j.getUrl(), today);
        mapper.writeValue(new File(seenPath.toString()), seen);
    }
}
