package com.janreins.piso.data.models

import com.janreins.piso.util.CurrencyUtil
import org.json.JSONArray
import org.json.JSONObject

/**
 * Helper to export and import all Piso room data to/from JSON for private backup and restore.
 */
data class BackupData(
    val accounts: List<Account>,
    val transactions: List<Transaction>,
    val budgets: List<Budget>,
    val goals: List<Goal>,
    val debts: List<Debt>,
    val investments: List<Investment>,
    val categories: List<UserCategory> = emptyList(),
    val subcategories: List<UserSubcategory> = emptyList(),
    // Backups from before recurring schedules have none.
    val recurringRules: List<RecurringRule> = emptyList(),
    val version: Int = CURRENT_VERSION,
    val exportedAt: Long? = System.currentTimeMillis(),
    // Older backups may omit category data; preserve local categories in that case.
    val hasCategoryData: Boolean = true
) {
    fun toJsonString(): String {
        val root = JSONObject()
        root.put("version", CURRENT_VERSION)
        root.put("appName", "Piso")
        root.put("exportedAt", exportedAt)

        val accArr = JSONArray()
        accounts.forEach { acc ->
            val obj = JSONObject()
            obj.put("id", acc.id)
            obj.put("name", acc.name)
            obj.put("kind", acc.kind)
            obj.put("balance", acc.balance)
            obj.put("notes", acc.notes)
            obj.put("isArchived", acc.isArchived)
            accArr.put(obj)
        }
        root.put("accounts", accArr)

        val txArr = JSONArray()
        transactions.forEach { tx ->
            val obj = JSONObject()
            obj.put("id", tx.id)
            obj.put("dateMillis", tx.dateMillis)
            obj.put("type", tx.type)
            obj.put("category", tx.category)
            obj.put("subcategory", tx.subcategory)
            obj.put("amount", tx.amount)
            obj.put("note", tx.note)
            if (tx.accountId != null) obj.put("accountId", tx.accountId)
            if (tx.transferToId != null) obj.put("transferToId", tx.transferToId)
            if (tx.goalId != null) obj.put("goalId", tx.goalId)
            if (tx.goalFlow != null) obj.put("goalFlow", tx.goalFlow)
            if (tx.debtId != null) obj.put("debtId", tx.debtId)
            if (tx.recurringId != null) obj.put("recurringId", tx.recurringId)
            if (tx.debtFlow != null) obj.put("debtFlow", tx.debtFlow)
            if (tx.investmentId != null) obj.put("investmentId", tx.investmentId)
            txArr.put(obj)
        }
        root.put("transactions", txArr)

        val bgtArr = JSONArray()
        budgets.forEach { bgt ->
            val obj = JSONObject()
            obj.put("id", bgt.id)
            obj.put("category", bgt.category)
            obj.put("limitAmount", bgt.limitAmount)
            obj.put("monthKey", bgt.monthKey)
            bgtArr.put(obj)
        }
        root.put("budgets", bgtArr)

        val goalArr = JSONArray()
        goals.forEach { g ->
            val obj = JSONObject()
            obj.put("id", g.id)
            obj.put("name", g.name)
            obj.put("targetAmount", g.targetAmount)
            obj.put("currentAmount", g.currentAmount)
            obj.put("isCompleted", g.isCompleted)
            if (g.deadlineMillis != null) obj.put("deadlineMillis", g.deadlineMillis)
            if (g.accountId != null) obj.put("accountId", g.accountId)
            goalArr.put(obj)
        }
        root.put("goals", goalArr)

        val debtArr = JSONArray()
        debts.forEach { d ->
            val obj = JSONObject()
            obj.put("id", d.id)
            obj.put("name", d.name)
            obj.put("kind", d.kind)
            obj.put("originalAmount", d.originalAmount)
            obj.put("remainingAmount", d.remainingAmount)
            obj.put("notes", d.notes)
            if (d.dueMillis != null) obj.put("dueMillis", d.dueMillis)
            obj.put("tracksPurchases", d.tracksPurchases)
            debtArr.put(obj)
        }
        root.put("debts", debtArr)

        val invArr = JSONArray()
        investments.forEach { inv ->
            val obj = JSONObject()
            obj.put("id", inv.id)
            obj.put("name", inv.name)
            obj.put("kind", inv.kind)
            obj.put("currentValue", inv.currentValue)
            obj.put("notes", inv.notes)
            if (inv.quantity != null) obj.put("quantity", inv.quantity)
            obj.put("lastUpdatedMillis", inv.lastUpdatedMillis)
            invArr.put(obj)
        }
        root.put("investments", invArr)

        val catArr = JSONArray()
        categories.forEach { cat ->
            val obj = JSONObject()
            obj.put("id", cat.id)
            obj.put("name", cat.name)
            obj.put("kind", cat.kind)
            obj.put("isArchived", cat.isArchived)
            catArr.put(obj)
        }
        root.put("categories", catArr)

        val subcatArr = JSONArray()
        subcategories.forEach { sub ->
            val obj = JSONObject()
            obj.put("id", sub.id)
            obj.put("parentCategoryName", sub.parentCategoryName)
            obj.put("name", sub.name)
            obj.put("isArchived", sub.isArchived)
            obj.put("parentKind", sub.parentKind)
            subcatArr.put(obj)
        }
        root.put("subcategories", subcatArr)

        val ruleArr = JSONArray()
        recurringRules.forEach { rule ->
            val obj = JSONObject()
            obj.put("id", rule.id)
            obj.put("type", rule.type)
            obj.put("category", rule.category)
            obj.put("subcategory", rule.subcategory)
            obj.put("amount", rule.amount)
            obj.put("note", rule.note)
            if (rule.accountId != null) obj.put("accountId", rule.accountId)
            obj.put("frequency", rule.frequency)
            obj.put("intervalCount", rule.intervalCount)
            obj.put("anchorDay", rule.anchorDay)
            obj.put("startDay", rule.startDay)
            if (rule.endDay != null) obj.put("endDay", rule.endDay)
            obj.put("nextDueDay", rule.nextDueDay)
            obj.put("isPaused", rule.isPaused)
            obj.put("askFirst", rule.askFirst)
            ruleArr.put(obj)
        }
        root.put("recurringRules", ruleArr)

        return root.toString(2)
    }

    val summary: BackupSummary
        get() = BackupSummary(version, exportedAt, accounts.size, transactions.size, budgets.size,
            goals.size, debts.size, investments.size)

    companion object {
        const val CURRENT_VERSION = 3
        const val MAX_INTERVAL_COUNT = 366
        private val SUPPORTED_VERSIONS = setOf(1, 2, CURRENT_VERSION)
        private val CORE_ARRAY_KEYS = listOf(
            "accounts", "transactions", "budgets", "goals", "debts", "investments"
        )

        fun fromJsonString(jsonStr: String): BackupData? {
            return try {
                parseBackupJson(jsonStr)
            } catch (_: Exception) {
                null
            }
        }

        /**
         * Reads a Piso backup, or throws [IllegalArgumentException] with a message Jan can read
         * when the file is a backup but has a date or type Piso can't use.
         */
        fun parseBackupJson(jsonStr: String): BackupData {
            return try {
                val root = JSONObject(jsonStr)

                val versionValue = root.opt("version")
                if (versionValue !is Number || versionValue.toDouble() != versionValue.toInt().toDouble() ||
                    versionValue.toInt() !in SUPPORTED_VERSIONS) {
                    throw malformedBackup()
                }
                if (root.has("appName") && root.optString("appName") != "Piso") throw malformedBackup()
                if (CORE_ARRAY_KEYS.any { root.optJSONArray(it) == null }) {
                    throw malformedBackup()
                }
                if (listOf("categories", "subcategories", "recurringRules").any {
                        root.has(it) && root.optJSONArray(it) == null
                    }) {
                    throw malformedBackup()
                }
                val exportedAt = if (root.has("exportedAt") && !root.isNull("exportedAt")) {
                    root.getLong("exportedAt")
                } else null

                val accounts = mutableListOf<Account>()
                val accArr = root.getJSONArray("accounts")
                for (i in 0 until accArr.length()) {
                    val obj = accArr.getJSONObject(i)
                    accounts.add(
                        Account(
                            id = obj.optLong("id", 0L),
                            name = obj.getString("name"),
                            kind = obj.optString("kind", "Cash"),
                            balance = obj.optDouble("balance", 0.0),
                            notes = obj.optString("notes", ""),
                            // Backups from before account archiving have no flag: not archived.
                            isArchived = obj.optBoolean("isArchived", false)
                        )
                    )
                }

                val transactions = mutableListOf<Transaction>()
                val txArr = root.getJSONArray("transactions")
                for (i in 0 until txArr.length()) {
                    val obj = txArr.getJSONObject(i)
                    val type = obj.getString("type")
                    if (type !in TRANSACTION_TYPES) {
                        throw IllegalArgumentException(
                            "Can't restore this backup: an entry has a type Piso doesn't know."
                        )
                    }
                    val dateMillis = obj.optLong("dateMillis", System.currentTimeMillis())
                    if (!isUsableDateMillis(dateMillis)) {
                        throw IllegalArgumentException(
                            "Can't restore this backup: an entry has a date Piso can't use."
                        )
                    }
                    transactions.add(
                        Transaction(
                            id = obj.optLong("id", 0L),
                            dateMillis = dateMillis,
                            type = type,
                            category = obj.optString("category", ""),
                            subcategory = obj.optString("subcategory", ""),
                            amount = obj.getDouble("amount"),
                            note = obj.optString("note", ""),
                            accountId = if (obj.has("accountId")) obj.getLong("accountId") else null,
                            transferToId = if (obj.has("transferToId")) obj.getLong("transferToId") else null,
                            goalId = if (obj.has("goalId")) obj.getLong("goalId") else null,
                            goalFlow = if (obj.has("goalFlow")) obj.getString("goalFlow") else null,
                            debtId = if (obj.has("debtId")) obj.getLong("debtId") else null,
                            recurringId = if (obj.has("recurringId")) obj.getLong("recurringId") else null,
                            // Backups from before card purchases have none: every debt entry is a payment.
                            debtFlow = if (obj.has("debtFlow")) obj.getString("debtFlow") else null,
                            investmentId = if (obj.has("investmentId")) obj.getLong("investmentId") else null
                        )
                    )
                }

                val budgets = mutableListOf<Budget>()
                val bgtArr = root.getJSONArray("budgets")
                for (i in 0 until bgtArr.length()) {
                    val obj = bgtArr.getJSONObject(i)
                    budgets.add(
                        Budget(
                            id = obj.optLong("id", 0L),
                            category = obj.getString("category"),
                            limitAmount = obj.getDouble("limitAmount"),
                            monthKey = obj.getString("monthKey")
                        )
                    )
                }

                val goals = mutableListOf<Goal>()
                val goalArr = root.getJSONArray("goals")
                for (i in 0 until goalArr.length()) {
                    val obj = goalArr.getJSONObject(i)
                    goals.add(
                        Goal(
                            id = obj.optLong("id", 0L),
                            name = obj.getString("name"),
                            targetAmount = obj.getDouble("targetAmount"),
                            currentAmount = obj.optDouble("currentAmount", 0.0),
                            isCompleted = obj.optBoolean("isCompleted", false),
                            deadlineMillis = if (obj.has("deadlineMillis")) obj.getLong("deadlineMillis") else null,
                            accountId = if (obj.has("accountId")) obj.getLong("accountId") else null
                        )
                    )
                }

                val debts = mutableListOf<Debt>()
                val debtArr = root.getJSONArray("debts")
                for (i in 0 until debtArr.length()) {
                    val obj = debtArr.getJSONObject(i)
                    debts.add(
                        Debt(
                            id = obj.optLong("id", 0L),
                            name = obj.getString("name"),
                            kind = obj.optString("kind", "Other"),
                            originalAmount = obj.getDouble("originalAmount"),
                            remainingAmount = obj.optDouble("remainingAmount", 0.0),
                            notes = obj.optString("notes", ""),
                            dueMillis = if (obj.has("dueMillis")) obj.getLong("dueMillis") else null,
                            tracksPurchases = obj.optBoolean("tracksPurchases", false)
                        )
                    )
                }

                val investments = mutableListOf<Investment>()
                val invArr = root.getJSONArray("investments")
                for (i in 0 until invArr.length()) {
                    val obj = invArr.getJSONObject(i)
                    investments.add(
                        Investment(
                            id = obj.optLong("id", 0L),
                            name = obj.getString("name"),
                            kind = obj.optString("kind", "Other"),
                            currentValue = obj.getDouble("currentValue"),
                            notes = obj.optString("notes", ""),
                            quantity = if (obj.has("quantity")) obj.getString("quantity") else null,
                            lastUpdatedMillis = obj.optLong("lastUpdatedMillis", System.currentTimeMillis())
                        )
                    )
                }

                val categories = mutableListOf<UserCategory>()
                val catArr = root.optJSONArray("categories") ?: JSONArray()
                for (i in 0 until catArr.length()) {
                    val obj = catArr.getJSONObject(i)
                    categories.add(
                        UserCategory(
                            id = obj.optLong("id", 0L),
                            name = obj.getString("name"),
                            kind = obj.optString("kind", "EXPENSE"),
                            isArchived = obj.optBoolean("isArchived", false)
                        )
                    )
                }

                val subcategories = mutableListOf<UserSubcategory>()
                val subcatArr = root.optJSONArray("subcategories") ?: JSONArray()
                for (i in 0 until subcatArr.length()) {
                    val obj = subcatArr.getJSONObject(i)
                    val parentName = obj.getString("parentCategoryName")
                    val sub = UserSubcategory(
                        id = obj.optLong("id", 0L),
                        parentCategoryName = parentName,
                        name = obj.getString("name"),
                        isArchived = obj.optBoolean("isArchived", false)
                    )
                    val storedKind = obj.optString("parentKind", "").uppercase()
                    if (storedKind == "INCOME" || storedKind == "EXPENSE") {
                        subcategories.add(sub.copy(parentKind = storedKind))
                    } else {
                        // Older backups have no kind: attach to whichever kind(s) use the parent name
                        val kinds = categories.filter { it.name == parentName }.map { it.kind.uppercase() }.distinct()
                        if (kinds.isEmpty()) {
                            subcategories.add(sub.copy(parentKind = "EXPENSE"))
                        } else {
                            kinds.forEachIndexed { index, kind ->
                                // Only the first copy keeps the original id so ids stay unique
                                subcategories.add(sub.copy(id = if (index == 0) sub.id else 0L, parentKind = kind))
                            }
                        }
                    }
                }

                val recurringRules = mutableListOf<RecurringRule>()
                val ruleArr = root.optJSONArray("recurringRules") ?: JSONArray()
                for (i in 0 until ruleArr.length()) {
                    val obj = ruleArr.getJSONObject(i)
                    val startDay = obj.getLong("startDay")
                    val frequency = obj.getString("frequency").uppercase()
                    val type = obj.getString("type").uppercase()
                    if (frequency !in RecurringRule.FREQUENCIES || type !in setOf("INCOME", "EXPENSE")) {
                        throw IllegalArgumentException(
                            "Can't restore this backup: a schedule has a type or repeat Piso doesn't know."
                        )
                    }
                    val endDay = if (obj.has("endDay") && !obj.isNull("endDay")) obj.getLong("endDay") else null
                    val nextDueDay = obj.optLong("nextDueDay", startDay)
                    if (!isUsableEpochDay(startDay) || !isUsableEpochDay(nextDueDay) ||
                        (endDay != null && !isUsableEpochDay(endDay)) ||
                        nextDueDay < startDay ||
                        (endDay != null && endDay < startDay)
                    ) {
                        throw IllegalArgumentException(
                            "Can't restore this backup: a schedule has a date Piso can't use."
                        )
                    }
                    recurringRules.add(
                        RecurringRule(
                            id = obj.optLong("id", 0L),
                            type = type,
                            category = obj.getString("category"),
                            subcategory = obj.optString("subcategory", ""),
                            amount = obj.getDouble("amount"),
                            note = obj.optString("note", ""),
                            accountId = if (obj.has("accountId")) obj.getLong("accountId") else null,
                            frequency = frequency,
                            intervalCount = obj.optInt("intervalCount", 1).coerceIn(1, MAX_INTERVAL_COUNT),
                            anchorDay = obj.optInt("anchorDay", java.time.LocalDate.ofEpochDay(startDay).dayOfMonth),
                            startDay = startDay,
                            endDay = endDay,
                            nextDueDay = nextDueDay,
                            isPaused = obj.optBoolean("isPaused", false),
                            askFirst = obj.optBoolean("askFirst", false)
                        )
                    )
                }

                BackupData(accounts, transactions, budgets, goals, debts, investments, categories, subcategories,
                    recurringRules = recurringRules,
                    version = versionValue.toInt(), exportedAt = exportedAt,
                    hasCategoryData = root.has("categories"))
            } catch (e: IllegalArgumentException) {
                throw e
            } catch (_: Exception) {
                throw malformedBackup()
            }
        }

        private fun malformedBackup() =
            IllegalArgumentException("This is not a valid Piso backup.")
    }
}

