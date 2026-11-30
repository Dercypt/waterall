package com.waterall.ui

/**
 * Pure helper for synchronizing numeric EditText inputs with StateFlow values.
 *
 * Prevents the cursor-reset bug where clearing an input field with backspace
 * emits an empty string (parsed as 0 by doAfterTextChanged), which causes
 * StateFlow collectors comparing `currentText?.toIntOrNull() != count` (null != 0)
 * to immediately overwrite the blank field with "0" and reset the cursor to index 0.
 */
object InputSyncHelper {

    fun shouldUpdateContainerCount(currentText: CharSequence?, newCount: Int): Boolean =
        (currentText?.toString()?.toIntOrNull() ?: 0) != newCount

    fun shouldUpdateConsumption(currentText: CharSequence?, newConsumption: Double): Boolean =
        shouldUpdateDouble(currentText, newConsumption)

    fun shouldUpdateSupplyHours(currentText: CharSequence?, newHours: Double): Boolean =
        shouldUpdateDouble(currentText, newHours)

    private fun shouldUpdateDouble(currentText: CharSequence?, target: Double): Boolean =
        (currentText?.toString()?.toDoubleOrNull() ?: 0.0) != target

    fun calculateEndCursorPosition(text: CharSequence?): Int = text?.length ?: 0

    fun syncContainerCount(
        currentText: CharSequence?,
        newCount: Int,
        onUpdate: (formattedText: String, cursorPosition: Int) -> Unit
    ): Boolean = syncIfChanged(shouldUpdateContainerCount(currentText, newCount), newCount.toString(), onUpdate)

    fun syncConsumption(
        currentText: CharSequence?,
        newConsumption: Double,
        formattedText: String,
        onUpdate: (formattedText: String, cursorPosition: Int) -> Unit
    ): Boolean = syncIfChanged(shouldUpdateConsumption(currentText, newConsumption), formattedText, onUpdate)

    fun syncSupplyHours(
        currentText: CharSequence?,
        newHours: Double,
        formattedText: String,
        onUpdate: (formattedText: String, cursorPosition: Int) -> Unit
    ): Boolean = syncIfChanged(shouldUpdateSupplyHours(currentText, newHours), formattedText, onUpdate)

    private fun syncIfChanged(
        changed: Boolean,
        formattedText: String,
        onUpdate: (formattedText: String, cursorPosition: Int) -> Unit
    ): Boolean {
        if (!changed) return false
        onUpdate(formattedText, calculateEndCursorPosition(formattedText))
        return true
    }

    /**
     * Determines whether an editor action or key event represents an Enter keypress or Done action,
     * signaling that the soft keyboard and blinking cursor should be dismissed.
     */
    fun isEnterOrDoneAction(
        actionId: Int,
        keyCode: Int? = null,
        keyAction: Int? = null
    ): Boolean {
        val isDoneImeAction = actionId in 2..6
        val isEnterKey = keyCode == 66 || keyCode == 160
        val isDownOrUnspecified = keyAction == null || keyAction == 0
        return isDoneImeAction || (isEnterKey && isDownOrUnspecified)
    }
}
