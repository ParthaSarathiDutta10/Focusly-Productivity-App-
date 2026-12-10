from pathlib import Path
import json,subprocess,time,sys
root=Path(__file__).resolve().parents[1]
adb=str(root/'.toolchain/android-sdk/platform-tools/adb')
label=sys.argv[1]
def run(*args):return subprocess.check_output([adb,'-s','emulator-5554',*args],text=True)
run('shell','input','keyevent','KEYCODE_WAKEUP')
run('shell','wm','dismiss-keyguard')
run('shell','svc','power','stayon','true')
records=[]
for attempt in range(3):
 run('shell','am','force-stop','com.focusly.app')
 result=run('shell','am','start','-W','-n','com.focusly.app/.MainActivity')
 records.append(result);time.sleep(3)
run('shell','dumpsys','gfxinfo','com.focusly.app','reset')
for n in range(6):run('shell','input','swipe','360','1200','360','450','300');time.sleep(.3)
home=run('shell','dumpsys','gfxinfo','com.focusly.app')
run('shell','am','force-stop','com.focusly.app')
run('shell','am','start','-W','-n','com.focusly.app/.MainActivity','--es','route','habits');time.sleep(10)
run('shell','dumpsys','gfxinfo','com.focusly.app','reset')
for n in range(6):run('shell','input','swipe','360','1200','360','450','300');time.sleep(.3)
habits=run('shell','dumpsys','gfxinfo','com.focusly.app')
out=root/'docs/qa'/f'performance-{label}.json'
out.write_text(json.dumps({'label':label,'fixture':{'tasks':250,'habits':100,'habitEntries':36500,'focusSessions':2000},'environment':'API36 arm64 headless emulator; two virtual cores; 1536MB; software rendering. Not a physical-device guarantee.','coldStarts':records,'homeGfx':home,'habitsGfx':habits},indent=2))
print(out)
for r in records:print(r)
for key,value in [('home',home),('habits',habits)]:
 print(key)
 print('\n'.join(line for line in value.splitlines() if any(word in line for word in ['Total frames','Janky frames','50th percentile','90th percentile','95th percentile','99th percentile'])))