/** Entry types Piso writes. Anything else in a backup is refused. */
internal val TRANSACTION_TYPES = setOf("INCOME", "EXPENSE", "TRANSFER", "ADJUSTMENT")

/** Epoch days Piso will restore: 1 Jan 1900 through 31 Dec 2200. */
internal fun isUsableEpochDay(day: Long): Boolean = try {
    java.time.LocalDate.ofEpochDay(day).year in 1900..2200
} catch (_: Exception) {
    false
}

/** Timestamps Piso will restore, using the same year range as [isUsableEpochDay]. */
internal fun isUsableDateMillis(millis: Long): Boolean = try {
    java.time.Instant.ofEpochMilli(millis).atZone(java.time.ZoneOffset.UTC).toLocalDate().year in 1900..2200
} catch (_: Exception) {
    false
}

private enum class MoneyBound { ANY, MORE_THAN_ZERO }

/**
 * Checks types and dates, then [withValidMoney]. Throws [IllegalArgumentException] with a
 * message that says what was rejected, so restore can keep the current data.
 */
fun BackupData.withValidRestore(): BackupData {
    transactions.forEach { tx ->
        if (tx.type !in TRANSACTION_TYPES) {
            throw IllegalArgumentException("Can't restore this backup: an entry has a type Piso doesn't know.")
        }
        if (!isUsableDateMillis(tx.dateMillis)) {
            throw IllegalArgumentException("Can't restore this backup: an entry has a date Piso can't use.")
        }
    }
    recurringRules.forEach { rule ->
        if (rule.frequency !in RecurringRule.FREQUENCIES || rule.type !in setOf("INCOME", "EXPENSE")) {
            throw IllegalArgumentException(
                "Can't restore this backup: a schedule has a type or repeat Piso doesn't know."
            )
        }
        if (!isUsableEpochDay(rule.startDay) || !isUsableEpochDay(rule.nextDueDay) ||
            (rule.endDay != null && !isUsableEpochDay(rule.endDay)) ||
            rule.nextDueDay < rule.startDay ||
            (rule.endDay != null && rule.endDay!! < rule.startDay)
        ) {
            throw IllegalArgumentException("Can't restore this backup: a schedule has a date Piso can't use.")
        }
    }
    return withValidMoney()
}

