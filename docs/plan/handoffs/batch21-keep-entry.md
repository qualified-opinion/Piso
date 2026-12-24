# Batch 21: adding an entry takes less retyping (U17, U18)

Two things made the Add transaction form slower than it should be. Both were found in the December review. This batch has no database change, and it doesn't change when or how Piso locks.

- **Repo:** `qualified-opinion/Piso`
- **Branch:** `fix/piso-b21-keep-entry`, from `main` at `c5e32bc` (PR #27).

## What the review found
1. **A half-typed entry was lost (U17).** Piso locks as soon as Jan leaves it, for example to read an amount in a banking app or a message. The lock screen replaced the whole app, so the open form and everything typed in it were gone after the PIN. Turning the phone did the same.
2. **The account always started as the first one (U18).** Someone who mostly pays from the third account had to change it on every entry.

## Scope
- **U17:** `MainActivity` keeps the app's saveable state while the lock screen shows (`rememberSaveableStateHolder`). The form's type, amount, category, subcategory, note, date and accounts are saveable. So is whether the form is open, on Home and in Activity.
- After a reset, nothing from before comes back: the Welcome screen clears the kept state.
- **U18:** a new entry starts with the account of the last entry typed in for that type (expense, income or transfer). Goal, debt, investment and recurring entries don't count, and neither do archived accounts. Once Jan picks an account, switching the type leaves it alone.

## Privacy
What is typed is kept in Android's saved screen state, the way the Activity search text already was. Piso doesn't write it to its own storage or to a log. The form isn't shown until the PIN or fingerprint is accepted.

## Side effects
Screens also keep their scroll position, and Budgets its History page, through a lock.

## Not in this batch
- The other forms (goals, debts, recurring, budgets, accounts, investments) still start over after a lock.

## Tests
- `MainActivityKeepsEntryTest`: the form is hidden by the lock, comes back as typed after unlocking, and doesn't come back after a reset.
- `KeepEntryTest`: every field survives, an edited entry keeps its changes, and the starting account follows the type until one is picked.
- `EntryAccountsTest`: which account a new entry starts with.

## Phone checks (once released)
- Start an expense, type an amount and a note, switch to another app, come back and unlock. The form is still open with both.
- Do the same while editing an entry in Activity.
- Record an expense from your second or third account, then add another. It starts with that account.
