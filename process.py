import json, os, sys, datetime
raw = open('n8n-output.txt', encoding='utf-8', errors='replace').read()
dec = json.JSONDecoder()
rows = None
def find(o):
    if isinstance(o, dict):
        if isinstance(o.get('rows'), list): return o['rows']
        for v in o.values():
            r = find(v)
            if r is not None: return r
    elif isinstance(o, list):
        for v in o:
            r = find(v)
            if r is not None: return r
    return None
i = 0
while i < len(raw):
    if raw[i] in '[{':
        try:
            obj, end = dec.raw_decode(raw, i)
            r = find(obj)
            if r is not None:
                rows = r; break
            i = end; continue
        except Exception:
            pass
    i += 1
if rows is None and '"finished": true' in raw and '"status": "success"' in raw:
    rows = []
if rows is None:
    print('NO ROWS FOUND IN n8n OUTPUT'); print(raw[-2000:]); sys.exit(1)
seen = json.load(open('seen.json')) if os.path.exists('seen.json') else {}
new = [r for r in rows if r.get('url') and r['url'] not in seen]
today = datetime.date.today().isoformat()
for r in new: seen[r['url']] = today
def fmt(lst):
    return '\n'.join(f"{n}. {r['title']} | {r.get('company','')} | {r.get('location') or 'n/a'} | {r['eligibility']} | {r['source']}\n   {r['url']}\n" for n, r in enumerate(lst, 1))
sure = [r for r in new if not r['eligibility'].startswith('Uncertain')]
maybe = [r for r in new if r['eligibility'].startswith('Uncertain')]
md = f"# QA job finder {today}\n\nMatched this run: {len(rows)} | new: {len(new)} | confirmed: {len(sure)} | uncertain: {len(maybe)}\n\n"
if sure: md += "## CONFIRMED (India or worldwide remote)\n\n" + fmt(sure) + "\n"
if maybe: md += "## UNCERTAIN (check the listing for India eligibility)\n\n" + fmt(maybe) + "\n"
if not new: md += "No new QA/SDET listings today.\n"
md += "\nReview and apply manually. Nothing is applied automatically.\n"
os.makedirs('results', exist_ok=True)
open('results/latest.md', 'w').write(md)
json.dump(seen, open('seen.json', 'w'), indent=1)
open(os.environ.get('GITHUB_STEP_SUMMARY', '/dev/null'), 'a').write(md)
print(md)
