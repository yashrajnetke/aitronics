package com.aitronics.assistant

internal object SpokenMatch {
    // At most one edit for longer words within the expected command slot.
    fun near(word: String, choices: Set<String>): Boolean = word in choices || choices.any { target ->
        word.length >= 4 && target.length >= 4 && kotlin.math.abs(word.length-target.length) <= 1 && oneEdit(word,target)
    }
    private fun oneEdit(a: String,b: String): Boolean {
        var i=0
        var j=0
        var edits=0
        while (i<a.length && j<b.length) {
            if (a[i]==b[j]) { i++; j++; continue }
            if (++edits>1) return false
            if (a.length >= b.length) i++
            if (b.length >= a.length) j++
        }
        return edits + a.length-i + b.length-j <= 1
    }
}
