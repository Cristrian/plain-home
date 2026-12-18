package dev.plainhome.launcher.data

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import dev.plainhome.launcher.model.AppEntry
import java.text.Collator

class InstalledApps(private val context: Context) {
    fun load(): List<AppEntry> {
        val packageManager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
        }
        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }
        return resolved.mapNotNull { info ->
            val activity = info.activityInfo ?: return@mapNotNull null
            if (!activity.exported || !activity.enabled) return@mapNotNull null
            val application = activity.applicationInfo ?: return@mapNotNull null
            if (!application.enabled) return@mapNotNull null
            if (activity.packageName == context.packageName) return@mapNotNull null
            val label = info.loadLabel(packageManager).toString().trim()
                .ifEmpty { activity.packageName }
            AppEntry(
                component = ComponentName(activity.packageName, activity.name).flattenToString(),
                label = label,
                packageName = activity.packageName,
                activityName = activity.name,
            )
        }.distinctBy { it.component }
            .sortedWith { left, right ->
                val byLabel = collator.compare(left.label, right.label)
                if (byLabel != 0) byLabel else left.component.compareTo(right.component)
            }
    }
}
