package com.janreins.piso.ui.activity

import com.janreins.piso.data.models.Account
import com.janreins.piso.data.models.Transaction

/** The accounts a new entry starts with. [toId] only matters for a transfer. */
internal data class EntryAccounts(val fromId: Long?, val toId: Long?)

/**
 * The accounts used by the newest entry of [type] that was typed in on the Add transaction form,
 * or the first ones on the list when there is none. Goal, debt, investment and recurring entries
 * don't count, and neither does an account that is no longer offered in [pickerAccounts].
 */
internal fun startingAccounts(
    type: String,
    transactions: List<Transaction>,
    pickerAccounts: List<Account>
): EntryAccounts {
    val offered = pickerAccounts.map { it.id }.toSet()
    // Ids go up as entries are recorded, so this is the last one typed, whatever its date.
    val last = transactions
        .filter {
            it.type == type &&
                it.goalId == null && it.goalFlow == null &&
                it.debtId == null && it.investmentId == null && it.recurringId == null &&
                it.accountId in offered &&
                (type != "TRANSFER" || (it.transferToId in offered && it.transferToId != it.accountId))
        }
        .maxByOrNull { it.id }
    val fromId = last?.accountId ?: pickerAccounts.firstOrNull()?.id
    return EntryAccounts(fromId, last?.transferToId ?: otherAccount(fromId, pickerAccounts))
}

/** The first account that isn't [fromId], so a transfer never starts with the same one twice. */
internal fun otherAccount(fromId: Long?, pickerAccounts: List<Account>): Long? =
    (pickerAccounts.firstOrNull { it.id != fromId } ?: pickerAccounts.firstOrNull())?.id
