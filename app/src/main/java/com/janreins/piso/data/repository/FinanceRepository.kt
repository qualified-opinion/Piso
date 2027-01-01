package com.janreins.piso.data.repository

import androidx.room.withTransaction
import com.janreins.piso.data.local.AppDatabase
import com.janreins.piso.data.models.Account
import com.janreins.piso.data.models.BackupData
import com.janreins.piso.data.models.CARD_PAYMENT_CATEGORY
import com.janreins.piso.data.models.DEBT_FLOW_CHARGE
import com.janreins.piso.data.models.Budget
import com.janreins.piso.data.models.Categories
import com.janreins.piso.data.models.Debt
import com.janreins.piso.data.models.Goal
import com.janreins.piso.data.models.INVESTMENT_CATEGORY
import com.janreins.piso.data.models.Investment
import com.janreins.piso.data.models.RecurringRule
import com.janreins.piso.data.models.Transaction
import com.janreins.piso.data.models.UserCategory
import com.janreins.piso.data.models.UserSubcategory
import com.janreins.piso.data.models.amountOwed
import com.janreins.piso.data.models.isCardPurchase
import com.janreins.piso.data.models.isInvestmentBuy
import com.janreins.piso.data.models.isInvestmentSale
import com.janreins.piso.data.models.isOneSidedTransfer
import com.janreins.piso.data.models.isTargetReached
import com.janreins.piso.data.models.savedAmount
import com.janreins.piso.data.models.shownValue
import com.janreins.piso.data.models.withCompletionFrom
import com.janreins.piso.data.models.withValidRestore
import com.janreins.piso.util.CurrencyUtil
import com.janreins.piso.util.CurrencyUtil.roundCents
import com.janreins.piso.util.DateUtil
import com.janreins.piso.util.RecurringSchedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.max

/**
 * Single source of truth repository managing all financial operations and live account balances.
 */
