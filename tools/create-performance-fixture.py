from pathlib import Path
import datetime as dt,json,sqlite3
root=Path(__file__).resolve().parents[1]
out=root/'.toolchain/performance/baseline-v1.db'
if out.exists():out.unlink()
conn=sqlite3.connect(out)
schema=json.loads((root/'app/schemas/com.focusly.app.core.database.FocuslyDatabase/1.json').read_text())['database']
for e in schema['entities']:
 conn.execute(e['createSql'].replace('${TABLE_NAME}',e['tableName']))
 for i in e.get('indices',[]):conn.execute(i['createSql'].replace('${TABLE_NAME}',e['tableName']))
for sql in schema['setupQueries']:conn.execute(sql)
conn.execute('PRAGMA user_version=1')
today=dt.date.today();start=today-dt.timedelta(days=364)
def stamp(date):return int(dt.datetime.combine(date,dt.time(9)).timestamp()*1000)
conn.execute('INSERT INTO task_lists VALUES(1,?,?,0)',('QA Work',0xFF9FC4FF))
for i in range(1,251):
 date=today-dt.timedelta(days=i%60);done=i%3==0
 conn.execute('INSERT INTO tasks VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)',(i,f'QA Task {i}','Benchmark fixture',1,stamp(today) if i%7==0 else None,int(done),stamp(date) if done else None,stamp(start),stamp(date),0,0,0,5,'','',None))
for i in range(1,101):
 conn.execute('INSERT INTO habits VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)',(i,f'QA Habit {i}','A daily routine','YES_NO',0xFFCCB9FF,'',1.0,'AT_LEAST','DAILY',1,1,'1,2,3,4,5,6,7',None,'1,2,3,4,5,6,7','Benchmark fixture',stamp(start),str(start),0))
 for day in range(365):
  date=start+dt.timedelta(days=day)
  conn.execute('INSERT INTO habit_entries VALUES(?,?,?,?,?,?,?,?)',(None,i,str(date),int(day%7!=0),None,'',stamp(date),stamp(date)))
for i in range(1,2001):
 date=today-dt.timedelta(days=i%365);end=stamp(date)+i*1000
 conn.execute('INSERT INTO focus_sessions VALUES(?,?,?,?,?,?,?)',(i,'WORK',1500000,1500000 if i%5 else 900000,end-1500000,end,'COMPLETED' if i%5 else 'INTERRUPTED'))
conn.execute('INSERT INTO sound_mixes VALUES(1,?,?,?)',('QA Rain Mix',stamp(today),stamp(today)))
conn.execute('INSERT INTO sound_mix_tracks VALUES(1,1,?,?)',('gentle_rain',0.5))
conn.execute('INSERT INTO favorite_sounds VALUES(?)',('gentle_rain',))
conn.commit();conn.close()
print(out)
print('250 tasks, 100 habits, 36,500 entries, 2,000 focus sessions. QA-only data.')
