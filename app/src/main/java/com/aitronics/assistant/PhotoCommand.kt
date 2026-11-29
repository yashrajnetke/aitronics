package com.aitronics.assistant

import java.util.Locale

internal object PhotoCommand {
    private val camera = setOf("camera", "camra", "kamera")
    private val photo = setOf("photo", "picture", "foto", "photograph")
    private val instagram = setOf("instagram", "insta")
    private val fillers = setOf("a", "an", "the", "and", "then", "on", "to", "it", "please")
    private val take = setOf("click", "take", "snap", "capture")
    private val share = setOf("upload", "uplode", "share", "post")
    fun matches(input: String): Boolean {
        if (input.length > 180) return false
        val words = input.lowercase(Locale.ROOT).trim().trimEnd('!', '.')
            .split(Regex("""[\s,]+""")).filter { it !in fillers }
        val start = if (words.size == 6 && words[0] in setOf("open", "launch", "start") && SpokenMatch.near(words[1], camera)) 2 else 0
        if (words.size - start != 4) return false
        return SpokenMatch.near(words[start], take) && SpokenMatch.near(words[start+1], photo) &&
            SpokenMatch.near(words[start+2], share) && SpokenMatch.near(words[start+3], instagram)
    }

}
