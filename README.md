# Plain Home

Plain Home is a text-only home screen for an Android phone and an Android tablet. App names are text, there is no icon grid, and a search field filters the list as you type. A short favorites list stays on the home screen, and you can pin, unpin, and reorder it. The order is stored on the device and kept across restarts. Next to the apps, or above them on a phone, is today's agenda: meetings from the device calendars, and tasks from a task app that actually exposes them.

The same APK runs on both screens. At a width of 600dp and above, the agenda sits beside the apps. Narrower widths stack the agenda between favorites and the full app list.

Plain Home does not use the network. It has no account of its own.

## Open and build on Fedora

Use Android Studio Rabbit 3 (2026.2.3) or a newer stable Studio. Rabbit 3 is the current stable release that can open this project. The project uses:

| | |
| --- | --- |
| Android Gradle Plugin | 9.5.3 |
| Gradle | 9.6.0, via the wrapper |
| Kotlin | 2.5.0 |
| Jetpack Compose BOM | 2026.12.00 |
| compileSdk | 37.2 |
| targetSdk | 37 |
| minSdk | 26 (Android 8.0) |

Older Android Studio releases stop at an older Android Gradle Plugin and will ask you to upgrade the project or the IDE. Upgrade the IDE.

1. Install a JDK and `adb` if you want them outside Studio:

   ```bash
   sudo dnf install java-21-openjdk-devel android-tools
   ```

   Studio Rabbit also ships its own JDK. Either that JDK or Java 21 is fine. The project targets Java 17 bytecode.

