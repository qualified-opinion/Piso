# Batch 22: find amounts, name every move (U19, U20)

Two small things made it harder to find or recognise an entry. Both were found in the December review. This batch has no database change, and no amount is worked out differently.

- **Repo:** `qualified-opinion/Piso`
- **Branch:** `fix/piso-b22-find-and-name`, from `main` at `c5e32bc` (PR #27).

## What the review found
1. **Amounts couldn't be searched the way they're shown (U19).** Piso shows ₱30,000.00, but only "30000" found it. "30,000", "₱30,000" and "30000.00" found nothing.
2. **Home's Recent activity was vague (U20).** Every goal move read "Savings", even money taken out. Card payments, investment buys and sales, and transfers between accounts all read "Transfer". Activity already named them properly.

## Scope
- **U19:** the peso sign, commas and spaces are ignored when the search is only a number, and ".00" is found once a decimal point is typed.
- **U20:** Home and Activity share one function for the name (`entryTitle`), so they can't differ again.

## Tests
- `ActivitySearchTest`: the same amount typed five ways, and a search with words and a number.
- `EntryTitleTest`: the name of every kind of entry.

## Phone checks (once released)
- In Activity, search an amount with a comma, such as 1,500. It's found.
- Pay a card or move money between accounts, then open Home. Recent activity says "Card payment" or "Wallet → Bank", the same as Activity.
