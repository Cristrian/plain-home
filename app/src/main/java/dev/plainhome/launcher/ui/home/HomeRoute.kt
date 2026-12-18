package dev.plainhome.launcher.ui.home

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.CalendarContract
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.plainhome.launcher.R
import dev.plainhome.launcher.model.AppRow
import dev.plainhome.launcher.model.MeetingRow
import dev.plainhome.launcher.model.TaskRow

@Composable
fun HomeRoute(viewModel: HomeViewModel) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val calendarPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.onForeground() }
    val taskPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { viewModel.onForeground() }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) viewModel.onForeground()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    HomeScreen(
        state = state,
        actions = HomeActions(
            onQuery = viewModel::setQuery,
            onOpenApp = { openApp(context, it) },
            onPin = viewModel::pin,
            onUnpin = viewModel::unpin,
            onMove = viewModel::move,
            onAllowCalendar = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) },
            onAllowTasks = { taskPermission.launch(it) },
            onOpenSettings = { openAppSettings(context) },
            onOpenMeeting = { openMeeting(context, it) },
            onOpenTask = { openTask(context, it) },
        ),
    )
}

private fun openApp(context: Context, row: AppRow) {
    val intent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
        component = ComponentName(row.packageName, row.activityName)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
    }
    startOrToast(context, intent)
}

private fun openMeeting(context: Context, meeting: MeetingRow) {
    val uri = android.content.ContentUris.withAppendedId(
        CalendarContract.Events.CONTENT_URI,
        meeting.eventId,
    )
    val view = Intent(Intent.ACTION_VIEW).setData(uri).apply {
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, meeting.beginMillis)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, meeting.endMillis)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (!startOrToast(context, view, toastOnFailure = false)) {
        val atTime = Intent(Intent.ACTION_VIEW).apply {
            data = "content://com.android.calendar/time/${meeting.beginMillis}".toUri()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startOrToast(context, atTime)
    }
}

private fun openTask(context: Context, task: TaskRow) {
    val view = Intent(Intent.ACTION_VIEW, task.viewUri.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (startOrToast(context, view, toastOnFailure = false)) return
    val launch = context.packageManager.getLaunchIntentForPackage(task.ownerPackage)?.apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (launch == null || !startOrToast(context, launch, toastOnFailure = false)) {
        Toast.makeText(context, R.string.open_failed, Toast.LENGTH_SHORT).show()
    }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    startOrToast(context, intent)
}

private fun startOrToast(context: Context, intent: Intent, toastOnFailure: Boolean = true): Boolean {
    return try {
        context.startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        if (toastOnFailure) {
            Toast.makeText(context, R.string.open_failed, Toast.LENGTH_SHORT).show()
        }
        false
    } catch (_: SecurityException) {
        if (toastOnFailure) {
            Toast.makeText(context, R.string.open_failed, Toast.LENGTH_SHORT).show()
        }
        false
    }
}