2. Download the Linux tarball from [developer.android.com/studio](https://developer.android.com/studio), extract it, and start `studio.sh`.

3. In **SDK Manager**, install **Android SDK Platform 37.2** (package `platforms;android-37.2`), the current **Android SDK Build-Tools**, and **Android SDK Platform-Tools**. Accept the licenses. Compose BOM 2026.12.00 requires compileSdk 37.1 or newer. `targetSdk` stays 37.

4. **File → Open** and choose this directory. Accept the Gradle sync. The wrapper downloads Gradle 9.6.0 on the first sync, so that sync needs network access. If Studio asks which Gradle JDK to use, pick its bundled JDK or Java 21.

5. Build a debug APK with **Build → Build Bundle(s) / APK(s) → Build APK(s)**, or from a terminal in this directory:

   ```bash
   export JAVA_HOME=/usr/lib/jvm/java-21-openjdk
   export ANDROID_HOME="$HOME/Android/Sdk"
   ./gradlew assembleDebug
   ```

   `ANDROID_HOME` is the SDK directory Studio created. If you already opened the project in Studio, `local.properties` contains `sdk.dir` and you can omit `ANDROID_HOME`. Do not commit `local.properties`.

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

`./gradlew testDebugUnitTest` runs the JVM tests for dates, search, and favorites. Those tests do not need a device.

## Install on the phone and the tablet

Enable **Developer options** and **USB debugging** on each device, plug it in, and accept the computer's debugging prompt.

```bash
adb devices
adb -s SERIAL install -r app/build/outputs/apk/debug/app-debug.apk
```

`SERIAL` is the id in the first column of `adb devices`. Repeat with the other device's serial. Leave `-s` off when only one device is connected.

A debug APK is signed with the debug keystore of the machine that built it. If you later install a build from another computer and `adb install -r` says the signatures do not match, uninstall first. That removes favorites stored in the app:

```bash
adb -s SERIAL uninstall dev.plainhome.launcher
adb -s SERIAL install app/build/outputs/apk/debug/app-debug.apk
```

## Set it as the home screen

Plain Home registers for `android.intent.action.MAIN` with categories `HOME` and `DEFAULT`, which is what makes Android offer it as a Home app. It also has the `LAUNCHER` category so you can open it from the current home screen before you switch.

On the device:

1. Open **Settings → Apps → Default apps → Home app** and choose **Plain Home**. Some devices call this **Choose default apps** or **Home screen**.
2. Or press the Home button. If no default is set, Android asks which home app to use. Choose **Plain Home** and **Always**.

If the current launcher is already the default, clear that default first: **Settings → Apps →** the current launcher **→ Open by default → Clear defaults**, then press Home.

From the computer, the role command asks the device to hold the Home role. Newer Android versions may still show a confirmation on the device:

```bash
adb shell cmd role add-role-holder android.app.role.HOME dev.plainhome.launcher
```

To switch away:

```bash
adb shell cmd role remove-role-holder android.app.role.HOME dev.plainhome.launcher
```

Press Home and pick the previous launcher. Its package name depends on the device (Pixel, Samsung, and AOSP do not share one).

Pressing Home while Plain Home is already open clears the search field and scrolls back to the top. Back does the same for a non-empty search and does not leave the home screen.

## Calendar

Meetings come from Android's calendar provider (`CalendarContract`), which is the on-device store used by the calendar app and by sync apps such as DAVx⁵. Plain Home does not request access until you tap **Allow calendar access** in the Meetings section.

What you see after allowing it:

- Events that overlap today, from calendars marked visible in the calendar app.
- The start time and title. A same-day end time is shown when the event has one.
- All-day events, labeled **All day**, including multi-day all-day events that cover today.
- A timed event that started on an earlier day and is still going, labeled **Continues**.
- The calendar name under the title.

Cancelled events and events you declined are left out. Tapping a row opens that event in the calendar app. If that app cannot open the event, Plain Home opens the calendar at the event's start time instead. If neither works, a short message says nothing could open it.

The agenda reloads when you return to the home screen, when the date, clock, or time zone changes, and when the calendar provider reports a change. While the process is alive it also reloads after midnight.

If you deny the permission, the Meetings section stays on screen with **Allow calendar access** and **Open settings**. Use settings if Android will no longer show the permission dialog. Only `READ_CALENDAR` is requested. Events are not sent anywhere.

## Tasks

Android has no system provider for task lists. The Google Tasks app, Samsung Reminders, Todoist, Microsoft To Do, and TickTick do not expose one that another app can read. Plain Home does not pretend they do, and it does not talk to their servers.

What is implemented, in this order, using the first app that is actually installed:

| App | How it is read | Permission |
| --- | --- | --- |
| [Tasks.org](https://tasks.org) | Its documented content provider, `content://org.tasks.api/v0/tasks` | `org.tasks.permission.READ_TASKS` |
| Tasks.org, only if that API rejects the query | Its older OpenTasks-compatible provider, `org.tasks.opentasks` | same permission |
| /e/ Tasks | OpenTasks contract at `foundation.e.tasks` | `foundation.e.permission.READ_TASKS` |
| OpenTasks (`org.dmfs.tasks`) | OpenTasks contract at `org.dmfs.tasks` | `org.dmfs.permission.READ_TASKS` |

For a current Tasks.org install, the first row is the one that is used. The section title shows the source, for example **Tasks · Tasks.org**.

Shown:

- Incomplete tasks whose due date is today, including all-day tasks.
- Incomplete overdue tasks, in a separate **Overdue** group, with the due date. A task due earlier today stays under today, not under Overdue.

Not shown:

- Tasks with no due date.
- Completed or cancelled tasks.
- Occurrences produced by expanding an `RRULE` inside Plain Home. Tasks.org stores the current occurrence's due date on the task, so a repeating task appears on the day Tasks.org currently says it is due. OpenTasks and /e/ Tasks are read the same way: the due instant stored on the row. A future occurrence that is not stored as that due date does not appear.
- Tasks.org's "hide until start date" flag. An incomplete task due today is shown even if Tasks.org would still hide it.

All-day dates follow the provider. Tasks.org stores an all-day due date as local midnight. OpenTasks and /e/ Tasks follow the iCalendar `DATE` convention used by that contract: UTC midnight of the calendar date. A timed due date is an absolute instant and is placed on the local day of that instant.

jtx Board is not supported. Its provider (`at.techbee.jtx.provider`) accepts sync-adapter calls and rejects a normal app, so a DAVx⁵ setup that stores tasks in jtx Board will not show those tasks here. Point DAVx⁵ at Tasks.org or OpenTasks instead, or use Tasks.org's own CalDAV or Google Tasks sync. Plain Home then reads the copy Tasks.org stores on the device. The Google Tasks app itself is still not read.

Tapping a task sends `ACTION_VIEW` for that task's URI, which current Tasks.org opens on the task. If that fails, Plain Home opens the task app. This screen does not complete or edit tasks.

### What you need to do for tasks to appear

1. Install **Tasks.org** (F-Droid or Play), **/e/ Tasks**, or **OpenTasks**. Install it before granting access.
2. In that app, sign in or sync the account you care about. For Google Tasks or a CalDAV server, the sync is configured inside Tasks.org (or by DAVx⁵ into OpenTasks or Tasks.org), not inside Plain Home.
3. Give each task you want on the home screen a due date.
4. Return to Plain Home. The Tasks section should offer **Allow task access**. Allow it.

The permission is a custom permission defined by the task app, not a platform permission. Android sometimes will not show the dialog if Plain Home was installed before the task app. If the dialog never appears: install the task app, uninstall Plain Home, install Plain Home again, and allow access. Uninstalling Plain Home clears its favorites.

Until one of those apps is installed, the Tasks section says so and does not offer a permission button.

## Favorites, search, and layout

Favorites are the package and activity of each pinned app, in order, in a DataStore file named `plain_home_favorites`. Pin adds the app at the end. **Up** and **Down** move it. **Unpin** removes it. An app that disappears from the device is dropped from favorites the next time the launcher rereads installed apps. Android Auto Backup includes the file if device backup is on. Clearing the app's storage removes the pins.

Search matches the app name and the package name, ignoring case and accents. On a phone, a search hides the agenda until the field is cleared, so the results have the screen. On a wide layout the agenda stays in its own column.

Plain Home follows the system light and dark theme. The colors are fixed; it does not take a palette from the wallpaper. The home screen paints its own background so the text stays readable. It does not draw the wallpaper behind the list.

Work-profile apps are not listed. A personal launcher does not see them unless the profile owner allows cross-profile access, and this app does not implement that.

Plain Home itself is omitted from the app list.

## Project map

```text
app/src/main/java/dev/plainhome/launcher/
  MainActivity.kt          home activity and edge-to-edge window
  ui/home/                 layout, favorites, search, agenda
  ui/theme/                light and dark colors
  data/                    installed apps, DataStore, calendar, tasks
  logic/                   date, search, and favorite rules, covered by unit tests
  model/                   the state the screen renders
```

The manifest entry that makes it a home app is the `HOME` and `DEFAULT` categories on `MainActivity`.