class FinanceRepository(
    private val database: AppDatabase,
    private val backupSafety: BackupSafety? = null
) {

    private val accountDao = database.accountDao()
    private val transactionDao = database.transactionDao()
    private val budgetDao = database.budgetDao()
    private val goalDao = database.goalDao()
    private val debtDao = database.debtDao()
    private val investmentDao = database.investmentDao()
    private val categoryDao = database.categoryDao()
    private val recurringDao = database.recurringDao()

    // --- Flows ---
    val allAccounts: Flow<List<Account>> = accountDao.getAllAccounts()
    val allTransactions: Flow<List<Transaction>> = transactionDao.getAllTransactions()
    val allBudgets: Flow<List<Budget>> = budgetDao.getAllBudgets()
    val allGoals: Flow<List<Goal>> = goalDao.getAllGoals()
    val activeGoals: Flow<List<Goal>> = goalDao.getActiveGoals()
    val allDebts: Flow<List<Debt>> = debtDao.getAllDebts()
    val openDebts: Flow<List<Debt>> = debtDao.getOpenDebts()
    val allInvestments: Flow<List<Investment>> = investmentDao.getAllInvestments()
    val allCategories: Flow<List<UserCategory>> = categoryDao.getAllCategories()
    val allSubcategories: Flow<List<UserSubcategory>> = categoryDao.getAllSubcategories()
    val allRecurringRules: Flow<List<RecurringRule>> = recurringDao.getAllRules()

    fun getRecentTransactions(limit: Int = 6): Flow<List<Transaction>> =
        transactionDao.getRecentTransactions(limit)

    fun getBudgetsForMonth(monthKey: String): Flow<List<Budget>> =
        budgetDao.getBudgetsForMonth(monthKey)

    fun getCategoriesByKind(kind: String): Flow<List<UserCategory>> =
        categoryDao.getCategoriesByKind(kind)

    fun getSubcategoriesForParent(parentName: String, parentKind: String): Flow<List<UserSubcategory>> =
        categoryDao.getSubcategoriesForParent(parentName, parentKind)

    // --- Seeding Default Categories ---
    private val defaultCategories = Categories.EXPENSE.map {
        UserCategory(name = it, kind = "EXPENSE", isArchived = false)
    } + Categories.INCOME.map {
        UserCategory(name = it, kind = "INCOME", isArchived = false)
    }
    private val defaultSubcategories = listOf(
        UserSubcategory(parentCategoryName = "Food", name = "Groceries", parentKind = "EXPENSE"),
        UserSubcategory(parentCategoryName = "Food", name = "Dining out", parentKind = "EXPENSE"),
        UserSubcategory(parentCategoryName = "Food", name = "Coffee", parentKind = "EXPENSE")
    )

    suspend fun seedDefaultCategoriesIfEmpty() {
        val existing = categoryDao.getAllCategories().first()
        if (existing.isEmpty()) {
            categoryDao.insertCategories(defaultCategories)
            categoryDao.insertSubcategories(defaultSubcategories)
        }
    }

    private fun hasDefaultCategories(data: BackupData): Boolean =
        // Ignore generated IDs and row order, but preserve duplicate counts and all content.
        data.categories.groupingBy { it.copy(id = 0) }.eachCount() ==
            defaultCategories.groupingBy { it }.eachCount() &&
        data.subcategories.groupingBy { it.copy(id = 0) }.eachCount() ==
            defaultSubcategories.groupingBy { it }.eachCount()

    // --- User Category CRUD ---
    suspend fun insertCategory(category: UserCategory): Long =
        categoryDao.insertCategory(category)

    suspend fun updateCategoryName(category: UserCategory, newName: String) {
        val trimmedNewName = newName.trim()
        if (trimmedNewName.isEmpty() || trimmedNewName == category.name) return
        val kind = category.kind.uppercase()
        database.withTransaction {
            // A category name can exist for both kinds (e.g. "Other"), so only touch
            // subcategories, transactions and budgets of this category's own kind.
            categoryDao.updateCategory(category.copy(name = trimmedNewName))
            categoryDao.updateSubcategoriesParentName(category.name, trimmedNewName, kind)
            categoryDao.updateTransactionsCategoryNameForType(category.name, trimmedNewName, kind)
            // Schedules too, or their next entries would land under the old name
            recurringDao.renameCategory(category.name, trimmedNewName, kind)
            if (kind == "EXPENSE") {
                categoryDao.updateBudgetsCategoryName(category.name, trimmedNewName)
            }
        }
    }

    suspend fun setCategoryArchived(category: UserCategory, isArchived: Boolean) {
        categoryDao.updateCategory(category.copy(isArchived = isArchived))
    }

    suspend fun deleteCategory(category: UserCategory) {
        database.withTransaction {
            val kind = category.kind.uppercase()
            val count = categoryDao.countTransactionsForCategoryAndType(category.name, kind) +
                recurringDao.countRulesForCategory(category.name, kind)
            if (count > 0) {
                // If transactions or schedules use this category, archive it to keep them intact
                categoryDao.updateCategory(category.copy(isArchived = true))
            } else {
                categoryDao.deleteCategory(category)
                // Otherwise they'd reappear under a new category that reuses the name
                categoryDao.deleteSubcategoriesForParent(category.name, kind)
            }
        }
    }

    // --- User Subcategory CRUD ---
    suspend fun insertSubcategory(subcategory: UserSubcategory): Long =
        categoryDao.insertSubcategory(subcategory)

    suspend fun updateSubcategoryName(subcategory: UserSubcategory, newName: String) {
        val trimmedNewName = newName.trim()
        if (trimmedNewName.isEmpty() || trimmedNewName == subcategory.name) return
        database.withTransaction {
            categoryDao.updateSubcategory(subcategory.copy(name = trimmedNewName))
            categoryDao.updateTransactionsSubcategoryName(
                subcategory.parentCategoryName,
                subcategory.name,
                trimmedNewName,
                subcategory.parentKind.uppercase()
            )
            recurringDao.renameSubcategory(
                subcategory.parentCategoryName,
                subcategory.name,
                trimmedNewName,
                subcategory.parentKind.uppercase()
            )
        }
    }

    suspend fun setSubcategoryArchived(subcategory: UserSubcategory, isArchived: Boolean) {
        categoryDao.updateSubcategory(subcategory.copy(isArchived = isArchived))
    }

    suspend fun deleteSubcategory(subcategory: UserSubcategory) {
        database.withTransaction {
            val kind = subcategory.parentKind.uppercase()
            val count = categoryDao.countTransactionsForSubcategory(subcategory.parentCategoryName, subcategory.name, kind) +
                recurringDao.countRulesForSubcategory(subcategory.parentCategoryName, subcategory.name, kind)
            if (count > 0) {
                // Archive if a transaction or schedule uses it
                categoryDao.updateSubcategory(subcategory.copy(isArchived = true))
            } else {
                categoryDao.deleteSubcategory(subcategory)
            }
        }
    }

    // --- Accounts ---
    suspend fun insertAccount(account: Account): Long =
        accountDao.insertAccount(account.copy(balance = roundCents(account.balance)))

    /**
     * Updates an account's name, kind and notes. The balance is owned by the transaction logic,
     * so it is taken from the database rather than from the (possibly stale) caller copy. The
     * archived flag only changes through [setAccountArchived].
     */
    suspend fun updateAccount(account: Account) {
        database.withTransaction {
            val stored = accountDao.getAccountById(account.id) ?: return@withTransaction
            accountDao.updateAccount(account.copy(balance = stored.balance, isArchived = stored.isArchived))
        }
    }

    /**
     * Archives or unarchives an account. Nothing is deleted: the balance and its history stay,
     * and the balance still counts in net worth. Archived accounts are left out of the pickers.
     */
    suspend fun setAccountArchived(accountId: Long, archived: Boolean) {
        database.withTransaction {
            val stored = accountDao.getAccountById(accountId) ?: return@withTransaction
            accountDao.updateAccount(stored.copy(isArchived = archived))
            // Schedules can't keep recording into an account that is hidden from the pickers.
            if (archived) recurringDao.pauseRulesForAccount(accountId)
        }
    }

    /**
     * Sets an account to [newBalance] by recording an ADJUSTMENT for the difference, so the
     * balance matches the real wallet or bank without a made-up income or expense. Adjustments
     * stay out of income, spending and budgets. Returns false when nothing needed to change.
     */
    suspend fun adjustAccountBalance(
        accountId: Long,
        newBalance: Double,
        dateMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return database.withTransaction {
            val account = accountDao.getAccountById(accountId) ?: return@withTransaction false
            val target = roundCents(newBalance)
            val difference = roundCents(target - account.balance)
            if (difference == 0.0) return@withTransaction false
            val increase = difference > 0
            val tx = Transaction(
                dateMillis = dateMillis,
                type = "ADJUSTMENT",
                category = "Balance adjustment",
                subcategory = "",
                amount = abs(difference),
                note = "Balance set from ${CurrencyUtil.formatPeso(account.balance)} to ${CurrencyUtil.formatPeso(target)}",
                accountId = if (increase) null else accountId,
                transferToId = if (increase) accountId else null
            )
            applyTransactionBalance(tx)
            transactionDao.insertTransaction(tx)
            true
        }
    }

    suspend fun hasTransactionsForAccount(accountId: Long): Boolean =
        transactionDao.getTransactionCountForAccount(accountId) > 0

    suspend fun hasRecurringForAccount(accountId: Long): Boolean =
        recurringDao.countRulesForAccount(accountId) > 0

    suspend fun deleteAccount(account: Account): Boolean {
        return database.withTransaction {
            if (hasTransactionsForAccount(account.id) || hasRecurringForAccount(account.id)) {
                return@withTransaction false
            }
            accountDao.deleteAccount(account)
            goalDao.detachAccount(account.id)
            true
        }
    }

    // --- Transactions & Balance Logic ---
    //
    // Account balances, goal progress and debt balances are stored values kept in step with
    // the transactions table: every insert applies a transaction's effect, every delete reverts
    // it, and an edit reverts the stored version before applying the new one. All of it runs
    // inside a database transaction so a failure can't leave half an update behind.

    suspend fun addTransaction(tx: Transaction): Long {
        val normalized = tx.copy(amount = roundCents(tx.amount))
        return database.withTransaction {
            applyTransactionBalance(normalized)
            transactionDao.insertTransaction(normalized)
        }
    }

    suspend fun updateTransaction(oldTx: Transaction, newTx: Transaction) {
        database.withTransaction {
            // Revert what is actually stored, not the caller's copy, which may be stale.
            // If the row is gone (already deleted) there is nothing to update.
            val stored = transactionDao.getTransactionById(oldTx.id) ?: return@withTransaction
            revertTransactionBalance(stored)
            // Cap against the restored debt balance so the saved payment can be fully reverted.
            // A card purchase adds to what's owed, so it has nothing to cap against.
            val debt = newTx.debtId?.takeIf { !newTx.isCardPurchase }?.let { debtDao.getDebtById(it) }
            val amount = debt?.let { minOf(newTx.amount, it.amountOwed()) } ?: newTx.amount
            var normalized = newTx.copy(id = stored.id, amount = roundCents(amount))
            // A purchase left behind when its card was deleted is an expense with no account.
            // Editing it must not start charging a real account.
            if (stored.type == "EXPENSE" && stored.accountId == null) {
                normalized = normalized.copy(type = "EXPENSE", accountId = null, transferToId = null)
            }
            // A buy, sale or card payment left with only one account after that investment
            // or card was deleted must stay one-sided. Filling the missing side would move
            // the amount into or out of a different account.
            if (stored.isOneSidedTransfer) {
                normalized = normalized.copy(
                    type = "TRANSFER",
                    accountId = stored.accountId,
                    transferToId = stored.transferToId
                )
            }
            applyTransactionBalance(normalized)
            transactionDao.updateTransaction(normalized)
        }
    }

    /** Deletes [tx] and returns the stored row, or null if it was already gone. */
    suspend fun deleteTransaction(tx: Transaction): Transaction? {
        return database.withTransaction {
            // Re-read so a repeated delete (e.g. a double tap) can't revert the effect twice
            val stored = transactionDao.getTransactionById(tx.id) ?: return@withTransaction null
            revertTransactionBalance(stored)
            transactionDao.deleteTransaction(stored)
            stored
        }
    }

    /**
     * Puts back an entry deleted with [deleteTransaction] and applies its balance effects again,
     * so every affected account, goal, card and investment ends as it was before the delete.
     * Returns false, and restores nothing, if that id is already in use or a linked account,
     * goal, card or investment is gone. A missing schedule is cleared from the restored row.
     */
    suspend fun restoreDeletedTransaction(tx: Transaction): Boolean {
        return database.withTransaction {
            if (transactionDao.getTransactionById(tx.id) != null) return@withTransaction false
            if (tx.accountId != null && accountDao.getAccountById(tx.accountId) == null) {
                return@withTransaction false
            }
            if (tx.transferToId != null && accountDao.getAccountById(tx.transferToId) == null) {
                return@withTransaction false
            }
            if (tx.goalId != null && goalDao.getGoalById(tx.goalId) == null) return@withTransaction false
            if (tx.debtId != null && debtDao.getDebtById(tx.debtId) == null) return@withTransaction false
            if (tx.investmentId != null && investmentDao.getInvestmentById(tx.investmentId) == null) {
                return@withTransaction false
            }
            val restored = if (tx.recurringId != null && recurringDao.getRuleById(tx.recurringId) == null) {
                tx.copy(recurringId = null)
            } else {
                tx
            }
            applyTransactionBalance(restored)
            transactionDao.insertTransaction(restored)
            true
        }
    }

    private suspend fun adjustAccount(accountId: Long?, delta: Double) {
        if (accountId == null) return
        val acc = accountDao.getAccountById(accountId) ?: return
        accountDao.updateAccount(acc.copy(balance = roundCents(acc.balance + delta)))
    }

    private suspend fun applyTransactionBalance(tx: Transaction) = applyEffect(tx, sign = 1.0)

    private suspend fun revertTransactionBalance(tx: Transaction) = applyEffect(tx, sign = -1.0)

    /**
     * Applies (sign = 1) or reverts (sign = -1) a transaction's effect on accounts, goals and
     * debts.
     */
    private suspend fun applyEffect(tx: Transaction, sign: Double) {
        val amount = tx.amount
        when (tx.type) {
            "INCOME" -> adjustAccount(tx.accountId, sign * amount)
            "EXPENSE" -> adjustAccount(tx.accountId, -sign * amount)
            // An adjustment has one side only: money comes in from outside (transferToId) or
            // goes out to outside (accountId), so it moves the balance like a one-sided transfer.
            "TRANSFER", "ADJUSTMENT" -> {
                adjustAccount(tx.accountId, -sign * amount)
                adjustAccount(tx.transferToId, sign * amount)
            }
        }

        // A payment lowers what's owed; a card purchase raises it. The stored balance is not
        // floored: deleting a purchase after it was paid can go below zero, so deleting the
        // payment afterwards still lands on the right amount, in either order. What's shown as
        // owed (and what a new payment can take) never goes below zero.
        tx.debtId?.let { debtId ->
            val debt = debtDao.getDebtById(debtId) ?: return@let
            val lowersDebt = (sign > 0) != tx.isCardPurchase
            val remaining = if (lowersDebt) debt.remainingAmount - amount else debt.remainingAmount + amount
            debtDao.updateDebt(debt.copy(remainingAmount = roundCents(remaining)))
        }

        // A buy raises the investment's value; a sale lowers it, and the account moves the
        // other way. The stored value is not floored, for the same reason as a debt: deleting
        // the buy and the sale in either order has to put the value and the cash back.
        if (tx.isInvestmentBuy || tx.isInvestmentSale) {
            val inv = investmentDao.getInvestmentById(tx.investmentId!!)
            if (inv != null) {
                val direction = if (tx.isInvestmentBuy) 1.0 else -1.0
                val newValue = roundCents(inv.currentValue + sign * direction * amount)
                investmentDao.updateInvestment(inv.copy(currentValue = newValue))
            }
        }

        // Goal contribution ("IN") or withdrawal ("OUT")
        if (tx.goalId != null && (tx.goalFlow == "IN" || tx.goalFlow == "OUT")) {
            val goal = goalDao.getGoalById(tx.goalId)
            if (goal != null) {
                val direction = if (tx.goalFlow == "IN") 1.0 else -1.0
                // Not floored, for the same reason as a debt: deleting the money added and the
                // money taken out has to end on the right amount in either order.
                val newAmount = roundCents(goal.currentAmount + sign * direction * amount)
                goalDao.updateGoal(goal.copy(currentAmount = newAmount).withCompletionFrom(goal))
            }
        }
    }

    // --- Goals ---
    suspend fun insertGoal(goal: Goal): Long = goalDao.insertGoal(normalizeGoal(goal))

    /**
     * Saves a goal's name, target and account. [seenCurrent] is the saved amount the dialog
     * showed when it opened. If the user left that field as it was, a contribution that landed
     * while the dialog was open is kept. If they typed a new amount, that amount is saved.
     */
    suspend fun updateGoal(goal: Goal, seenCurrent: Double? = null) {
        database.withTransaction {
            val stored = goalDao.getGoalById(goal.id) ?: return@withTransaction
            val normalized = normalizeGoal(goal)
            val current = if (seenCurrent != null && roundCents(normalized.currentAmount) == roundCents(seenCurrent)) {
                stored.currentAmount
            } else {
                roundCents(max(0.0, normalized.currentAmount))
            }
            goalDao.updateGoal(normalized.copy(currentAmount = current).withCompletionFrom(stored))
        }
    }
    suspend fun setGoalCompleted(goalId: Long, done: Boolean) = goalDao.setGoalCompleted(goalId, done)

    suspend fun deleteGoal(goal: Goal) {
        database.withTransaction {
            // Past contributions stay in Activity (still marked as savings moves) but no longer
            // point at the deleted goal.
            transactionDao.detachGoal(goal.id)
            goalDao.deleteGoal(goal)
        }
    }

    private fun normalizeGoal(goal: Goal) = goal.copy(
        targetAmount = roundCents(goal.targetAmount),
        currentAmount = roundCents(goal.currentAmount)
    )

    /**
     * Records a contribution to a goal. A goal is an allocation of money, not a separate asset,
     * so a contribution never makes money disappear from net worth:
     *  - If the goal's savings are kept in a different account than [fromAccountId], the
     *    money moves between the two accounts (a transfer).
     *  - Otherwise (no linked account, the same account, or no source) the money stays where it
     *    is and is only set aside for the goal.
     *
     * [dateMillis] is when the contribution happened, so a late entry counts in the right month.
     *
     * Returns true when this contribution newly reaches the goal. Adding more after that
     * returns false, so the "goal reached" message isn't shown again.
     */
    suspend fun addMoneyToGoal(
        goalId: Long,
        amount: Double,
        fromAccountId: Long?,
        dateMillis: Long = System.currentTimeMillis()
    ): Boolean {
        return database.withTransaction {
            val goal = goalDao.getGoalById(goalId) ?: return@withTransaction false
            val source = fromAccountId?.takeIf { accountDao.getAccountById(it) != null }
            val goalAccount = goal.accountId?.takeIf { accountDao.getAccountById(it) != null }
            val destination = if (source != null && goalAccount != null && goalAccount != source) goalAccount else source

            val tx = Transaction(
                dateMillis = dateMillis,
                type = "TRANSFER",
                category = "Savings",
                subcategory = "",
                amount = roundCents(amount),
                note = "Added to ${goal.name}",
                accountId = source,
                transferToId = destination, // same as source when the money is only set aside
                goalId = goalId,
                goalFlow = "IN"
            )
            applyTransactionBalance(tx)
            transactionDao.insertTransaction(tx)
            val reachedNow = goalDao.getGoalById(goalId)?.isTargetReached == true
            // Adding more to a goal that was already finished is not a new "goal reached".
            reachedNow && !goal.isTargetReached
        }
    }

    /**
     * Takes money out of a goal, the reverse of [addMoneyToGoal]:
     *  - If the goal's savings are kept in a linked account and [toAccountId] is a different
     *    account, the money moves from the goal's account to [toAccountId] (a transfer).
     *  - Otherwise the money stays where it is and is only released from the goal.
     *
     * Never takes out more than is saved, so the transaction amount is exactly what the goal
     * lost and deleting it adds back exactly that. Returns the amount taken out.
     */
    suspend fun withdrawFromGoal(
        goalId: Long,
        amount: Double,
        toAccountId: Long?,
        dateMillis: Long = System.currentTimeMillis()
    ): Double {
        return database.withTransaction {
            val goal = goalDao.getGoalById(goalId) ?: return@withTransaction 0.0
            val applied = roundCents(minOf(amount, goal.savedAmount()))
            if (applied <= 0.0) return@withTransaction 0.0
            val goalAccount = goal.accountId?.takeIf { accountDao.getAccountById(it) != null }
            val destination = toAccountId?.takeIf { accountDao.getAccountById(it) != null }
            val moves = goalAccount != null && destination != null && goalAccount != destination
            val source = if (moves) goalAccount else goalAccount ?: destination

            val tx = Transaction(
                dateMillis = dateMillis,
                type = "TRANSFER",
                category = "Savings",
                subcategory = "",
                amount = applied,
                note = "Taken from ${goal.name}",
                accountId = source,
                transferToId = if (moves) destination else source, // same as source when only released
                goalId = goalId,
                goalFlow = "OUT"
            )
            applyTransactionBalance(tx)
            transactionDao.insertTransaction(tx)
            applied
        }
    }

    // --- Debts ---
    suspend fun insertDebt(debt: Debt): Long = debtDao.insertDebt(normalizeDebt(debt))

    /**
     * Saves a debt's name, kind, notes and original amount. [seenRemaining] is what the dialog
     * showed as still owed when it opened. If the user left that field as it was, a payment
     * that landed while the dialog was open is kept. If they typed a new remaining amount, that
     * amount is saved. Purchase tracking stays on while purchases for this debt still exist, so
     * a later payment is not counted as spending a second time.
     */
    suspend fun updateDebt(debt: Debt, seenRemaining: Double? = null) {
        database.withTransaction {
            val stored = debtDao.getDebtById(debt.id) ?: return@withTransaction
            val normalized = normalizeDebt(debt)
            val remaining = if (
                seenRemaining != null &&
                roundCents(normalized.remainingAmount) == roundCents(seenRemaining)
            ) {
                stored.remainingAmount
            } else {
                roundCents(max(0.0, normalized.remainingAmount))
            }
            val charges = transactionDao.countForDebtFlow(stored.id, DEBT_FLOW_CHARGE)
            val tracks = normalized.tracksPurchases ||
                (stored.tracksPurchases && !normalized.tracksPurchases && charges > 0)
            debtDao.updateDebt(normalized.copy(remainingAmount = remaining, tracksPurchases = tracks))
        }
    }

    suspend fun deleteDebt(debt: Debt) {
        database.withTransaction {
            // Payments stay as ordinary "Debt" expenses; detaching them stops a later debt that
            // reuses this id (possible after a backup restore) from being changed by them.
            transactionDao.detachDebt(debt.id)
            debtDao.deleteDebt(debt)
        }
    }

    private fun normalizeDebt(debt: Debt) = debt.copy(
        originalAmount = roundCents(debt.originalAmount),
        remainingAmount = roundCents(debt.remainingAmount)
    )

    /**
     * Records a payment of [amount] on a debt. [dateMillis] is when it was paid, so a late entry
     * counts in the right month. With no [fromAccountId] only the debt goes down and no
     * transaction is saved, so the date isn't used.
     */
    suspend fun recordDebtPayment(
        debtId: Long,
        amount: Double,
        fromAccountId: Long?,
        dateMillis: Long = System.currentTimeMillis()
    ) {
        database.withTransaction {
            val debt = debtDao.getDebtById(debtId) ?: return@withTransaction
            // Never record more than is owed, so the transaction amount is exactly what the
            // payment took off the debt and deleting it adds back exactly that.
            val applied = roundCents(minOf(amount, debt.amountOwed()))
            if (applied <= 0.0) return@withTransaction
            if (fromAccountId == null) {
                debtDao.updateDebt(debt.copy(remainingAmount = roundCents(debt.remainingAmount - applied)))
                return@withTransaction
            }
            // Purchases already counted as spending stay the spending, even if tracking was
            // switched off afterwards. The payment then only moves money.
            val purchasesRecorded = debt.tracksPurchases ||
                transactionDao.countForDebtFlow(debt.id, DEBT_FLOW_CHARGE) > 0
            val tx = Transaction(
                dateMillis = dateMillis,
                type = if (purchasesRecorded) "TRANSFER" else "EXPENSE",
                category = if (purchasesRecorded) CARD_PAYMENT_CATEGORY else "Debt",
                subcategory = "",
                amount = applied,
                note = "Payment for ${debt.name}",
                accountId = fromAccountId,
                debtId = debtId
            )
            applyTransactionBalance(tx)
            transactionDao.insertTransaction(tx)
        }
    }

    /**
     * Records a purchase of [amount] made on credit card [debtId]. It counts as spending in
     * [category] on [dateMillis] and adds to what's owed on the card; no account changes
     * until the card is paid. Returns false if the card is gone or doesn't track purchases.
     */
    suspend fun recordCardPurchase(
        debtId: Long,
        amount: Double,
        category: String,
        subcategory: String = "",
        note: String = "",
        dateMillis: Long = System.currentTimeMillis()
    ): Boolean = database.withTransaction {
        val debt = debtDao.getDebtById(debtId)
        val rounded = roundCents(amount)
        if (debt == null || !debt.tracksPurchases || rounded <= 0.0) return@withTransaction false
        val tx = Transaction(
            dateMillis = dateMillis,
            type = "EXPENSE",
            category = category.trim().ifBlank { "Other" },
            subcategory = subcategory.trim(),
            amount = rounded,
            note = note.trim(),
            accountId = null,
            debtId = debtId,
            debtFlow = DEBT_FLOW_CHARGE
        )
        applyTransactionBalance(tx)
        transactionDao.insertTransaction(tx)
        true
    }

    // --- Budgets ---
    suspend fun insertBudget(budget: Budget): Long =
        budgetDao.insertBudget(budget.copy(limitAmount = roundCents(budget.limitAmount)))
    suspend fun updateBudget(budget: Budget) =
        budgetDao.updateBudget(budget.copy(limitAmount = roundCents(budget.limitAmount)))

    /**
     * Copies [fromMonthKey]'s budgets into [toMonthKey] for categories that have no budget there
     * yet. Runs in one database transaction, so a repeated tap can't create duplicates.
     * Returns the number of budgets copied.
     */
    suspend fun copyBudgets(fromMonthKey: String, toMonthKey: String): Int {
        return database.withTransaction {
            val all = budgetDao.getAllBudgets().first()
            val alreadySet = all.filter { it.monthKey == toMonthKey }.map { it.category }.toSet()
            val toCopy = all.filter { it.monthKey == fromMonthKey && it.category !in alreadySet }
            toCopy.forEach { budgetDao.insertBudget(it.copy(id = 0, monthKey = toMonthKey)) }
            toCopy.size
        }
    }
    suspend fun deleteBudget(budget: Budget) = budgetDao.deleteBudget(budget)

    // --- Investments ---
    suspend fun insertInvestment(investment: Investment): Long =
        investmentDao.insertInvestment(investment.copy(currentValue = roundCents(investment.currentValue)))

    /**
     * Saves a name, kind and value. If the form still shows the clamped value (never below zero)
     * the stored value is kept, so a name edit can't wipe a balance that is temporarily below
     * zero while a buy and a sale are deleted out of order.
     */
    suspend fun updateInvestment(investment: Investment) {
        database.withTransaction {
            val stored = investmentDao.getInvestmentById(investment.id)
            val submitted = roundCents(investment.currentValue)
            val value = if (
                stored != null &&
                submitted == roundCents(stored.shownValue()) &&
                stored.currentValue != submitted
            ) {
                stored.currentValue
            } else {
                submitted
            }
            investmentDao.updateInvestment(investment.copy(currentValue = value))
        }
    }
    suspend fun deleteInvestment(investment: Investment) {
        database.withTransaction {
            // Buys and sales stay as transfers; detaching them stops a later investment that
            // reuses this id (possible after a backup restore) from being changed by them.
            transactionDao.detachInvestment(investment.id)
            investmentDao.deleteInvestment(investment)
        }
    }

    /**
     * Adds a new investment bought with money from [fromAccountId]: the account goes down by
     * its value and a buy is recorded on [dateMillis], so net worth doesn't change.
     */
    suspend fun insertInvestmentFromAccount(
        investment: Investment,
        fromAccountId: Long,
        dateMillis: Long = System.currentTimeMillis()
    ): Long = database.withTransaction {
        val cost = roundCents(investment.currentValue)
        val id = investmentDao.insertInvestment(investment.copy(currentValue = 0.0))
        if (cost > 0.0) recordInvestmentMove(id, investment.name, cost, fromAccountId, buy = true, dateMillis = dateMillis)
        id
    }

    /**
     * Buys more of an investment with [amount] from [fromAccountId]. Its value and the
     * account move by the same amount, so this is never spending. False if nothing was saved.
     */
    suspend fun buyInvestment(
        investmentId: Long,
        amount: Double,
        fromAccountId: Long,
        dateMillis: Long = System.currentTimeMillis(),
        note: String = ""
    ): Boolean = database.withTransaction {
        val inv = investmentDao.getInvestmentById(investmentId) ?: return@withTransaction false
        val rounded = roundCents(amount)
        if (rounded <= 0.0 || accountDao.getAccountById(fromAccountId) == null) return@withTransaction false
        recordInvestmentMove(investmentId, inv.name, rounded, fromAccountId, buy = true, dateMillis = dateMillis, note = note)
        true
    }

    /**
     * Sells [amount] of an investment into [toAccountId]. It can't be more than the current
     * value (update the value first if it has grown), so deleting the sale restores it exactly.
     * This is never income. False if nothing was saved.
     */
    suspend fun sellInvestment(
        investmentId: Long,
        amount: Double,
        toAccountId: Long,
        dateMillis: Long = System.currentTimeMillis(),
        note: String = ""
    ): Boolean = database.withTransaction {
        val inv = investmentDao.getInvestmentById(investmentId) ?: return@withTransaction false
        val rounded = roundCents(amount)
        if (rounded <= 0.0 || rounded > inv.shownValue() || accountDao.getAccountById(toAccountId) == null) {
            return@withTransaction false
        }
        recordInvestmentMove(investmentId, inv.name, rounded, toAccountId, buy = false, dateMillis = dateMillis, note = note)
        true
    }

    private suspend fun recordInvestmentMove(
        investmentId: Long,
        name: String,
        amount: Double,
        accountId: Long,
        buy: Boolean,
        dateMillis: Long,
        note: String = ""
    ) {
        val tx = Transaction(
            dateMillis = dateMillis,
            type = "TRANSFER",
            category = INVESTMENT_CATEGORY,
            amount = amount,
            note = note.trim().ifBlank { if (buy) "Bought $name" else "Sold $name" },
            accountId = if (buy) accountId else null,
            transferToId = if (buy) null else accountId,
            investmentId = investmentId
        )
        applyTransactionBalance(tx)
        transactionDao.insertTransaction(tx)
    }

    // --- Recurring schedules ---
    //
    // A schedule's nextDueDay is the oldest date not yet handled. Recording or skipping a date
    // and moving nextDueDay past it happen in one database transaction, so a date is never
    // recorded twice, even if the app is closed halfway.

    private fun normalizeRule(rule: RecurringRule) = rule.copy(
        category = rule.category.trim(),
        subcategory = rule.subcategory.trim(),
        note = rule.note.trim(),
        amount = roundCents(rule.amount),
        intervalCount = rule.intervalCount.coerceAtLeast(1),
        anchorDay = LocalDate.ofEpochDay(rule.startDay).dayOfMonth,
        endDay = rule.endDay?.takeIf { it >= rule.startDay }
    )

    /** Adds a schedule. Its first date is its start date, which may be in the past. */
    suspend fun insertRecurringRule(rule: RecurringRule): Long {
        val normalized = normalizeRule(rule)
        return recurringDao.insertRule(normalized.copy(nextDueDay = normalized.startDay, isPaused = false))
    }

    /**
     * Saves changes to a schedule. They apply to future dates only: dates already recorded or
     * skipped are not repeated. If nothing has been handled yet, the schedule starts over from
     * its (new) start date.
     */
    suspend fun updateRecurringRule(rule: RecurringRule) {
        database.withTransaction {
            val stored = recurringDao.getRuleById(rule.id) ?: return@withTransaction
            val updated = normalizeRule(rule)
            val scheduleChanged = updated.startDay != stored.startDay ||
                updated.frequency != stored.frequency ||
                updated.intervalCount != stored.intervalCount
            val nextDue = when {
                !scheduleChanged -> stored.nextDueDay
                stored.nextDueDay == stored.startDay -> updated.startDay
                else -> RecurringSchedule.firstDateOnOrAfter(
                    start = LocalDate.ofEpochDay(updated.startDay),
                    notBefore = LocalDate.ofEpochDay(stored.nextDueDay),
                    frequency = updated.frequency,
                    intervalCount = updated.intervalCount,
                    anchorDay = updated.anchorDay
                ).toEpochDay()
            }
            recurringDao.updateRule(updated.copy(nextDueDay = nextDue, isPaused = stored.isPaused))
        }
    }

    /**
     * Pauses or resumes a schedule. Dates that passed while it was paused are not caught up:
     * on resume the next date is the first one from [today] on. A schedule whose account is
     * archived can't be resumed until the account is unarchived. Returns false if nothing changed.
     */
    suspend fun setRecurringPaused(
        ruleId: Long,
        paused: Boolean,
        today: Long = DateUtil.todayEpochDay()
    ): Boolean {
        return database.withTransaction {
            val stored = recurringDao.getRuleById(ruleId) ?: return@withTransaction false
            if (stored.isPaused == paused) return@withTransaction false
            if (paused) {
                recurringDao.updateRule(stored.copy(isPaused = true))
                return@withTransaction true
            }
            val account = stored.accountId?.let { accountDao.getAccountById(it) }
            if (stored.accountId != null && (account == null || account.isArchived)) {
                return@withTransaction false
            }
            val nextDue = RecurringSchedule.firstDateOnOrAfter(
                start = LocalDate.ofEpochDay(stored.nextDueDay),
                notBefore = LocalDate.ofEpochDay(today),
                frequency = stored.frequency,
                intervalCount = stored.intervalCount,
                anchorDay = stored.anchorDay
            ).toEpochDay()
            recurringDao.updateRule(stored.copy(isPaused = false, nextDueDay = nextDue))
            true
        }
    }

    /** Deletes a schedule. Entries it already recorded stay as ordinary transactions. */
    suspend fun deleteRecurringRule(rule: RecurringRule) {
        database.withTransaction {
            transactionDao.detachRecurring(rule.id)
            recurringDao.deleteRule(rule)
        }
    }

    /**
     * Records the latest due dates for the schedules that don't ask first, each on its own date,
     * up to and including [today]. At most [RecurringSchedule.MAX_CATCH_UP] dates are recorded
     * per schedule; older missed dates are skipped and counted in the result. A schedule whose
     * account was archived or deleted is paused instead.
     */
    suspend fun postDueRecurring(today: Long = DateUtil.todayEpochDay()): RecurringCatchUp {
        val todayDate = try {
            LocalDate.ofEpochDay(today)
        } catch (_: Exception) {
            return RecurringCatchUp()
        }
        return database.withTransaction {
            var made = 0
            var skipped = 0
            var postedSchedules = 0
            val skippedNames = mutableListOf<String>()
            for (rule in recurringDao.getDueRules(today)) {
                if (rule.askFirst || rule.hasEnded) continue
                val account = rule.accountId?.let { accountDao.getAccountById(it) }
                if (rule.accountId != null && (account == null || account.isArchived)) {
                    recurringDao.updateRule(rule.copy(isPaused = true))
                    continue
                }
                val dates = RecurringSchedule.recentDueDates(rule, todayDate)
                if (dates.isEmpty()) continue
                val skippedHere = RecurringSchedule.skippedDueCount(rule, dates)
                dates.forEach { day -> recordRecurringEntry(rule, day.toEpochDay(), rule.amount) }
                val nextDue = RecurringSchedule.nextDueAfterCatchUp(rule, dates.last(), todayDate)
                recurringDao.updateRule(rule.copy(nextDueDay = nextDue))
                made += dates.size
                postedSchedules++
                if (skippedHere > 0) {
                    skipped += skippedHere
                    skippedNames += rule.note.ifBlank { rule.category }
                }
            }
            RecurringCatchUp(made, skipped, skippedNames, postedSchedules)
        }
    }

    /**
     * Records the oldest waiting date of an ask-first schedule, with [amount] (Jan may change it,
     * for example for an electricity bill). [dueDay] must be the date shown, so a repeated tap
     * can't record the next date by mistake. Returns false if it wasn't recorded.
     */
    suspend fun recordDueRecurring(
        ruleId: Long,
        dueDay: Long,
        amount: Double,
        today: Long = DateUtil.todayEpochDay()
    ): Boolean = handleDueRecurring(ruleId, dueDay, today) { rule ->
        recordRecurringEntry(rule, dueDay, amount)
    }

    /** Skips the oldest waiting date of a schedule without recording anything. */
    suspend fun skipDueRecurring(
        ruleId: Long,
        dueDay: Long,
        today: Long = DateUtil.todayEpochDay()
    ): Boolean = handleDueRecurring(ruleId, dueDay, today) {}

    private suspend fun handleDueRecurring(
        ruleId: Long,
        dueDay: Long,
        today: Long,
        action: suspend (RecurringRule) -> Unit
    ): Boolean {
        return database.withTransaction {
            val rule = recurringDao.getRuleById(ruleId) ?: return@withTransaction false
            if (rule.isPaused || rule.hasEnded || rule.nextDueDay != dueDay || dueDay > today) {
                return@withTransaction false
            }
            action(rule)
            val nextDue = RecurringSchedule.nextDate(rule, LocalDate.ofEpochDay(dueDay)).toEpochDay()
            recurringDao.updateRule(rule.copy(nextDueDay = nextDue))
            true
        }
    }

    private suspend fun recordRecurringEntry(rule: RecurringRule, day: Long, amount: Double) {
        val tx = Transaction(
            dateMillis = DateUtil.epochDayToMillis(day),
            type = rule.type,
            category = rule.category,
            subcategory = rule.subcategory,
            amount = roundCents(amount),
            note = rule.note,
            accountId = rule.accountId,
            recurringId = rule.id
        )
        applyTransactionBalance(tx)
        transactionDao.insertTransaction(tx)
    }

    // --- Backup & Restore & Clear ---
    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        database.withTransaction { readBackupData().toJsonString() }
    }

    private suspend fun readBackupData() = BackupData(
        accounts = accountDao.getAllAccounts().first(),
        transactions = transactionDao.getAllTransactions().first(),
        budgets = budgetDao.getAllBudgets().first(),
        goals = goalDao.getAllGoals().first(),
        debts = debtDao.getAllDebts().first(),
        investments = investmentDao.getAllInvestments().first(),
        categories = categoryDao.getAllCategories().first(),
        subcategories = categoryDao.getAllSubcategories().first(),
        recurringRules = recurringDao.getAllRules().first()
    )

    suspend fun importBackupJson(jsonString: String): Boolean = withContext(Dispatchers.IO) {
        val data = try {
            BackupData.parseBackupJson(jsonString)
        } catch (_: Exception) {
            return@withContext false
        }
        importBackup(data)
    }

    suspend fun importBackup(data: BackupData): Boolean = restoreBackup { data }

    suspend fun hasUndoRestore(): Boolean = withContext(Dispatchers.IO) {
        backupSafety?.latestBackup() != null
    }

    suspend fun undoRestoreInfo(): UndoRestoreInfo? = withContext(Dispatchers.IO) {
        try {
            backupSafety?.latestBackup()?.let { file ->
                BackupData.fromJsonString(file.readText(Charsets.UTF_8))?.let {
                    UndoRestoreInfo(file.name, it.summary)
                }
            }
        } catch (_: IOException) {
            null // A concurrent reset may have removed the copy while Settings was reading it.
        }
    }

    suspend fun undoRestore(expectedFileName: String): Boolean = withContext(Dispatchers.IO) {
        val safety = backupSafety ?: return@withContext false
        var consumed: File? = null
        val success = try {
            database.withTransaction {
                val file = safety.latestBackup() ?: return@withTransaction false
                if (file.name != expectedFileName) return@withTransaction false
                val data = BackupData.fromJsonString(file.readText(Charsets.UTF_8)) ?: return@withTransaction false
                consumed = file
                // A kill before commit leaves undo hidden, but the DB rolls back without data loss.
                safety.markConsumed(file)
                replaceBackupData(data)
                true
            }
        } catch (failure: Throwable) {
            // A rolled-back undo keeps its complete copy available for another attempt.
            consumed?.let {
                try {
                    safety.cancelConsumption(it)
                } catch (cleanupFailure: Exception) {
                    failure.addSuppressed(cleanupFailure)
                }
            }
            throw failure
        }
        if (success) consumed?.let { safety.deleteConsumed(it) }
        success
    }

    private suspend fun restoreBackup(load: () -> BackupData?): Boolean = withContext(Dispatchers.IO) {
        // Fail closed if this repository has not been configured with app-private storage.
        val safety = checkNotNull(backupSafety) { "Safety backup storage is required for restore" }
        var saved: File? = null
        val success = try {
            database.withTransaction {
                val data = load() ?: return@withTransaction false
                // Keep the snapshot and replacement in the same transaction so writes cannot
                // intervene. A filesystem failure happens before any DELETE or INSERT.
                saved = safety.save(readBackupData().toJsonString())
                replaceBackupData(data)
                true
            }
        } catch (failure: Throwable) {
            // The DB rolled back; do not make a failed attempt the latest undo target.
            saved?.delete()
            throw failure
        }
        if (success) safety.prune()
        success
    }

    private suspend fun replaceBackupData(data: BackupData) {
        val clean = data.withValidRestore()
        accountDao.clearAccounts()
        transactionDao.clearTransactions()
        budgetDao.clearBudgets()
        goalDao.clearGoals()
        debtDao.clearDebts()
        investmentDao.clearInvestments()
        // A backup from before schedules has none; the old ones would point at the wrong accounts.
        recurringDao.clearRules()

        accountDao.insertAccounts(clean.accounts)
        transactionDao.insertTransactions(clean.transactions)
        budgetDao.insertBudgets(clean.budgets)
        goalDao.insertGoals(clean.goals)
        debtDao.insertDebts(clean.debts)
        investmentDao.insertInvestments(clean.investments)
        recurringDao.insertRules(clean.recurringRules)

        if (clean.hasCategoryData) {
            categoryDao.clearCategories()
            categoryDao.clearSubcategories()
            categoryDao.insertCategories(clean.categories)
            categoryDao.insertSubcategories(clean.subcategories)
        } else {
            seedDefaultCategoriesIfEmpty()
        }
    }

    suspend fun clearAllData(keepUndo: Boolean = true): Unit = withContext(Dispatchers.IO) {
        val safety = if (keepUndo) checkNotNull(backupSafety) { "Safety backup storage is required for clear" }
            else backupSafety
        var saved: File? = null
        try {
            database.withTransaction {
                if (keepUndo) {
                    val data = readBackupData()
                    val empty = listOf(data.accounts, data.transactions, data.budgets, data.goals,
                        data.debts, data.investments, data.recurringRules).all { it.isEmpty() } &&
                        hasDefaultCategories(data)
                    if (!empty) saved = safety!!.save(data.toJsonString(), beforeClear = true)
                }
                clearTables()
            }
        } catch (failure: Throwable) {
            saved?.delete()
            throw failure
        }
        // Only discard older copies after the clear commits.
        if (saved != null) safety!!.deleteAllBestEffort(except = saved)
    }

    private suspend fun clearTables() {
        accountDao.clearAccounts()
        transactionDao.clearTransactions()
        budgetDao.clearBudgets()
        goalDao.clearGoals()
        debtDao.clearDebts()
        investmentDao.clearInvestments()
        recurringDao.clearRules()
        // Reset categories to defaults
        categoryDao.clearCategories()
        categoryDao.clearSubcategories()
        seedDefaultCategoriesIfEmpty()
    }
}

/** Result of [FinanceRepository.postDueRecurring]: entries made, and dates skipped by the catch-up cap. */
data class RecurringCatchUp(
    val made: Int = 0,
    val skipped: Int = 0,
    val skippedScheduleNames: List<String> = emptyList(),
    val postedScheduleCount: Int = 0
) {
    fun message(): String? {
        if (made == 0 && skipped == 0) return null
        if (skipped > 0) {
            val added = if (made == 1) "Added 1 entry" else "Added $made entries"
            val skippedText = if (skipped == 1) "1 older date was skipped" else "$skipped older dates were skipped"
            // Name the schedule only when it is the only one that posted, so a total from
            // several schedules is not attributed to the one that hit the cap.
            val forSchedule = if (postedScheduleCount == 1) {
                skippedScheduleNames.singleOrNull()?.let { " for $it" }.orEmpty()
            } else {
                ""
            }
            return "$added$forSchedule; $skippedText"
        }
        return if (made == 1) "1 recurring entry added" else "$made recurring entries added"
    }
}
