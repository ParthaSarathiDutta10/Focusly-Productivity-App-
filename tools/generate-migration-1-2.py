import json, sqlite3
from pathlib import Path
root=Path(__file__).resolve().parents[1]
schemas=root/'app/schemas/com.focusly.app.core.database.FocuslyDatabase'
old=json.loads((schemas/'1.json').read_text())['database']
new=json.loads((schemas/'2.json').read_text())['database']
old_tables={e['tableName']:e for e in old['entities']}
statements=[]
for entity in new['entities']:
    name=entity['tableName']
    if name not in old_tables:
        statements.append(entity['createSql'].replace('${TABLE_NAME}',name))
        statements += [i['createSql'].replace('${TABLE_NAME}',name) for i in entity.get('indices',[])]
statements += ['ALTER TABLE tasks ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0', 'ALTER TABLE habits ADD COLUMN categoryId INTEGER REFERENCES habit_categories(id) ON UPDATE NO ACTION ON DELETE SET NULL']
for entity in new['entities']:
    name=entity['tableName']
    if name in old_tables:
        existing={i['name'] for i in old_tables[name].get('indices',[])}
        statements += [i['createSql'].replace('${TABLE_NAME}',name) for i in entity.get('indices',[]) if i['name'] not in existing]
conn=sqlite3.connect(':memory:')
conn.execute('PRAGMA foreign_keys=ON')
for entity in old['entities']:
    name=entity['tableName']
    conn.execute(entity['createSql'].replace('${TABLE_NAME}',name))
    for index in entity.get('indices',[]): conn.execute(index['createSql'].replace('${TABLE_NAME}',name))
for sql in statements: conn.execute(sql)
assert not conn.execute('PRAGMA foreign_key_check').fetchall()
for entity in new['entities']:
    name=entity['tableName']
    assert {c[1] for c in conn.execute('PRAGMA table_info('+name+')')} == {f['columnName'] for f in entity['fields']},name
out=root/'app/src/main/java/com/focusly/app/core/database/MigrationSql.kt'
lines=['package com.focusly.app.core.database','','/** Additive SQL verified against the exported Room v2 schema. */','object MigrationSql {','  val VERSION_1_TO_2: List<String> = listOf(']
lines += ['    '+json.dumps(s,ensure_ascii=False)+',' for s in statements]
lines += ['  )','}']
out.write_text('\n'.join(lines)+'\n')
print('Verified',len(statements),'migration statements and',len(new['entities']),'tables.')
