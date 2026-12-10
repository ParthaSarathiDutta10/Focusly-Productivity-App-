# Habit reference audit

Source: `/Users/parthasarathidutta/Downloads/habit tracker.mp4` (AVFoundation duration 259.18 seconds; PyAV video timeline 258.55 seconds). Inspected all 259 full-timeline samples at 1-second intervals in `docs/reference/habits/sheet-00.jpg` through `sheet-10.jpg`, then enlarged frames at 17, 26, 32, 37, 80, 140, 150, and 209 seconds. The supplied habit screenshots provide the final dark Focusly visual direction; the reference video supplies interactions.

This is a full-duration sampled inspection, not a claim of frame-by-frame playback. A tap or animation shorter than one second may fall between samples. Where a result is visible but its exact gesture is not, the table says so. No UI or domain implementation preceded this audit.

| Timestamp | Screen / action | Observed result |
| --- | --- | --- |
| 0 s | Habit list | Header Habits with add, filter, overflow. Recent date columns descend from Tue 6, Mon 5, Sun 4, Sat 3. Existing measurable Network row displays per-day numbers and unit `qw`. |
| 1–4 s | Add | Modal presents Yes or No and Measurable, each with example questions. |
| 5–16 s | Create Yes/No | Form includes name, question, chosen color, frequency, reminder, optional notes and Save. User enters Leetcode and its daily question. |
| 17–18 s | Open frequency | Radio dialog includes Every day, Every N days, N times per week, N times per month, N times in N days. Numeric fields shown. User retains Every day. |
| 20–24 s | Reminder | Analog hour and minute clock, AM/PM controls, CLEAR and DONE. User chooses 9:00 AM. |
| 25–26 s | Reminder days | Setting appears after reminder is enabled. Select days dialog has Saturday through Friday, checkboxes, CANCEL, OK. All are selected in inspected state. |
| 27–31 s | Notes field | Optional note field is focused; nothing substantive is entered. |
| 32–34 s | Change color | 4 columns × 5 rows, 20 colored circles. Current color has a checkmark. User selects pink; form color changes. |
| 35–38 s | Save / Yes-No cell | Leetcode appears as pink row. Per-date tap opens a Notes modal and success/failure actions (check/cross). Success causes short confetti over grid. |
| 39–51 s | List | Leetcode is absent while Network remains. The intervening gesture is not resolved by sampling; this is not proof of deletion or archive. |
| 52–71 s | Add Measurable | Measurable opens a form with name, question, unit, target, frequency, target type, reminder, notes. User enters Walking, question, unit `10` and target `10`; target type remains At least. |
| 72–77 s | Reminder / color | Analog clock sets 5:00 AM. 20-color picker selects yellow. Save returns to list. |
| 78–83 s | Historical numeric log | Walking row can be logged in a prior date column. Numeric modal has editable value, Notes area and Save. Saving 10 updates that cell. |
| 84–88 s | Another numeric log | User enters 12 in another Walking cell; saved grid updates and confetti appears on success. |
| 90–129 s | Another Yes/No habit | Codefore is created with question `Did you solve code forces`, 6:00 AM reminder, Every day frequency and pink color. |
| 130–137 s | Yes/No historical completion | Date modal check/cross is used twice. Grid shows successes on separate historical days and confetti follows each success. |
| 139–148 s | Yes/No detail | Name tap opens detail with back, edit pencil, overflow. Question, frequency and reminder metadata; Overview has circular Score, Month, Year and Total. Score line graph has Week selector, 0–100% scale. History bars have Week selector. Scroll exposes multi-month Calendar with EDIT, dated Best streaks horizontal bars, and month-by-weekday Frequency visualization. |
| 150–158 s | Measurable Network detail | Metadata shows question, target 12 `qw`, Every day, reminder Off. Target rows Today/Week/Month/Quarter/Year compare logged aggregate with configured target. Score line, numeric Day history bars with labels, Calendar, Best streaks and Frequency all reflect Network data and blue color. |
| 162–166 s | Walking detail | Same measurable sections in yellow. History values 10 and 12 are visible; Calendar and best streaks reflect these date logs. |
| 169–186 s | Revisit details | User revisits Network, Codefore, Walking and scrolls their analytics; data and colors remain consistent. |
| 189–209 s | New measurable / validation | Development is entered. Save with empty target stays on form and marks target with red error. |
| 210–235 s | Finish measurable form | User enters target 6, unit `hr`, question `Did you spend in development`, purple color. Save succeeds. Reminder remains Off. |
| 238–245 s | Development numeric logs | Historical date entry 2 is saved, then another entry 7 is saved. Cells update in purple and retain `hr` labels. |
| 250–258 s | Development detail | Target summaries, score, bars 2/7, multi-month Calendar, best streak of one successful date and weekday/month Frequency are displayed. |

## Prompt requirements beyond demonstrated taps

The video displays, but does not open, filter and overflow. It displays edit pencils and Calendar EDIT without an inspected edit flow. At most/Exactly target evaluation, specific-weekday frequency, clear history, archive/delete confirmation, score/history selector option lists, and disabling confetti are specified by the master prompt rather than demonstrated taps. They must be implemented according to the prompt and labeled as prompt-derived, not claimed as observed video behavior.

## Storage and module contract needed

- Habit: stable ID, `YES_NO`/`MEASURABLE`, name, question, ARGB color, optional unit, numeric target, `AT_LEAST`/`AT_MOST`/`EXACTLY`, created local date, created/updated timestamps, optional notes, archived flag.
- Habit schedule: habit ID, type `DAILY`/`EVERY_N_DAYS`/`WEEKLY_COUNT`/`MONTHLY_COUNT`/`COUNT_IN_N_DAYS`/`WEEKDAYS`; positive interval/count/window values, weekday mask, anchor local date. Flexible frequency calculations should evaluate completed periods and prorate elapsed targets rather than pretending there is one compulsory event every day.
- Habit reminder: habit ID, enabled time as local minutes after midnight, weekday mask. Reminders must use both habit schedule and chosen reminder days, and root-owned Android alarm infrastructure must restore them after reboot/timezone change.
- Entry: unique habit ID + epoch day; nullable Boolean for Yes/No or numeric value for measurable; optional note; created/updated timestamps. Clearing a date removes the entry. Editing configuration retains entries.
- Repository Flow of habits and all entries; save/upsert habit, entry, delete entry, archive/unarchive, permanently delete confirmed habit history. UI reads only ViewModel StateFlow.
- Calculations: target evaluation; scheduled dates and elapsed opportunities; score excluding future dates; month/year change; aggregate numeric values; streaks skipping nonscheduled days; period buckets for score/history; target summaries derived from schedule and calendar lengths; weekday/month frequency from actual successful entries.
- Main view: screenshot-inspired habit cards plus recent dates and editable aligned daily grid, quick numeric log, selected-date total, add/filter/overflow, weekly chart. Separate type chooser, complete forms, numeric and Yes/No log dialogs, archived filter, detail analytics, historical calendar editing.

## Required verification

Unit cases: target boundaries for each target type; no-record At most must not become a success; future exclusion; daily and specific-weekday schedules; interval anchors; flexible count periods; current/longest streak; month boundaries/leap year; measurable aggregation and target periods. UI cases: create each type, choose color, configure schedule/reminder/days, save validation, record success/failure/clear/numeric/note for today and prior date, open detail and edit/archive.
