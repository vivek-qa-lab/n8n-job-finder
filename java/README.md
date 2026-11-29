# Java QA job finder

Same job as the n8n workflow in this repo, written in plain Java 11+ (no Spring).
It fetches five job APIs, keeps QA / SDET listings you can apply to from India,
remembers what it already showed you, and writes a short markdown digest.
It never applies anywhere and never sends email.

The n8n version in the repo root still runs on its daily schedule. This one runs only
when you press "Run workflow" (Actions > Java QA job finder), and keeps its own files:
`java/seen.json` and `java/results/latest.md`.

## Read the code in this order
All source is in `src/main/java/jobfinder/`.
1. `Main.java`    the entry point, `main()`. Reads seen.json, runs everything, writes files.
2. `Sources.java` calls the 5 APIs, parses the JSON, records ok / FAILED for each source.
3. `Filter.java`  the QA keyword check and the India / Worldwide / Uncertain rules.
4. `Job.java`     one listing (a plain class with getters).
5. `Digest.java`  builds the markdown, decides what is new, flags failed sources.
6. `src/test/java/jobfinder/JobFinderTest.java` the tests (33 checks in 4 JUnit tests).

## n8n node -> Java class
- 5 HTTP Request nodes -> `Sources.fetchAll`
- Filter QA jobs (Code node) -> `Filter` plus the parse methods in `Sources`
- Collect rows + process.py -> `Digest` + `Main`

## Build, test, run (needs JDK 11+ and Maven)
    mvn test
    mvn dependency:build-classpath -Dmdep.outputFile=cp.txt
    java -cp "target/classes:$(cat cp.txt)" jobfinder.Main seen.json results/latest.md

Exit code is 1 only when every source failed. Dependencies come from Maven Central
(Jackson 2.17.2, Apache License 2.0; JUnit 5 for tests only). Nothing is bundled in the repo.
