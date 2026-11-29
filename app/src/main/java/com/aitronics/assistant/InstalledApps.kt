package com.aitronics.assistant

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import java.util.Locale

fun openInstalledApp(context: Activity, name: String): String {
    val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val manager = context.packageManager
    fun normalize(value: String) = value.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }
    val installed = manager.queryIntentActivities(launcher, 0)
    val matches = installed.filter {
        normalize(it.loadLabel(manager).toString()) == normalize(name)
    }
    return when (matches.size) {
        0 -> {
            val suggestions = installed.filter {
                SpokenMatch.near(normalize(name), setOf(normalize(it.loadLabel(manager).toString())))
            }
            if (suggestions.size != 1) return "No installed app matched “$name”. Use its name from your app drawer."
            val candidate = suggestions.single()
            val label = candidate.loadLabel(manager).toString()
            AlertDialog.Builder(context).setMessage("Did you mean $label?")
                .setNegativeButton("Cancel", null).setPositiveButton("Open") { _, _ ->
                    val intent = launcher.cloneFilter().setClassName(candidate.activityInfo.packageName, candidate.activityInfo.name)
                    runCatching { context.startActivity(intent) }.onFailure {
                        android.widget.Toast.makeText(context, "App could not be opened.", android.widget.Toast.LENGTH_SHORT).show()
                    }
                }.show()
            "Review the suggested app."
        }
        1 -> {
            val activity = matches.single().activityInfo
            context.startActivity(launcher.setClassName(activity.packageName, activity.name))
            "Opened " + matches.single().loadLabel(manager)
        }
        else -> {
            val intents = matches.map { launcher.cloneFilter().setClassName(it.activityInfo.packageName, it.activityInfo.name) }
            context.startActivity(Intent.createChooser(intents.first(), "Choose an app").putExtra(Intent.EXTRA_INITIAL_INTENTS, intents.drop(1).toTypedArray()))
            "Choose which app to open."
        }
    }
}
