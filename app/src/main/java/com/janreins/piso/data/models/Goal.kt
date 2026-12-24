package com.janreins.piso.data.models

import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.math.max

/**
 * Represents a savings goal (e.g., Emergency Fund, Laptop, Travel).
 */
@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val targetAmount: Double,
    val currentAmount: Double = 0.0,
    val isCompleted: Boolean = false,
    val deadlineMillis: Long? = null,
    val accountId: Long? = null // Optional account where savings are kept
)

/**
 * What's saved, never below zero. The stored [Goal.currentAmount] can sit below zero when money
 * added is deleted before the entry that took it out again, so deleting that entry later still
 * lands on the right amount. Screens show this, not the raw amount.
 */
fun Goal.savedAmount(): Double = if (currentAmount.isFinite()) max(0.0, currentAmount) else currentAmount

/** True once the saved amount covers the target, whatever Jan marked the goal as. */
val Goal.isTargetReached: Boolean get() = savedAmount() >= targetAmount

/**
 * This goal with new amounts. The completed mark changes only when the goal crosses its target,
 * so a goal Jan marked completed (or reopened) by hand stays that way through other edits.
 */
fun Goal.withCompletionFrom(before: Goal): Goal = copy(
    isCompleted = if (isTargetReached == before.isTargetReached) before.isCompleted else isTargetReached
)
