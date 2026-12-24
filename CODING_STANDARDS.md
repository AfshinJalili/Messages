# AFSH Messages — coding standards

Judgment-call conventions for this repo: separation of concerns, the owning files for each
rule, deduplication, and the rendering/validation boundary. Read this before writing or
reviewing code. The navigation map and runbook (build, test, CI, release, website) stay in
[AGENTS.md](AGENTS.md).

## Constraints

When two constraints conflict, pick the lowest future maintenance cost and name the tradeoff in the commit.

- Separation of concerns. Policy lives in focused Kotlin helpers. Persistence lives in DAOs, database migrations and provider access. Presentation lives in Compose and UI state. Android entry points coordinate calls. Put a concern where this repo already puts it.
- Encapsulation. Public contracts only. Read another owner's tables and caches through its operations. Keep mutation and invalidation together. Do not add a second cache or writer.
- One rule change touches one owner. An owner is a focused file or package, not necessarily a Gradle module.
- Grep before writing logic. One home per rule, threshold, format or schema fact. Do not abstract coincidental similarity.
- Simplest working shape. Function over class. No speculative hooks, flags or frameworks.
- If you describe a type with "and", split it. Names say intent. Comments explain constraints and non-obvious decisions.
- Domain code takes and returns plain values. Android types stay at the boundary that already uses them.
- Composition over inheritance. Open a type for extension only after the same change has happened twice. No `a.b.c.d`. Validate at the edge. A failed read or write stays a failure. Prefer boring, existing platform APIs.

### One owner

Extend the existing owner and route callers through it.

- Incoming spam: `IncomingSpamClassifier` and `RuleBasedFilter`.
- Inbox category and ordering: `InboxFilter.kt`.
- Inbox refresh and reconciliation: `InboxRepository` and `InboxReconciler`.
- Messaging events, app presence, and attention policy: `MessagingEvents.kt`, `AppPresence.kt`, and `AttentionPolicy.kt` (see `GLOSSARY.md` and `docs/adr/0001-messaging-events-and-attention-policy.md`).
- Search normalization and matching: `SearchText.kt` (`SearchQuery`). Which messages a search reads, from Room and from Telephony: `MessageSearch.kt`. The order results are shown in: `SearchRanking.kt`.
- Dates and the calendar (Gregorian or Jalali, chosen in Settings independently of the language; a Persian phone starts in Jalali on first run): `helpers/CalendarDates.kt`, entered from UI through `dateText()` and the labels in `ui/components/RelativeDay.kt`. Never format a date with `android.text.format.DateFormat`, Joda or `java.time` directly; time-only patterns are fine.
- Pending removal and Undo: `UndoDeletion`.
- Short messages without an action: `toast()`, which says them through `Notices` in `ui/components/Notices.kt`.
- Receiver work that outlives `onReceive` (provider writes, sending, re-arming alarms): `goAsyncInBackground` in `receivers/ReceiverWork.kt`. Never start a bare background thread from a receiver.
- Shared Compose presentation: `ui/components/` (`AfshListRow` / `ListRowTokens` in `ListRow.kt` for setting, sheet and destination rows; `AfshDropdownMenu` / `AfshMenuItem` in `AfshMenu.kt` for overflow menus; `AfshSheet` in `AfshSheet.kt`; `AfshDialog` / `AfshDatePickerDialog` in `AfshDialog.kt`; `AfshDatePicker` in `AfshDatePicker.kt`).
- Fonts, typography and reading direction: `ui/AfshTheme.kt` (all 15 Material 3 typography slots, `tabular()`, `forPattern()`, `forFieldContent()`, `withLabelDirection()`, `isolate()`, `ltr()`, `ContentFontVisualTransformation`, `PatternFontVisualTransformation`) and `ui/components/ContentText.kt` (`ContentText`, `PatternText`, `MixedLocaleText`). Never use `FontFamily` outside `ui/AfshTheme.kt`; see Fonts in `DESIGN.md`.
- Design tokens: `DESIGN.md`.

Before changing a rule, find its implementation and every caller, including SMS/MMS receivers and notification actions. Consolidate copies of that rule first. A small fix stays a small fix.

A new rule goes in its owner's file. Create a new file only when that owner cannot hold it. A function-level import used to dodge a cycle means the logic is in the wrong file.

### One definition

On the second use of existing logic: move it to the shared owner, switch the original caller with tests green and no behaviour change, then build the new use. Grep the expression first and list every copy. The move switches them all, or the commit names each copy left and why. Guards, ordering, identity and results stay. A behaviour change is its own commit. The same applies to a schema fact and to a repeated piece of UI.

Telephony records, Room caches and app-local metadata have different owners. For changed state, name the authoritative store, its writers and how the cache refreshes. Reconciliation keeps app-owned metadata.

SMS and MMS IDs can overlap. Preserve transport identity in selection, read tracking and actions. Preserve the original text when normalizing it for search.

### Rendering displays policy

Composables render state and emit events. They do not write provider or database state, and they do not decide spam, retention, read-state or sending. UI state may derive labels, grouping, selection and layout. Who sees a value is decided in the owner. Action visibility does not replace validation in the operation that performs the action.

Validate external inputs at Android entry points and import boundaries. Propagate cancellation.

### Changes

Refactor first, then change. Keep a behaviour-preserving refactor and a behaviour change out of one unverifiable diff.

A rule that matters is enforced by CI or a hook. Extend the smallest existing check that detects the regression. State which gates ran and which acceptance conditions remain unverified.

Use synthetic data or a disposable device for destructive cases. Wake and unlock the phone before instrumentation.

