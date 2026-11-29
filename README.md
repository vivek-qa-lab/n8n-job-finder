# n8n QA job finder

A daily n8n workflow that looks for QA / SDET job listings and saves them in this private repo.

- Runs in GitHub Actions (cron 03:37 UTC = 09:07 IST) or by hand (Actions > Daily QA job finder > Run workflow).
- Actions starts the official n8n container, imports qa-job-finder.workflow.json, runs it with `n8n execute`, then process.py dedupes and writes results/latest.md.
- Sources: Remotive (2 searches), Arbeitnow, RemoteOK, Jobicy (India).
- Each listing is marked India, Worldwide remote, or Uncertain. Regional-only listings (APAC, Asia, EMEA) are Uncertain, never confirmed.
- seen.json remembers listings already reported, so each one shows once.
- Nothing is applied and nothing is emailed. Review and apply by hand.
- Scheduled runs can start late or, rarely, be skipped by GitHub.
- Keep this repo free of employer material.
