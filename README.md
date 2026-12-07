# Tickit: a to-do list for Android

A to-do app for Samsung (and any Android 8+) phones, built with Kotlin, Jetpack Compose and Material 3.
It was planned using the agents in [agency-agents](https://github.com/msitarzewski/agency-agents)
(Mobile App Builder, UI Designer, UX Architect and Realtime Collaboration Engineer).

## What it does

| Feature | How it works |
|---|---|
| **How soon things need doing** | Every task is **Do now** (as soon as possible), **Soon**, **Can wait** or **Someday**. The home screen groups tasks under coloured headings in that order. |
| **Save to calendar** | Turn on *Also save to my calendar* when adding a task, or tap the calendar icon on a task. Samsung Calendar (or Google Calendar) opens with the event filled in. |
| **Knowing when to cross it off** | Give a task a time and Tickit tells you when it's due ("Time to tick off: …"), with **Done** and **Snooze 1 h** buttons right on the notification. Late tasks turn red and say "Overdue". |
| **Several lists, main one on top** | Make as many lists as you like (Home, Work, Shopping…). Your main list (★) is always first. Long-press a list to rename it, recolour it, make it your main list or delete it. **All** shows every list together. |
| **Things you haven't checked on** | The *Needs your attention* card at the top lists overdue tasks, tasks due soon, and tasks you haven't looked at for a while (1 day for *Do now*, 3 for *Soon*, 7 for *Can wait*, 14 for *Someday*). Tap **Done**, **Still on it** or **Later**. You also get a quiet round-up notification each morning around 9 am. |
| **Reminder notifications** | Choose: at due time, 15 min before, 1 hour before, 1 day before, or none. Reminders are set again after the phone restarts. |
| **Clashing reminders** | Each task has a length (15 min to half a day). If two tasks overlap, or their reminders go off within 10 minutes of each other, Tickit warns you while you're adding the task, shows a ⚠ on the task, and lists every clash in a red card at the top. |
| **Phone to phone** | Open **Sync** (⇄ icon). One phone taps **Make visible**, the other taps **Find phone**, both check the same 4-digit code and tap **Accept**. Lists are swapped over Bluetooth/Wi-Fi with no internet needed. Both phones keep everything, and for each task the most recent change wins. Deletions sync too. You can also **Send file** with Quick Share and use **Import from file** on the other phone. |

Gestures: swipe a task **right** to tick it off, **left** to delete it (with Undo). Light and dark mode follow the phone's setting.

## Building and installing

1. Install [Android Studio](https://developer.android.com/studio) and open this folder.
2. Plug in the Samsung phone with USB debugging on (Settings → About phone → Software information → tap *Build number* 7 times, then Developer options → USB debugging).
3. Press **Run**.

Or from the command line: `./gradlew assembleDebug`, then install `app/build/outputs/apk/debug/app-debug.apk`
(copy it to the phone and open it, allowing "Install unknown apps").

Install it on **both** phones to sync. Phone-to-phone sync needs Google Play services, which all Samsung Galaxy phones sold with the Play Store have.

### Permissions it asks for
- **Notifications**: for reminders.
- **Alarms & reminders**: so reminders arrive on time. Android 14+ may ask you to allow this; tap the banner on the home screen.
- **Nearby devices** (and on older phones, Location): only used to find the other phone when syncing.

## Tests

- `./gradlew testDebugUnitTest` runs the logic tests (clashes, needs-attention rules, sync merging) and
  screenshot tests that save PNGs of the main screens to `app/build/screenshots/`.

## Project layout

```
app/src/main/java/com/tickit/app/
  data/     Task & list models, JSON storage, sync merge (newest change wins)
  logic/    Clash detection, "needs attention" rules, calendar, date formatting
  notify/   Notification channels, reminder alarms, daily round-up, restart handling
  sync/     Nearby Connections phone-to-phone sync, file share/import
  ui/       Compose screens: home, task editor, sync, theme
```
