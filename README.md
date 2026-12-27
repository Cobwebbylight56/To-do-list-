# Tickit: a to-do list for Android

A to-do app for Samsung (and any Android 8+) phones, built with Kotlin, Jetpack Compose and Material 3.
It was planned using the agents in [agency-agents](https://github.com/msitarzewski/agency-agents):
Mobile App Builder, UI Designer (colour themes, contrast checks), UX Architect ("coming up" ordering),
Whimsy Injector (animations) and Realtime Collaboration Engineer (phone-to-phone sync).

## What it does

| Feature | How it works |
|---|---|
| **How soon things need doing** | Every task is **Do now** (as soon as possible), **Soon**, **Can wait** or **Someday**. The home screen groups tasks under coloured headings in that order. |
| **Save to calendar** | Turn on *Also save to my calendar* when adding a task, or tap the calendar icon on a task. Samsung Calendar (or Google Calendar) opens with the event filled in. |
| **Knowing when to cross it off** | Give a task a time and Tickit tells you when it's due ("Time to tick off: …"), with **Done** and **Snooze 1 h** buttons right on the notification. Late tasks turn red and say "Overdue". |
| **Ticks stay until the list is finished** | Ticking a task shows a ✓ and keeps it in place (faded, crossed out). When everything in the list is ticked you get confetti and "All done!", then the ticked tasks clear away (with Undo). Cleared tasks are kept under *Finished earlier*, where you can bring them back. |
| **Symbols** | Every task gets a symbol (car, shopping, house, decorating, repairs, garden, reminder, bills, health, gifts, food, laundry, pets, call, email, appointment, travel, work, school, fitness). It's picked from the words you type ("Book MOT" → car), or choose your own. Lists have symbols too. |
| **Home page** | Shows Today / This week / This month, then the **Top 5 that need seeing to**, then a **box for each list**: All tasks and your own lists (House, Car, Shopping…), each **filled with the list's own colour** so you can spot it at a glance, with how many are left and a progress bar. Tap a box to open it; ← goes back. Long-press a list's box to rename it or change its symbol or colour. |
| **This week / This month** | Two cards at the very top of the home page show your weekly and monthly jobs: "3 of 5 ticked", a progress bar, and when they start again. Tap one to open it. |
| **Progress page** | Swipe left on the home page (or tap the **Progress** tab) to see: how many things you've ticked since Monday (a big ring), a bar for each day of the week, bars for weekly and monthly jobs, a bar for each list, and every job with steps. Back (or swiping right) returns to **Today**. |
| **Look and feel** | A new logo (a tilted card with a bold tick breaking out of it, and a spark), a loading screen that draws the tick and slides in "Tickit" (tap to skip; skipped when the phone's animations are off), and a calm moving pattern behind every page that matches your colour theme: citrus slices (Tangerine), waves (Lagoon), leaves (Meadow), hearts (Berry) or clouds (Sky). The greeting changes with the time of day 🌅 ☀️ 🌙. |
| **Coming up first** | Anything overdue, due today or due tomorrow is pushed to the top: first in the Top 5, and in its own *Coming up* section at the top of every list, soonest first. |
| **Colours** | Open **Settings** (the cog) › Colours to pick a theme: **Tangerine** (default), **Lagoon**, **Meadow**, **Berry** or **Sky**. In dark mode choose the background style too: **Charcoal** (clean grey, default), **Midnight** (deep navy) or **Black** (true black, saves battery on OLED screens like Samsung's). Lists can use any of 16 colours, or **any colour at all** from the **colour wheel** (drag round for the colour, in and out for how strong, and a **Black → colour → White** slider underneath; tap *Full colour* to go back to the middle). Tap **Save colour** to keep it in your **favourite colours** underneath; tap a favourite to use it, press and hold to remove it. All colour pairs meet WCAG AA contrast. |
| **Jobs that grow** | Started a job and found it's bigger than it looked (say, replacing a part and finding something else is broken)? Press and hold the task and tap **Found more to do**, then type each new job on its own line. The task gets **steps** with a progress bar ("2/4 steps") and a **More to do** label; new steps are marked *Found later*. Tap "2/4 steps" on the card to see and tick the steps. **I've started this** marks a job as *Started*. Ticking a job with steps still open asks "Tick them all off too?"; ticking the last step offers to tick off the job. Steps can also be added, edited, ticked or removed on the edit page. |
| **Daily, weekly and monthly** | Set a task to repeat *Every day*, *Every week* or *Every month* (or tap Add on the front page card). Its tick clears by itself at midnight, every Monday, or on the 1st of the month, so you can tick it again. If it has a due time, that moves on too. |
| **Things you haven't checked on** | The *Needs your attention* card at the top lists overdue tasks, tasks due soon, and tasks you haven't looked at for a while (1 day for *Do now*, 3 for *Soon*, 7 for *Can wait*, 14 for *Someday*). Tap **Done**, **Still on it** or **Later**. You also get a quiet round-up notification each morning around 9 am. |
| **Reminder notifications** | Choose: at due time, 15 min before, 1 hour before, 1 day before, or none. Reminders are set again after the phone restarts. |
| **Clashing reminders** | Each task has a length (15 min to half a day). If two tasks overlap, or their reminders go off within 10 minutes of each other, Tickit warns you while you're adding the task, shows a ⚠ on the task, and lists every clash in a red card at the top. |
| **Today, This week, This month** | One card on the front page. Tap one of the three and tick things off right there. Everyday ticks clear at midnight, weekly on Monday, monthly on the 1st. A red dot means something in there is overdue. |
| **Top 5 that need seeing to** | One-off jobs only. Overdue, today and tomorrow come first, then the jobs that matter most: how soon you marked them, why they matter and how long they've waited. Tickit guesses the reason from the title (CCTV: *Keeps us safe*, gutter: *Gets worse if left*); change it or type your own under **Why it matters**. |
| **How pushy** | Asked at first launch, changed in Settings: **Gentle** (one reminder, then a morning round-up), **Firm** (about hourly for 3 hours, then every 3 hours) or **Relentless** (alarm sound every 10 minutes for an hour, then every 30, even on silent). Everything late shares one notification with Done and Snooze. Repeats stop in **quiet hours** (10 pm to 7 am unless changed). |
| **Calendar connection** | Connect a phone calendar in setup or Settings. Tasks with a date are added, moved, ticked (✓) and removed by themselves; moving the event in the calendar moves the task next time Tickit opens. Today's other events show on the home page, and the edit page warns about clashes with them. |
| **Phone to phone** | Pair the two phones once: open **Settings** (the cog) › Other phone, one phone taps **Make visible**, the other taps **Find phone**, both check the same 4-digit code and tap **Accept**. From then on they **keep each other up to date by themselves** whenever they're near each other (Bluetooth/Wi-Fi, no internet needed): when they meet they swap lists, and while they stay close every change goes across about a second later. Tap ↻ or **pull down on the home page** to sync right now. A green dot on the ↻ icon means they're connected, and a message says what came in ("Updated from Galaxy S23: 2 new"). **Battery saver:** syncing only runs while Tickit is open on screen, and everything switches off a few seconds after you leave, so it uses no battery when you're not in the app. Open Tickit on both phones to sync; changes made while apart go across the next time both are open. Each new connection is checked with a secret key the phones agreed when you paired them, so only your paired phone can sync. Both phones keep everything, and for each task the most recent change wins. You can also **Send file** with Quick Share and use **Import from file** on the other phone. |

Editing: tap a task (or its ✎ button) to open the edit page, which has **← Back** and **Done** at the top and a big Save button at the bottom.

Quick ways to work: type in the *Quick add* box and press enter; tap the circle to tick off (with a buzz and a bounce); swipe **right** to tick/untick, **left** to delete (you need to drag at least half-way across and let go, so a quick flick does nothing); **press and hold** a task for a menu (edit, change priority, remind in 1 hour, save to calendar, delete). Light and dark mode follow the phone's setting.

## Building and installing

1. Install [Android Studio](https://developer.android.com/studio) and open this folder.
2. Plug in the Samsung phone with USB debugging on (Settings → About phone → Software information → tap *Build number* 7 times, then Developer options → USB debugging).
3. Press **Run**.

Or from the command line: `./gradlew assembleRelease`, then install `app/build/outputs/apk/release/app-release.apk`
(copy it to the phone and open it, allowing "Install unknown apps").

Install it on **both** phones to sync. Phone-to-phone sync needs Google Play services, which all Samsung Galaxy phones sold with the Play Store have.

### Versions
Each build sent out gets a new number (`versionCode` and `versionName` in `app/build.gradle.kts`).
You can see which one is installed at the bottom of Settings, or in the phone's
Settings → Apps → Tickit.

| Version | What changed |
|---|---|
| 1.0 | First version |
| 1.1 | Full-screen edit page with Back/Done, ticks stay until the list is finished, "All" tab, symbols, quick add, press-and-hold menu |
| 1.2 | New home page (Top 5 to do + a box for each list), Weekly and Monthly boxes whose ticks reset, swipes need a longer drag |
| 1.3 | New colour themes (Tangerine default, Lagoon, Meadow, Berry, Sky) and 16 list colours, tasks due today/tomorrow pushed to the top ("Coming up"), lots more animation |
| 1.4 | New dark mode: choose Charcoal (default), Midnight or Black in the 🎨 Colours menu |
| 1.5 | Jobs that grow: "Found more to do", steps with progress, Started / More to do labels. Colour wheel for list colours, with saved favourite colours |
| 1.6 | This week / This month cards at the top of the home page. New Progress page: swipe left from Today. Top 5 rows no longer swipe (so the page swipe works); tap the circle to tick |
| 1.7 | List boxes and the This week / This month cards are filled with their own colour. Colour wheel has a Black-to-White slider |
| 1.8 | New logo, loading screen with a tick that draws itself, themed moving backgrounds, time-of-day greeting |
| 1.9 | Paired phones update each other automatically whenever they're near (also with the app closed), with a status dot and "Updated from…" message. Pair once with the code |
| 2.0 | Fix: leaving the Sync page cut the automatic link while the phone still showed "connected", so changes stopped going across. Now the link is checked every 20 seconds and repaired by itself, a ↻ **Sync now** button is on the home page and the Sync page, and opening the app catches up straight away |
| 2.1 | **Pull down** on the home page to refresh and sync. Syncing now only runs while Tickit is open and switches off when you leave, so it uses no battery in the background (no more background sync notification) |
| 2.2 | First-launch setup, **How pushy** reminders with quiet hours, real **calendar connection**, and a Settings page. App is 3 MB instead of 18 MB, saves in the background and redraws far less. Many fixes, including snoozing changing the due date and a notification tap mixing up two tasks while editing |
| 2.3 | **Every day** list, new front page with Today / This week / This month you can tick straight away, and a Top 5 of one-off jobs ranked by importance that says why each one matters |

### Permissions it asks for
- **Notifications**: for reminders.
- **Alarms & reminders**: so reminders arrive on time. Android 14+ may ask you to allow this; tap the banner on the home screen.
- **Nearby devices** (and on older phones, Location): only used to find the other phone when syncing.

## Screenshots

![Main screens](screenshots/1.3_main_screens.png)
![Colour themes](screenshots/1.3_colour_themes.png)
![Dark mode options](screenshots/1.4_dark_mode_options.png)
![Jobs that grow and the colour wheel](screenshots/1.5_steps_and_colour_wheel.png)
![Weekly and monthly at the top, and the Progress page](screenshots/1.6_top_cards_and_progress.png)
![Coloured list boxes and the black-to-white slider](screenshots/1.7_coloured_boxes_and_slider.png)
![New logo and loading screen](screenshots/1.8_logo_and_loading.png)
![Themed backgrounds](screenshots/1.8_themed_backgrounds.png)
![Automatic sync with your paired phone](screenshots/1.9_auto_sync.png)

## Tests

- `./gradlew testDebugUnitTest` runs the logic tests (clashes, needs-attention rules, coming-up order,
  weekly/monthly resets, job steps, sync merging) and checks the screens still match the saved screenshots.
- `./gradlew recordPaparazziDebug` re-renders the screenshots (no phone needed) into `app/src/test/snapshots/images/`.

## Project layout

```
app/src/main/java/com/tickit/app/
  data/     Task & list models, JSON storage, sync merge (newest change wins)
  logic/    Clash detection, "needs attention" rules, calendar, date formatting
  notify/   Notification channels, reminder alarms, daily round-up, restart handling
  sync/     Nearby Connections phone-to-phone sync, file share/import
  ui/       Compose screens: home, task editor, sync, theme
```

![Front page](screenshots/2.3_front_page.png)

![First-launch setup](screenshots/2.2_setup.png)

![Calendar and settings](screenshots/2.2_calendar_and_settings.png)
