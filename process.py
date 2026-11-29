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
def runs(o):
    if isinstance(o, dict):
        if 'runData' in o and isinstance(o['runData'], dict): return o['runData']
        for v in o.values():
            r = runs(v)
            if r is not None: return r
    elif isinstance(o, list):
        for v in o:
            r = runs(v)
            if r is not None: return r
    return None
def items(rd, name):
    out = []
    for run in rd.get(name, []):
        for branch in (run.get('data') or {}).get('main') or []:
            for it in branch or []:
                out.append(it.get('json', it))
    return out
i = raw.find('{')
info = 'no json'
while i != -1 and rows is None:
    try:
        obj, end = dec.raw_decode(raw, i)
    except Exception:
        i = raw.find('\n{', i + 1)
        i = i + 1 if i != -1 else -1
        continue
    r = find(obj)
    if r is not None:
        rows = r
    else:
        rd = runs(obj)
        if rd is not None and 'Filter QA jobs' in rd:
            rows = [x for x in items(rd, 'Filter QA jobs') if x.get('url') or x.get('_status')]
        info = 'parsed json but no Filter QA jobs; keys=' + str(list(obj)[:8])
    i = raw.find('{', end) if rows is None else -1
if rows is None:
    import re
    for m in re.finditer(r'"Filter QA jobs":\s*\[', raw):
        try:
            lst, _ = dec.raw_decode(raw, m.end() - 1)
        except Exception:
            continue
        got = []
        for run in lst:
            for branch in (run.get('data') or {}).get('main') or []:
                for it in branch or []:
                    j = it.get('json', it)
                    if j.get('url') or j.get('_status'): got.append(j)
        rows = got
        break
if rows is None:
    print('NO ROWS FOUND IN n8n OUTPUT:', info, 'len', len(raw))
    import re as _re
    print('DIAG lines:')
    n = 0
    for ln in raw.splitlines():
        if _re.search(r'lastNodeExecuted|"status"|"finished"|rror|Filter QA jobs|Collect rows|"mode"', ln) and len(ln) < 400:
            print(ln.strip()[:300]); n += 1
            if n >= 40: break
    print('HEAD', raw[:300].replace('\n', ' ')); print('TAIL', raw[-300:].replace('\n', ' ')[:300]); sys.exit(1)
status = None
for r in rows:
    if isinstance(r, dict) and isinstance(r.get('_status'), dict):
        status = r['_status']
rows = [r for r in rows if isinstance(r, dict) and r.get('url')]
failed = [k for k, v in (status or {}).items() if v != 'ok']
all_failed = bool(status) and len(failed) == len(status)
seen = json.load(open('seen.json')) if os.path.exists('seen.json') else {}
new = [r for r in rows if r['url'] not in seen]
today = datetime.date.today().isoformat()
def fmt(lst):
    return '\n'.join(f"{n}. {r['title']} | {r.get('company','')} | {r.get('location') or 'n/a'} | {r['eligibility']} | {r['source']}\n   {r['url']}\n" for n, r in enumerate(lst, 1))
sure = [r for r in new if not r['eligibility'].startswith('Uncertain')]
maybe = [r for r in new if r['eligibility'].startswith('Uncertain')]
md = f"# QA job finder {today}\n\n"
if status is None:
    md += "WARNING: source status was not reported by the workflow, so a quiet result cannot be trusted.\n\n"
elif all_failed:
    md += "ALL SOURCES FAILED: " + ', '.join(failed) + ". This is NOT a zero-results day.\n"
    os.makedirs('results', exist_ok=True)
    open('results/latest.md', 'w').write(md)
    open(os.environ.get('GITHUB_STEP_SUMMARY', '/dev/null'), 'a').write(md)
    print(md); sys.exit(1)
elif failed:
    md += "WARNING: these sources failed or were unavailable today: " + ', '.join(failed) + ". Results below are incomplete.\n\n"
else:
    md += f"Sources checked: {len(status)} of {len(status)} ok.\n\n"
for r in new: seen[r['url']] = today
md += f"Matched this run: {len(rows)} | new: {len(new)} | confirmed: {len(sure)} | uncertain: {len(maybe)}\n\n"
if sure: md += "## CONFIRMED (India or worldwide remote)\n\n" + fmt(sure) + "\n"
if maybe: md += "## UNCERTAIN (check the listing for India eligibility)\n\n" + fmt(maybe) + "\n"
if not new: md += "No new QA/SDET listings today" + (" from the sources that worked." if failed else ".") + "\n"
md += "\nReview and apply manually. Nothing is applied automatically.\n"
os.makedirs('results', exist_ok=True)
open('results/latest.md', 'w').write(md)
json.dump(seen, open('seen.json', 'w'), indent=1)
open(os.environ.get('GITHUB_STEP_SUMMARY', '/dev/null'), 'a').write(md)
print(md)
