package com.waterall.ui

import android.content.Context
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText

/** Updates [EditText] text and anchors the selection cursor at the end per PRINCIPLES.md. */
internal fun EditText.setTextKeepingEndCursor(value: String) {
    setText(value)
    setSelection(text.length)
}

/** Configures Enter/IME-Done cursor dismissal and restores cursor on focus or click per PRINCIPLES.md. */
internal fun EditText.bindCursorDismissOnEnter(focusFallback: View) {
    imeOptions = EditorInfo.IME_ACTION_DONE
    setOnFocusChangeListener { _, hasFocus -> isCursorVisible = hasFocus }
    setOnClickListener { isCursorVisible = true }
    setOnEditorActionListener { _, actionId, event ->
        if (InputSyncHelper.isEnterOrDoneAction(actionId, event?.keyCode, event?.action)) {
            dismissCursor(focusFallback)
            true
        } else {
            false
        }
    }
    setOnKeyListener { _, keyCode, event ->
        if (InputSyncHelper.isEnterOrDoneAction(0, keyCode, event.action)) {
            dismissCursor(focusFallback)
            true
        } else {
            false
        }
    }
}

/** Hides the blinking cursor, soft keyboard, and moves focus to [focusFallback]. */
internal fun EditText.dismissCursor(focusFallback: View) {
    isCursorVisible = false
    clearFocus()
    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
    imm?.hideSoftInputFromWindow(windowToken, 0)
    focusFallback.isFocusableInTouchMode = true
    focusFallback.requestFocus()
}