/**
 * Rounds every amount to centavos and refuses values that aren't real numbers, or that are
 * negative where that balance can't be. Account balances, debt remaining and investment values
 * may be negative (an overdraft, or a buy deleted before its sale). Throws [IllegalArgumentException]
 * with a message that says which amount was rejected.
 */
fun BackupData.withValidMoney(): BackupData {
    fun money(value: Double, what: String, bound: MoneyBound): Double {
        if (!value.isFinite()) {
            throw IllegalArgumentException("Can't restore this backup: $what isn't a real number.")
        }
        val rounded = CurrencyUtil.roundCents(value)
        when (bound) {
            MoneyBound.ANY -> Unit
            MoneyBound.MORE_THAN_ZERO -> if (rounded <= 0.0) {
                throw IllegalArgumentException("Can't restore this backup: $what must be more than zero.")
            }
        }
        return rounded
    }
    return copy(
        accounts = accounts.map { it.copy(balance = money(it.balance, "an account balance", MoneyBound.ANY)) },
        transactions = transactions.map {
            it.copy(amount = money(it.amount, "a transaction amount", MoneyBound.MORE_THAN_ZERO))
        },
        budgets = budgets.map {
            it.copy(limitAmount = money(it.limitAmount, "a budget limit", MoneyBound.MORE_THAN_ZERO))
        },
        goals = goals.map {
            it.copy(
                targetAmount = money(it.targetAmount, "a goal target", MoneyBound.MORE_THAN_ZERO),
                currentAmount = money(it.currentAmount, "a goal's saved amount", MoneyBound.ANY)
            )
        },
        debts = debts.map {
            it.copy(
                originalAmount = money(it.originalAmount, "a debt's original amount", MoneyBound.MORE_THAN_ZERO),
                remainingAmount = money(it.remainingAmount, "a debt's remaining amount", MoneyBound.ANY)
            )
        },
        investments = investments.map {
            it.copy(currentValue = money(it.currentValue, "an investment value", MoneyBound.ANY))
        },
        recurringRules = recurringRules.map {
            it.copy(
                amount = money(it.amount, "a recurring amount", MoneyBound.MORE_THAN_ZERO),
                intervalCount = it.intervalCount.coerceIn(1, BackupData.MAX_INTERVAL_COUNT)
            )
        }
    )
}
