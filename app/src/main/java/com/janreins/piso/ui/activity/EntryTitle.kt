package com.janreins.piso.ui.activity

import com.janreins.piso.data.models.CARD_PAYMENT_CATEGORY
import com.janreins.piso.data.models.INVESTMENT_CATEGORY
import com.janreins.piso.data.models.Transaction

/**
 * What an entry is called in a list, the same on Home and in Activity. Money moved to or from
 * a goal, a card or an investment is named for what it was, not just "Transfer".
 */
internal fun entryTitle(tx: Transaction, accountName: String?, toAccountName: String?): String {
    if (tx.type != "TRANSFER") {
        return tx.category.ifBlank { if (tx.type == "ADJUSTMENT") "Balance adjustment" else tx.type }
    }
    val accounts = if (accountName != null && toAccountName != null) "$accountName → $toAccountName" else null
    return when {
        tx.goalId != null || tx.goalFlow != null -> {
            // Goal contributions: money set aside or moved to the goal's account
            val label = if (tx.goalFlow == "OUT") "From savings" else "Savings"
            if (accounts != null && tx.accountId != tx.transferToId) "$label: $accounts" else label
        }
        tx.investmentId != null || tx.category == INVESTMENT_CATEGORY ->
            if (tx.transferToId != null) "Investment sold" else "Investment bought"
        // A payment to a card whose purchases are recorded, including after the card was deleted
        tx.debtId != null || tx.category == CARD_PAYMENT_CATEGORY -> tx.category.ifBlank { CARD_PAYMENT_CATEGORY }
        else -> accounts ?: "Transfer"
    }
}
