"""Compare every original column and row after a real APK upgrade of the QA fixture."""
from pathlib import Path
import sqlite3, json, hashlib
root=Path(__file__).resolve().parents[1]
base=sqlite3.connect(root/'.toolchain/performance/baseline-v1.db')
after=sqlite3.connect(root/'.toolchain/performance/upgraded.db')
assert after.execute('PRAGMA user_version').fetchone()[0]==2
entities=json.loads((root/'app/schemas/com.focusly.app.core.database.FocuslyDatabase/1.json').read_text())['database']['entities']
results={}
for e in entities:
    table=e['tableName']
    cols=[r[1] for r in base.execute(f'PRAGMA table_info(`{table}`)')]
    select='SELECT '+','.join(f'`{c}`' for c in cols)+f' FROM `{table}`'
    old=sorted(base.execute(select).fetchall(), key=repr)
    new=sorted(after.execute(select).fetchall(), key=repr)
    assert old==new, f'Original data changed: {table}'
    results[table]={'rows':len(new),'preserved':True,'originalColumns':cols,'rowsSha256':hashlib.sha256(json.dumps(new,ensure_ascii=False).encode()).hexdigest()}
assert not after.execute('PRAGMA foreign_key_check').fetchall()
report={'schemaBefore':1,'schemaAfter':2,'originalTables':results,'foreignKeyCheck':'passed','totalOriginalRows':sum(r['rows'] for r in results.values())}
out=root/'docs/qa/extension-upgrade-preservation.json'
out.write_text(json.dumps(report,indent=2))
print(out)
print(f"All {report['totalOriginalRows']} original rows across eight tables preserved.")
