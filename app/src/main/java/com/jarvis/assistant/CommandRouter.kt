package com.jarvis.assistant

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Steps 5 and 7: handles phone commands and memory commands locally.
 * Returns the sentence to speak, or null when the text should go to the AI brain.
 */
class CommandRouter(
    private val ctx: Context,
    private val mem: MemoryStore,
    private val stats: SystemStats
) {
    private val needA11y = "Sir, Settings mein MAX Phone Control accessibility on karo."

    fun tryHandle(raw: String): String? {
        val t = raw.lowercase(Locale.getDefault()).trim().trim('.', '!', '?', ',')
        if (t.isEmpty()) return null
        val a11y = JarvisAccessibilityService.instance

        // Memory
        Regex("^(remember|yaad rakho|yaad rakh)\\s+(that\\s+)?(.+)$").find(t)?.let {
            mem.addFact(it.groupValues[3])
            return "Done sir, yaad rakh liya."
        }
        if (t == "forget everything" || t == "sab bhool jao") {
            mem.clearAll()
            return "Memory clear kar di."
        }

        // Time and battery
        if (Regex("^(what('s| is) the time|time kya hai|time batao|kitne baje.*|samay kya hai)$").matches(t)) {
            return "Sir, abhi " + SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date()) + " baje hain."
        }
        if (Regex("^(battery.*|what('s| is) the battery.*)$").matches(t)) {
            return "Sir, battery " + stats.battery() + " percent hai."
        }

        // Open an app
        Regex("^(open|launch|start)\\s+(.+)$").find(t)?.let { return openApp(it.groupValues[2]) }
        Regex("^(.+)\\s+(kholo|khol do|chalu karo|open karo)$").find(t)?.let { return openApp(it.groupValues[1]) }

        // Call a number
        Regex("^call\\s+([0-9 +]{6,})$").find(t)?.let {
            val number = it.groupValues[1].replace(" ", "")
            val granted = ctx.checkSelfPermission(Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED
            val action = if (granted) Intent.ACTION_CALL else Intent.ACTION_DIAL
            val i = Intent(action, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(i)
            return "Calling $number."
        }

        // Navigation and scrolling
        when (t) {
            "back", "go back", "wapas jao", "peeche jao" ->
                return a11y?.let { it.back(); "Back." } ?: needA11y
            "home", "go home", "home jao", "home screen" ->
                return a11y?.let { it.home(); "Home." } ?: needA11y
            "recents", "recent apps", "recent apps dikhao" ->
                return a11y?.let { it.recents(); "Recent apps." } ?: needA11y
            "notifications", "notification dikhao", "open notifications" ->
                return a11y?.let { it.notifications(); "Notifications." } ?: needA11y
            "screenshot", "take a screenshot", "screenshot lo" ->
                return a11y?.let { if (it.screenshot()) "Screenshot le liya." else "Screenshot is phone par possible nahi." } ?: needA11y
            "lock", "lock the phone", "phone lock karo" ->
                return a11y?.let { if (it.lockScreen()) "Locking." else "Lock is phone par possible nahi." } ?: needA11y
            "scroll down", "neeche scroll karo", "neeche" ->
                return a11y?.let { if (it.scroll(true)) "Scrolling down." else "Yahan scroll karne ko kuch nahi mila." } ?: needA11y
            "scroll up", "upar scroll karo", "upar" ->
                return a11y?.let { if (it.scroll(false)) "Scrolling up." else "Yahan scroll karne ko kuch nahi mila." } ?: needA11y
        }

        // Tap an item by its text
        Regex("^(tap|click|press)\\s+(on\\s+)?(.+)$").find(t)?.let {
            val target = it.groupValues[3]
            return a11y?.let { s -> if (s.clickText(target)) "Tapped $target." else "$target screen par nahi mila." } ?: needA11y
        }

        return null
    }

    private fun openApp(name: String): String {
        val pm = ctx.packageManager
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = pm.queryIntentActivities(main, 0)
        val q = name.lowercase(Locale.getDefault()).trim()
        val hit = apps.firstOrNull { it.loadLabel(pm).toString().lowercase(Locale.getDefault()) == q }
            ?: apps.firstOrNull { it.loadLabel(pm).toString().lowercase(Locale.getDefault()).contains(q) }
            ?: return "Sir, $name naam ka app nahi mila."
        val launch = pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
            ?: return "Sir, $name open nahi ho paaya."
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(launch)
        return "Opening " + hit.loadLabel(pm) + "."
    }
}
