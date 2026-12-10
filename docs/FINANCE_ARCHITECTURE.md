# Finance and savings

Finance uses the existing `focusly.db` Room database through `FinanceDao` and the injected singleton `FinanceRepository`. Six additive version-2 tables store categories, transactions, budgets, recurrences, savings goals, and contributions. No bank account or server connection exists. Defaults contain eleven expense and five income categories, including independently typed `Other` categories; no sample balances or transactions are inserted.

## Money and dates

Transaction amounts, budget limits, savings targets, and contributions are positive `Long` **poisha**, with 100 poisha per BDT. Income/expense type determines the sign in balance calculations. Input is parsed using BigDecimal, rounded HALF_UP to two decimal places, and converted with exact Long conversion; input and contributions are bounded to 999,999,999,999 poisha. For example, `৳12.345` records 1,235 poisha. Only final visual chart fractions use Float. Export amounts are exact decimal BDT values.

Daily dates are ISO LocalDate strings. Optional transaction time is minutes after local midnight, with 0–1439 allowed. Creation/update moments are epoch milliseconds. The dashboard balance is lifetime recorded income minus expense; selected-month totals and category percentages use only that period. A zero expense period displays an empty chart rather than a fabricated percentage. Budgets store `monthKey` (`YYYY-MM`) and a non-null `categoryKey`: zero means overall and positive values identify expense categories. Their unique index prevents duplicate overall and per-category budgets, including the SQLite-null uniqueness edge case.

## Recurring records

Each recurrence has an original anchor date, cadence (`DAILY`, `WEEKLY`, `MONTHLY`, `YEARLY`), interval count 1–365, next date, last generated period, and enabled flag. The recurrence source ID plus occurrence date is uniquely indexed on transactions. Catch-up inserts each occurrence with IGNORE, then advances the cursor **inside the same Room transaction**, so duplicate workers and restarts cannot double-record a period. Deleting an occurrence does not rewind its source. Deleting a recurring rule keeps generated history and clears its foreign-key source.

Monthly recurrences retain their original day through short months: Jan 31 → Feb 28 → Mar 31. Yearly Feb 29 recurrences return to Feb 29 during leap years. A bounded batch (default 1,000 occurrences) prevents imported long histories monopolizing the transaction executor. `RecurrenceGenerationResult.hasMore` tells the worker to retry the remaining catch-up. The daily unique WorkManager job and an app-start catch-up job share the existing Hilt database/repository. WorkManager schedules are approximate and may run late after force-stop or power restrictions; catch-up records missing local periods when the app returns.

Recurrences record bookkeeping events. They never debit a bank, pay a bill, or verify that a payment occurred. The UI must identify scheduled entries and allow correction.

## Savings vaults

A savings goal stores identity, exact target, optional deadline, note, color/icon, and completion moment. Its current balance is `SUM(savings_contributions.amountMinor)`, never a separately edited balance. Contribution creation, changes, deletion, and completion updates occur transactionally. Removing a contribution below the target clears completion. Contributions are local records of savings activity and do not subtract money from the finance ledger or transfer funds. Bank-transfer, round-up, and auto-deposit imagery from the reference must be described as local plans if exposed; no automatic bank behavior is claimed.

## Queries and exports

Transactions query by inclusive date range, type, category, note/category search, amount range, and bounded limit/offset. Date, category, recurrence, contribution, and budget indices support the selected period. SQL computes totals and category/daily summaries; Compose must not rescan lifetime finance history on every animation tick. Local CSV/PDF export is owned by the shared export service and uses the same DAO queries, user-selected SAF destinations, UTF-8 CSV escaping, and Android PdfDocument on Dispatchers.IO. PDF must contain actual selected-period totals, category totals, budgets, and transaction summaries.

## Generic goals

`GoalDao`/`GoalsRepository` also use the existing database. `goals`, `goal_milestones`, and `goal_progress_entries` store the five requested types: PERCENTAGE, NUMERIC, MONEY, COUNT, MILESTONE. Current/target values are canonical decimal **strings**, interpreted with BigDecimal so MONEY remains exact. MONEY allows two decimal places; COUNT/MILESTONE require integers; generic fractional values allow six places; percentages stay in 0–100. Positive targets and nonnegative current values are validated. Visual progress clamps to 0–100%; the stored actual value remains intact if it exceeds the target.

Parent links are validated by walking the full ancestor chain inside a transaction, rejecting self-links, missing parents, and cycles. Deleting a parent detaches its children. Milestones and progress history cascade with their goal. Milestone goals derive their current/target counts and completion from ordered milestone records. Progress entries record exact **absolute** values with local date, epoch moment, and note; history is not a second independently editable current balance.

## Verification

Pure `FinanceMathTest`/`GoalMathTest` cover poisha rounding, Bangla amount input, invalid/overflow amounts, original recurrence anchors/leap years, overspent budgets, all five goal types, exact MONEY values, and hierarchy cycles. `FinanceGoalsPersistenceTest` covers actual Room income/expense/category totals, unique budget replacement, concurrent recurrence deduplication, contribution-derived savings completion/deletion, goal history, milestone completion, and parent-cycle rejection. Migration verification belongs to the shared version-1-to-2 integration test.

## Screens and actions

`FinanceScreen(onBack, vm = hiltViewModel(), quickExpense = false, onQuickConsumed = {})` preserves the uploaded dark finance hierarchy: mint balance card, four compact actions, budget progress, actual category ring, expense pulse, savings cards, and transaction history. The quick-expense pulse waits for persisted categories, opens the real Expense editor, and consumes the request. Transaction editors support income/expense, category, exact amount, date/time, note, edit, and confirmed deletion. The menu opens custom category and recurring managers, selected-filter CSV, and a PDF report. Monthly budget management supports independent overall/category limits. Budget totals always use the full calendar month, even when history is filtered to a custom range. Overspent labels can exceed 100%; only the progress bar clamps.

Savings creation supports target, optional initial contribution, deadline, notes, icon, and tint. Initial contribution plus vault creation is one transaction. Vault detail derives 25/50/75/100% milestone thresholds from the target, shows exact remaining funds/deadline daily pacing, queries six monthly contribution totals, and permits adding/editing/deleting contributions. The contribution history never pretends money was moved at a bank.

`GoalsScreen(onBack, vm = hiltViewModel())` offers goal search/status filters, all five types, category, tint, deadline, notes, hierarchy-safe parent selection, progress recording, ordered milestone CRUD/completion, sub-goals, and a history chart/list. Goal overview and history chart normalization run on Dispatchers.Default. Editing a milestone goal derives its values from canonical milestones before saving, so identity edits do not inject an artificial zero into history.

Compose screens collect with lifecycle awareness and use keyed LazyColumn/LazyRow lists. Transaction and contribution history initially load 200 records; goal search loads 200 and history loads 500. Explicit Load More continues without a 2,000-record cutoff. Exports stream all selected transactions/all goals in 1,000-row DAO pages, independent of the UI's loaded subset. CSV tests verify Unicode, quotes/newlines, one-poisha amounts, and goal parent IDs. `FinanceGoalsUiTest` exercises the quick-expense route and exact persisted amount, plus goal creation and absolute progress from real controls.

SAF exports show progress and Open/Share/Done after success. `FinanceExportService.csv(uri, filter)` and `.pdf(uri, filter)` can also be called from Export Center. `GoalsExportService.csv(uri)` and `.pdf(uri)` export all generic goals. Finance PDF distinguishes the unfiltered selected-period overview from the active-filter transaction list and labels budgets by their complete month. All reports are generated locally using CsvWriter and Android PdfDocument.
