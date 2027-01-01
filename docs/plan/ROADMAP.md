# Piso roadmap

Updated 2027-01-01. Main is at `a809ccd` (PR #32). The latest release is v1.0.10 (2026-12-25), published by Jan and built from `bd4fbf5`.

## What Piso is
Piso is Jan's private, offline personal finance tracker for Android, covering accounts, transactions, budgets, goals, debts and investments in pesos. It's built with Kotlin, Compose and Room, and it has a PIN lock, `FLAG_SECURE` and no network access. Backups are JSON export and import, and CSV export.

## In plain words
- **Done:** the first six batches of fixes are merged. Money totals are right, backups and restores are safe, the PIN lock holds, safety copies are cleaned up properly, and a set of small fixes is in (B1 to B6).
- **Done since:** B7 lets Jan record goal and debt moves on a past date. B8 lets Jan take money out of a goal and correct an account balance without a fake income or expense.
- **Also done:** B9 only offers the lock-screen RESET after 10 wrong PINs (Jan's decision D1).
- **Also done:** B10a lets Jan look back at past months' budgets (PR #16).
- **Also done:** B10b lets Jan archive old accounts (database version 4, PR #17).
- **Also done:** B11 adds recurring expenses and income (database version 5, D5 settled: per schedule, PR #18).
- **Also done:** B12 adds a budget history page comparing budget with spending per category over the last 3, 6 or 12 months (no database change, PR #19).
- **Also done:** B13 fixes category renames for recurring schedules, adds a backup reminder and lets Activity search every month (no database change, PR #20).
- **Also done:** B14 adds a year overview: income, spending and amount saved per month, like a monthly P&L (no database change, PR #21).
- **Also done:** B15 adds credit card purchases that count as spending when bought and raise what's owed on the card (database version 6, D6 settled: per card switch, PR #22).
- **Also done:** B16 lets Jan buy or sell investments from an account without counting it as spending or income (database version 7, PR #23).
- **Also done:** B17 lets Jan protect a backup file with a password (no database change, PR #24).
- **Also done:** B18 adds fingerprint unlock, with the PIN kept as the way in (no database change, PR #25). Released in v1.0.7.
- **Also done:** B19 improves the look and feel: readable dark mode, visible field borders, no purple tints, no blank band at the top, Activity grouped by day (no database change, PR #26). Released in v1.0.8.
- **Also done:** seven scan findings from 13 November, including card-deleted edits, debt double-count and the order entries are deleted in (PR #27). Released in v1.0.9.
- **Also done:** B20 keeps a goal's saved amount right whatever order its entries are deleted in (PR #28). B21 keeps a half-typed entry when Piso locks and starts with the account last used (PR #29). B22 lets Activity find amounts typed with a comma and names goal, card and investment moves on Home (PR #30). Released in v1.0.10.
- **Also done:** Pack A stops an old investment buy or sale, or a card payment, from shifting another account after that investment or card is deleted (no database change, PR #31).
- **Also done:** Pack B keeps a half-filled goal, debt, card, account, budget, investment or recurring form through a lock, asks only for the password when a pasted backup needs one, and shows the lockout wait in Change PIN and Remove PIN (no database change, PR #32).
- **In progress:** Pack C refuses a damaged backup with a clear message, caps recurring catch-up, fixes a few messages and leftover names, makes small buttons easier to tap, and lets Undo bring back a deleted entry (no database change).

## Status table

| Batch | Branch | Scope | Status | Pack |
|---|---|---|---|---|
| Pre-plan | various | MVP, ViewModel split, polish, early review fixes | Merged, PRs #1 to #4 | none |
| B3 | `fix/piso-b3-lint-schemas` | P06 BOM and lint in CI, P05 real schemas and migration tests | Merged, PR #5, `09814a2` | review 1 |
| B1 | `fix/piso-b1-money` | P01, P04, P10 money fixes | Merged, PR #6, `240f7ef` | review 1 |
| B2 | `fix/piso-b2-backup` | P02, P14, P18 backup and restore safety | Merged, PR #7, `c428b76` | review 1 |
| B4 | `fix/piso-b4-lock` | P03, P07, P11 lock fixes | Merged, PR #8, `b78d388` | review 1 |
| Docs | `docs/piso-roadmap` | This folder, plus `AGENTS.md` and `CLAUDE.md` | Merged, PR #9, `a0c60b7` | none |
| B5 | `fix/piso-b5-safety-copies` | P20, P21, P22, P24 safety-copy hygiene | Merged, PR #10, `622df4f` | [batch5](handoffs/batch5-safety-copies.md) |
| B6 | `fix/piso-b6-small-fixes` | P15, P16, P25, P23, P26, U4, B5 leftover copy cleanup | Merged, PR #11, `3d4ce09` | [batch6](handoffs/batch6-small-fixes.md) |
| B7 | `feat/piso-b7-backdate` | P08 backdated goal and debt moves, U5 Activity message | Merged, PR #13, `cdb20cd` | [batch7](handoffs/batch7-backdate.md) |
| B8 | `feat/piso-b8-goal-out-adjust` | P09 take money out of a goal, plus Adjust balance (U1) | Merged, PR #14, `af59866` | [batch8](handoffs/batch8-goal-out-adjust.md) |
| B9 | `fix/piso-b9-lock-policy` | P13 RESET only after 10 wrong PINs (D1) | Merged, PR #15, `14f81c4` | [batch9](handoffs/batch9-lock-reset.md) |
| B10a | `feat/piso-b10-past-budgets` | U3 past-month budgets (no schema change) | Merged, PR #16, `bf8dac7` | [batch10](handoffs/batch10-budgets-archive.md) |
| B10b | `feat/piso-b10-account-archive` | U2 account archive (database version 4) | Merged, PR #17, `518a591` | [batch10](handoffs/batch10-budgets-archive.md) |
| B11 | `claude/project-thread-co3kep` | U6 recurring expenses and income (database version 5) | Merged, PR #18, `23daa18` | [batch11](handoffs/batch11-recurring.md) |
| B12 | `claude/project-thread-m9f8cl` | U7 budget vs spending history (no schema change) | Merged, PR #19, `19febb7` | [batch12](handoffs/batch12-budget-history.md) |
| B13 | `claude/project-thread-6gsfiw` | U8 category rename reaches schedules, U9 backup reminder, U10 search all months (no schema change) | Merged, PR #20, `e62b9da` | [batch13](handoffs/batch13-small-fixes.md) |
| B14 | `claude/project-thread-vkg33n` | U11 year overview: income, spending and savings per month (no schema change) | Merged, PR #21, `628b8eb` | [batch14](handoffs/batch14-year-overview.md) |
| B15 | `claude/project-thread-vkg33n` | U12 credit card purchases (database version 6, D6) | Merged, PR #22, `1c6ab40` | [batch15](handoffs/batch15-card-purchases.md) |
| B16 | `claude/project-thread-vkg33n` | U13 investments bought or sold from an account (database version 7) | Merged, PR #23, `4c250c1` | [batch16](handoffs/batch16-investment-moves.md) |
| B17 | `claude/project-thread-vkg33n` | U14 password-protected backup file (no schema change) | Merged, PR #24, `957bd60` | [batch17](handoffs/batch17-backup-password.md) |
| B18 | `claude/project-thread-vkg33n` | U15 fingerprint unlock (no schema change) | Merged, PR #25, `71d567f` | [batch18](handoffs/batch18-fingerprint-unlock.md) |
| B19 | `claude/project-thread-29oc2c` | U16 look and feel: colours, dark mode, top band, Home and Activity layout (no schema change) | Merged, PR #26, `55adb89` | [batch19](handoffs/batch19-ui-polish.md) |
| Scan fixes | `fix/scan-p1` | Seven findings from the 13 November scan (no schema change) | Merged, PR #27, `c5e32bc` | none |
| B20 | `fix/piso-b20-goal-amounts` | P27 goal amount drift, P28 hand-set completed mark (no schema change) | Merged, PR #28, `4fe7902` | [batch20](handoffs/batch20-goal-amounts.md) |
| B21 | `fix/piso-b21-keep-entry` | U17 keep a half-typed entry, U18 start with the account last used (no schema change) | Merged, PR #29, `476be61` | [batch21](handoffs/batch21-keep-entry.md) |
| B22 | `fix/piso-b22-find-and-name` | U19 search amounts as they're shown, U20 clearer names in Home's Recent activity (no schema change) | Merged, PR #30, `bd4fbf5` | [batch22](handoffs/batch22-find-and-name.md) |
| Pack A | `fix/one-sided-transfer-balance` | Old investment and card entries stay one-sided after that record is deleted (no schema change) | Merged, PR #31, `063798c` | none |
| Pack B | `feat/forms-survive-lock` | Keep half-filled forms through the lock, plus backup and PIN messages (no schema change) | Merged, PR #32, `a809ccd` | none |
| Pack C | `feat/restore-safety-polish` | Restore safety, small polish, and Undo for a deleted entry (no schema change) | In PR | none |

B1 to B4 ran in the order B3, B1, B2, B4. B7 goes before B8, because B8 reuses B7's date field.

## Item index
Review 1 (October 2026, [review-1](reviews/review-1-2026-10.md)), review 2 (2026-10-23, [kiln-review-2](reviews/kiln-review-2.md)), review 3 (2026-11-06, shortlist under "Later ideas"), the UI review (2026-11-09, findings in [batch19](handoffs/batch19-ui-polish.md)) and the December review (2026-12-25, B20 to B22).

| ID | Sev | Item | State |
|---|---|---|---|
| P01 | P0 | Debt Remaining auto-fill | Fixed in B1 |
| P02 | P1 | Strict restore, safety copy and undo | Fixed in B2, undo made one-shot in B5 (P21) |
| P03 | P1 | Picker lock exemption | Fixed in B4 |
| P04 | P2 | Exact debt revert | Fixed in B1 |
| P05 | P2 | Real schemas and migration tests | Fixed in B3 |
| P06 | P2 | BOM fix and lint in CI | Fixed in B3 |
| P07 | P2 | Monotonic PIN lockout | Fixed in B4 (the `apply()` gap is hardening only) |
| P08 | P2 | Backdate goal and debt moves | Fixed in B7 |
| P09 | P2 | Take money out of a goal | Fixed in B8 |
| P10 | P3 | Goal completion updated by id | Fixed in B1 |
| P11 | P3 | Rate-limit every PIN check | Fixed in B4 |
| P12 | P3 | PIN key derivation (KDF) | Cut for now |
| P13 | P3 | RESET from the lock screen | Fixed in B9 (after 10 wrong PINs) |
| P14 | P3 | Honest export result | Fixed in B2 |
| P15 | P3 | Budget edit keeps its month | Fixed in B6 |
| P16 | P3 | Allow ₱0 investment value | Fixed in B6 |
| P17 | P3 | Accounting time zone | Cut |
| P18 | P3 | Consistent export snapshot | Fixed in B2 |
| P19 | P3 | Money stored as `Double` | Cut |
| P20 | **P1** | Reset leaves the safety backups, so the lock can be bypassed through Undo restore | Fixed in B5 |
| P21 | P2 | Undo restore never goes away, has no confirmation and switches back and forth | Fixed in B5 |
| P22 | P2 | Clear All Data has no safety copy | Fixed in B5 |
| P23 | P3 | Import is parsed on the main thread with no size cap | Fixed in B6 |
| P24 | P3 | Clipboard backup isn't marked sensitive | Fixed in B5 |
| P25 | P3 | A debt payment with no account counts as spending | Fixed in B6 |
| P26 | P3 | Unused Secrets and Roborazzi plugins | Fixed in B6 |
| P27 | P1 | A goal's saved amount ends up wrong when money added is deleted before the entry that took it out | Fixed in B20 |
| P28 | P2 | Any edit or move reopens a goal Jan marked completed by hand | Fixed in B20 |
| U1 | UX | Adjust balance without a fake transaction | Fixed in B8 |
| U2 | UX | Archive or hide old accounts | Fixed in B10b (database version 4) |
| U3 | UX | View past months' budgets | Fixed in B10a (no schema change needed) |
| U4 | UX | Tell Jan that Share Backup will need the PIN on return | Fixed in B6 (copy only) |
| U6 | UX | Recurring expenses and income, so fixed costs aren't typed every time | Fixed in B11 (database version 5) |
| U7 | UX | See budget against spending over past months, to find overspending | Fixed in B12 (no schema change) |
| U8 | P2 | Renaming a category doesn't reach recurring schedules, so their entries miss the renamed budget; deleting a category only a schedule uses removes it | Fixed in B13 |
| U9 | UX | Backup reminder: show the last backup file date and remind on Home after 30 days | Fixed in B13 |
| U10 | UX | Activity search only covers the month on screen; no Adjustments filter | Fixed in B13 |
| U11 | UX | Year overview: income, spending and amount saved per month, like a monthly P&L | Fixed in B14 |
| U12 | UX | Credit card purchases that count as spending and raise what's owed on the card | Fixed in B15 |
| U13 | UX | Buy or sell an investment from an account without it counting as spending or income | Fixed in B16 |
| U14 | UX | Backup files can be read by anyone once they leave the phone; add an optional password | Fixed in B17 |
| U15 | UX | Typing the PIN every time is slow; add fingerprint unlock with the PIN kept as the way in | Fixed in B18 |
| U16 | UX | Dark mode hard to read, invisible field borders, purple tints, blank band at the top, cramped Home and Activity | Fixed in B19 |
| U17 | UX | A half-typed entry is lost when Piso locks or the phone rotates | Fixed in B21 |
| U18 | UX | Add transaction always starts with the first account | Fixed in B21 |
| U19 | UX | Searching an amount with a comma or peso sign finds nothing | Fixed in B22 |
| U20 | UX | Home calls every goal move "Savings" and every card or investment move "Transfer" | Fixed in B22 |
| U5 | UX | Activity says "Change this from the Goals tab" (or Debts), but neither tab can change a past move | Fixed in B7 (copy only) |

## Decisions Jan owes
Each pack uses the default below unless Jan says otherwise.

- **D1 (P13), lock-screen RESET.** Settled 2026-10-24: Jan chose to offer RESET only after 10 wrong PINs (B9). The other options were keeping it as is or a 24-hour wait.
- **D2 (P24), clipboard backup export.** Settled in B5: kept and marked sensitive.
- **D3, paste-JSON import.** Keep it or remove it? Default: keep it.
- **D4 (U2 and U3).** Settled 2026-10-24: Jan chose both. Past budgets turned out to need no database change (B10a); the account archive does (B10b).
- **D5 (U6), recurring entries.** Settled 2026-10-26: Jan chose per schedule. Each schedule has an "Ask me before recording" switch, off by default.
- **D6 (U12), when a card purchase counts as spending.** Settled 2026-11-06: Jan chose when bought, with a per-card "I record purchases on this card" switch. Payments to such a card are transfers, not spending.

## Later ideas (not scheduled)
P12 PBKDF2 for the PIN hash.

Review 3's shortlist (2026-11-06) is all scheduled (B14 to B18).

## Cut list
- **P17 time zone:** Jan lives in Manila, and the change would alter how dates are stored.
- **P19 integer centavos:** rounding on every write works, and no drift bug has been found. It's an L-sized migration.
- **P12 KDF:** the database isn't encrypted, so the PIN hash isn't what protects the data. It may come back later.

## How work is run
1. Kiln writes a handoff pack, and Jan says go, directly or as "from Jan via Atlas".
2. Nightshift builds it on the pack's branch (Codex by default) and opens one PR that also updates this status table.
3. Kiln reviews the PR with a different engine (Claude Code for Codex PRs) and posts approve or changes needed in Coding.
4. Nightshift squash-merges pinned to the approved head, after green CI and Jan's OK.
5. Signed APKs are built only on request through `android-release.yml`. Jan tags and releases himself.

## Open verification (Jan's phone checks)
- No phone checks are recorded for v1.0.3 lock behaviour (picker return, Home during a picker, Share Backup relock). Report them if done.
- After B5: RESET on the lock screen, then set up with no PIN. Settings must not show Undo restore.
- After B20 (once released): see the phone checks in [batch20](handoffs/batch20-goal-amounts.md).
- After B19 (released in v1.0.8): see the phone checks in [batch19](handoffs/batch19-ui-polish.md).
- After B18 (released in v1.0.7): see the phone checks in [batch18](handoffs/batch18-fingerprint-unlock.md).
- After B17 (once released): see the phone checks in [batch17](handoffs/batch17-backup-password.md).
- After B16 (once released): see the phone checks in [batch16](handoffs/batch16-investment-moves.md).
- After B15 (once released): see the phone checks in [batch15](handoffs/batch15-card-purchases.md).
- After B14 (once released): see the phone checks in [batch14](handoffs/batch14-year-overview.md).
- After B13 (once released): see the phone checks in [batch13](handoffs/batch13-small-fixes.md).
- After B12 (once released): open Budgets, tap History, and see the category you overspent most at the top in red with the right amount; switch between 3, 6 and 12 months; see unbudgeted spending listed at the bottom; system back returns to Budgets.
- After B11 (once released): add a daily ₱50 fare starting two days ago and see three entries (two days ago, yesterday and today) in Activity with the right dates and the wallet ₱150 lower; add monthly rent on the 31st and see the next date go to 30 November; turn on "Ask me before recording" for electricity and see it wait on Home until you tap Record; delete a schedule and see its past entries stay.
- After B10a (once released): go back to last month in Budgets and see last month's budgets and spending; the forward arrow is disabled on this month.
- After B10b (once released): archive an old e-wallet and see it gone from the add-transaction picker, net worth unchanged, and its history still in Activity; unarchive it again from the Archived section.
- After B9 (once released): lock Piso and see no reset button; enter 10 wrong PINs and see it appear; unlock with the right PIN, lock again, and see the button gone.
- After B8 (once released): take money out of a goal into another account and see both balances move; adjust a wallet up and down and see Spent unchanged; export CSV and see the adjustment's sign.
- After B7 (once released): add money to a goal dated last month and see it under last month in Activity; record a debt payment dated last month and see this month's Spent unchanged; tap a goal move in Activity and read the new message.
- After B6 (once released): edit a past month's budget and see it stay in that month; save a ₱0 investment; make a no-account debt payment and see Spent unchanged; pick a large non-backup file to import and see an error, not a freeze; read the Share Backup PIN note.

## First message for an agent starting alone
"Read `AGENTS.md` and `docs/plan/ROADMAP.md`. Take the first batch whose status is 'Pack ready, waiting on Jan's go', but only once Jan has said go. Follow its pack in `docs/plan/handoffs/`. Work on its branch, run `./gradlew test lintDebug assembleDebug`, open one PR that updates the status table, and don't merge."

## Facts a new owner needs
- The repo was renamed from `JanReins/Piso` to `qualified-opinion/Piso`. The package stays `com.janreins.piso`.
- Safety copies are stored as `filesDir/backups/pre-import-<19-digit ms>.json`. The last three are kept (`BackupSafety.kt`).
- The release key is Jan's ("Qualified Opinion, Cebu City"). Its secrets are in repo secrets and are never committed.
- The Room database is at version 7 (B16), with schemas in `app/schemas/`.
