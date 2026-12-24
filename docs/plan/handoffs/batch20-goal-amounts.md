# Batch 20: goal amounts stay right (P27, P28)

The December review checked what happens when entries are deleted. A goal's saved amount could end up wrong, and a goal marked completed by hand didn't stay that way. This batch fixes both. It has no database change.

- **Repo:** `qualified-opinion/Piso`
- **Branch:** `fix/piso-b20-goal-amounts`, from `main` at `c5e32bc` (PR #27).

## What the review found
1. **Phantom savings (P27).** Add ₱1,000 to a goal, take ₱1,000 out, then delete the "add" and after it the "take out". The goal ended at ₱1,000 with no entries behind it. The saved amount was cut off at zero after the first delete, so the second delete added back money that was never there. Debts and investments had the same problem and were fixed earlier; goals were left out.
2. **Completed by hand didn't stick (P28).** "Mark completed" on a goal below its target was undone by any later edit, even a new name. "Reopen" on a goal at its target was undone the same way.

## Scope
- **P27:** the stored amount may go below zero between two deletes, as a debt's balance already can. Every screen shows it as ₱0 (`Goal.savedAmount()`), and the goal's card says how much more was taken out than added, so the gap isn't hidden. Taking money out still never goes past what is saved.
- **P28:** the completed mark changes by itself only when the saved amount crosses the target, up or down.
- A backup with such a goal can be restored. Piso v1.0.9 and older refuse that file, because they don't accept a goal below zero.

## Not in this batch
- Goals whose amount already drifted. Piso can't tell a drifted amount from a starting amount typed in by hand. Jan can correct it with Edit goal.

## Tests
- `FinanceRepositoryTest`: both delete orders end on the starting amount, nothing can be taken out in between, and hand-set completed and reopened goals stay put until the target is crossed.
- `BackupRestoreTest`: a goal below zero survives a restore.
- `B6DialogsTest`: Edit goal shows such a goal as 0.

## Phone checks (once released)
- Make a test goal. Add ₱100, use ₱100, then delete the "add" in Activity: the goal shows ₱0 and a red line about ₱100. Delete the "take out": still ₱0, and the red line is gone.
- Mark a goal below its target completed, then rename it: it stays completed.
- Compare each real goal's saved amount with what you expect. If one is off from before, correct it with Edit goal.
