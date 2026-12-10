# Foundation API contract (root implementation)

Package com.focusly.app. Sources in app/src/main/java/com/focusly/app. Kotlin 2.1.20, Compose BOM 2025.05.01, min 29, compile/target 36, Hilt 2.56.2 + KSP, Room 2.7.1, Navigation 2.9.0, DataStore 1.1.7, Media3 1.7.1.

## Room `core.database` models
- TaskListEntity(id:Long=0,name:String,color:Long=0xFF9FC4FF,position:Int=0)
- TaskEntity(id:Long=0,title:String,notes:String="",listId:Long=1,scheduledAt:Long?=null,completed:Boolean=false,completedAt:Long?=null,createdAt:Long=now,updatedAt:Long=now,alarmEnabled:Boolean=true,advanceMinutes:Int=0,fullscreen:Boolean=true,snoozeMinutes:Int=5,toneUri:String="",repeatDays:String="",lastFiredAt:Long?=null)
- HabitEntity(id:Long=0,name:String,question:String="",type:String="YES_NO",colorArgb:Long=0xFFCCB9FF,unit:String="",targetValue:Double=1.0,targetType:String="AT_LEAST",frequencyType:String="DAILY",frequencyCount:Int=1,frequencyInterval:Int=1,weekdays:String="1,2,3,4,5,6,7",reminderMinutes:Int?=null,reminderDays:String="1,2,3,4,5,6,7",notes:String="",createdAt:Long=now,startDate:String=today,archived:Boolean=false)
- HabitEntryEntity(id:Long=0,habitId:Long,localDate:String,booleanValue:Boolean?=null,numericValue:Double?=null,note:String="",createdAt:Long=now,updatedAt:Long=now)
- FocusSessionEntity(id:Long=0,type:String,plannedDurationMillis:Long,actualDurationMillis:Long,startedAt:Long,completedAt:Long,status:String)
- SoundMixEntity(id:Long=0,name:String,createdAt:Long=now,updatedAt:Long=now)
- SoundMixTrackEntity(id:Long=0,mixId:Long,soundId:String,volume:Float)
- FavoriteSoundEntity(soundId:String)

## `domain.repository.AppRepository` interface
val lists:Flow<List<TaskListEntity>>, tasks:Flow<List<TaskEntity>>, habits:Flow<List<HabitEntity>>, entries:Flow<List<HabitEntryEntity>>, focusSessions:Flow<List<FocusSessionEntity>>, mixes:Flow<List<SoundMixEntity>>, mixTracks:Flow<List<SoundMixTrackEntity>>, favorites:Flow<List<FavoriteSoundEntity>>
suspend fun saveTask(task:TaskEntity):Long; getTask(id:Long):TaskEntity?; deleteTask(id:Long); saveList(list:TaskListEntity):Long; deleteList(id:Long,deleteTasks:Boolean); saveHabit(habit:HabitEntity):Long; getHabit(id:Long):HabitEntity?; deleteHabit(id:Long); saveEntry(entry:HabitEntryEntity); clearEntry(habitId:Long,date:String); saveFocusSession(session:FocusSessionEntity); saveMix(mix:SoundMixEntity,tracks:List<SoundMixTrackEntity>):Long; deleteMix(id:Long); setFavorite(soundId:String,favorite:Boolean)

## `core.datastore.SettingsStore`
@Inject singleton SettingsStore(context). val values:Flow<Preferences>. suspend fun putString(key:String,value:String), putInt, putLong, putFloat, putBoolean (same key/value). Use androidx.datastore.preferences.core.*PreferencesKey to read flow. Namespace keys focus_*, sounds_*, habit_* etc. Root owns file. Mutable settings may use your own typed wrapper injected around this shared store.

## `core.designsystem`
Colors Bg, Card, CardRaised, Purple, Blue, Peach, Rose, TextPrimary, TextMuted (top-level vals). FocuslyTheme(content). AppCard(modifier=Modifier,color=Card,content:@Composable ColumnScope.()->Unit); SectionLabel(title:String,action:String?=null,onAction:(()->Unit)?=null); PrimaryButton(text:String,onClick:()->Unit,modifier=Modifier,color=Purple,enabled=true); Pill(text:String,color:Color=Purple,selected:Boolean=false,onClick:(()->Unit)?=null); CircleIcon(icon:ImageVector,description:String,onClick:()->Unit,tint:Color=Purple,background:Color=CardRaised,modifier=Modifier); EmptyState(title:String,body:String,action:String,onAction:()->Unit); ToggleRow(title:String,subtitle:String="",checked:Boolean,onCheckedChange:(Boolean)->Unit).

## Route composables
HabitsScreen(viewModel:HabitsViewModel=hiltViewModel()), FocusScreen(...), SoundsScreen(...) own internal navigation state. Root scaffold owns global top header + bottom nav, screens receive remaining full content area. Can add optional args onNew/onBack as needed; tell root signature. Screen top titles contextual internal screens allowed. Material Icons.Outlined and AutoMirrored imports available extended icon dependency.

## Alarms
Root owns core.alarms.AlarmScheduler with suspend scheduleHabit(habit:HabitEntity), cancelHabit(id:Long), task scheduling. Habit save repository auto calls scheduling? No: ViewModel explicitly calls scheduler after save/cancel, root supports that. Habits need mark done notification root receiver.
