# Local export formats

The reusable CSV writer emits UTF-8 text with CRLF record boundaries, doubled internal quotes, and quoted fields containing commas, quotes, or line breaks. Unicode and Bangla remain intact. A mismatched record/header column count fails rather than silently producing malformed CSV. Finance amounts are formatted exactly from integer minor units using two decimal places.

Habit CSV columns: Date, Habit Name, Category, Type, Unit, Target, Target Type, Actual Value, Boolean State, Success Status, Entry Note. The selected date range is inclusive and can contain one habit or all habits.

Focus CSV columns: Date, Start Time, End Time, Planned Duration, Actual Duration, Session Type, Completion Status, Linked Task, Interruptions. Missing canonical information remains empty; the app does not fabricate it.

Finance CSV columns: Date, Time, Type, Category, Amount, Note, Recurring. Currency amounts use the documented BDT minor-unit strategy (100 poisha per taka). Local dates and times use `java.time` and the device time zone where the canonical source is an instant.

Finance PDF reports are created on the device using `PdfDocument` and contain the chosen period, income/expense totals, balance, category totals, budgets for the last selected month, and transaction summaries. Each page repeats the report title/period/page number. Long text wraps at a fixed character width and records paginate; this is a simple local report rather than a full document layout engine.

The Export Center also includes Tasks, Notes, Journal, Goals, Bookmarks, Subtasks, Habit Definitions/Categories, Note Checklists/Folders, Bookmark Categories, Planner Entries, Goal Milestones, and Goal Progress CSVs. Date filtering follows each canonical record's meaning:

| Report | Inclusive range uses |
| --- | --- |
| Habit history | Entry local date; optional habit selection |
| Focus | Completed timestamp in the device time zone |
| Finance / Journal / Planner / Goal Progress | Record local date |
| Tasks / Subtasks / Bookmarks / Milestones | Created timestamp in the device time zone |
| Notes / Note Checklists | Updated timestamp in the device time zone |
| Goals | Start date |
| Habit Definitions / Categories / Note Folders / Bookmark Categories | All canonical definitions; period does not filter these |

The Tasks report omits detailed alarm/list relationships, the Goals report omits hierarchy/category/color, and Focus rows have empty linked-task/interruption cells because those values are absent from the session schema. Use **Export Full Backup CSV** in **Backup & Restore** to preserve all canonical fields and relationships in one restorable file.

Activity Result Storage Access Framework contracts select the output or restore destination. Files are written off the main thread; no broad storage permission is needed. Exported documents can be opened or shared using granted content URIs. Cached share copies use FileProvider and the restricted `cache/exports` path. The **Import Backup File** action accepts Full Backup CSV and `.focuslybackup` files.

Finance and Journal exports require their protected area grants. Notes, note checklists and note folders require a dedicated private-content grant when any private note exists. Other reports use the Backup & Restore grant when that area is protected; the whole-app gate also protects access to the Export Center. The writer rechecks access immediately before reading records. Files saved outside the app remain readable after grants expire.
