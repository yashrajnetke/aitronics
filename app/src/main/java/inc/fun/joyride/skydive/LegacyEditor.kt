package inc.`fun`.joyride.skydive

import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONObject

/** Android 12 and 12L expose editor actions on the focused node, without an input connection. */
internal object LegacyEditor {
    // Samsung Clock exposes the unit as part of the accessibility text, but its
    // editable value and selection offsets cover only the leading digits.
    internal fun editableText(viewId: String?, inputType: Int, value: String): String {
        if (viewId != "com.sec.android.app.clockpackage:id/numberpicker_input" ||
            inputType and InputType.TYPE_MASK_CLASS != InputType.TYPE_CLASS_NUMBER) return value
        return Regex("^([\\p{Nd}]{1,2}), ([^\\p{Nd}\\r\\n,]{1,24})$")
            .matchEntire(value)?.groupValues?.get(1) ?: value
    }

    internal data class Edit(val value: String, val cursor: Int)
    internal data class Range(val start: Int, val end: Int)

    internal fun keyText(chord: String): String? = chord.takeIf { it.matches(Regex("[a-zA-Z0-9]")) }

    internal fun emptyHint(value: String, showingHint: Boolean) = value.isEmpty() && showingHint

    private fun String.boundary(index: Int): Boolean =
        index in 0..length && (index == 0 || index == length ||
            !Character.isSurrogatePair(this[index - 1], this[index]))

    internal fun delete(value: String, start: Int, end: Int, key: String): Edit? {
        if (key != "backspace" && key != "delete") return null
        if (start > end || !value.boundary(start) || !value.boundary(end)) return null
        val from = if (start == end && key == "backspace" && start > 0)
            value.offsetByCodePoints(start, -1) else start
        val to = if (start == end && key == "delete" && end < value.length)
            value.offsetByCodePoints(end, 1) else end
        if (from == to) return null
        return Edit(value.removeRange(from, to), from)
    }

    internal fun moveCursor(value: String, start: Int, end: Int, key: String): Int? {
        if (start > end || !value.boundary(start) || !value.boundary(end)) return null
        return when (key) {
            "home" -> 0
            "end" -> value.length
            "left" -> if (start != end || start == 0) start else value.offsetByCodePoints(start, -1)
            "right" -> if (start != end || end == value.length) end else value.offsetByCodePoints(end, 1)
            else -> null
        }
    }

    internal fun shiftRange(value: String, anchor: Int, focus: Int, key: String): Range? {
        // Android's accessibility action does not retain selection direction.
        if (anchor != focus) return null
        val cursor = moveCursor(value, focus, focus, key) ?: return null
        return Range(minOf(anchor, cursor), maxOf(anchor, cursor))
    }

    fun apply(node: AccessibilityNodeInfo, params: JSONObject, text: String?): Boolean {
        val existing = if (node.isShowingHintText) "" else
            editableText(node.viewIdResourceName, node.inputType, node.text?.toString().orEmpty())
        val start = minOf(node.textSelectionStart, node.textSelectionEnd)
        val end = maxOf(node.textSelectionStart, node.textSelectionEnd)
        if (!SkydiveEditor.canReplace(params, existing, start, end)) return false
        val chord = params.optString("key")
        val input = text ?: keyText(chord)
        if (input == null) {
            val key = chord.lowercase()
            if (key == "tab") {
                val next = node.focusSearch(View.FOCUS_FORWARD) ?: return false
                if (!next.refresh() || next.windowId != node.windowId || next.packageName != node.packageName ||
                    !next.isVisibleToUser || !next.isEnabled || next.isFocused || !next.isEditable || next.isPassword ||
                    SkydiveEditor.sensitive(next.inputType)) return false
                return next.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            }
            fun selectIfChanged(from: Int, to: Int) =
                (start == from && end == to) || node.select(from, to)

            if (key.startsWith("shift+")) {
                val range = shiftRange(existing, start, end, key.removePrefix("shift+")) ?: return false
                return selectIfChanged(range.start, range.end)
            }
            val edit = delete(existing, start, end, key)
            if (edit != null) return node.replace(edit.value, edit.cursor)
            val cursor = moveCursor(existing, start, end, key)
            if (cursor != null) return selectIfChanged(cursor, cursor)
            return key == "ctrl+a" && existing.isNotEmpty() && selectIfChanged(0, existing.length)
        }
        if (emptyHint(existing, node.isShowingHintText)) return node.replace(input)
        // A null value without an explicit hint can mean the app withheld text.
        if (node.text == null || !existing.boundary(start) || !existing.boundary(end)) return false
        val cursor = if (end < existing.length) start + input.length else null
        return node.replace(existing.replaceRange(start, end, input), cursor)
    }

    private fun AccessibilityNodeInfo.select(start: Int, end: Int): Boolean {
        return performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, Bundle().apply {
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, start)
            putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, end)
        })
    }

    private fun AccessibilityNodeInfo.replace(value: String, cursor: Int? = null): Boolean {
        if (!performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, value)
        })) return false
        // The edit already committed. Never signal a retry if restoring the cursor fails.
        if (cursor != null) select(cursor, cursor)
        return true
    }
}
