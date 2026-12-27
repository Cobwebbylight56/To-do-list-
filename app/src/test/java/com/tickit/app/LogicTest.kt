package com.tickit.app

import com.tickit.app.data.Merge
import com.tickit.app.data.Priority
import com.tickit.app.data.Task
import com.tickit.app.data.TodoData
import com.tickit.app.logic.Attention
import com.tickit.app.logic.AttentionReason
import com.tickit.app.logic.Clashes
import com.tickit.app.logic.IconGuess
import com.tickit.app.logic.Repeats
import com.tickit.app.data.Repeat
import com.tickit.app.data.Step
import com.tickit.app.data.JobStatus
import com.tickit.app.data.TodoRepository
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LogicTest {
    private val min = 60_000L
    private val hour = 60 * min
    private val day = 24 * hour
    private val now = 1_800_000_000_000L

    private fun task(id: String, dueIn: Long?, dur: Int = 30, p: Priority = Priority.SOON, remind: Int? = 0, checkedAgo: Long = 0, updated: Long = now) =
        Task(id = id, listId = "main", title = id, priority = p, dueAt = dueIn?.let { now + it }, durationMinutes = dur,
            remindBeforeMinutes = remind, lastCheckedAt = now - checkedAgo, updatedAt = updated, createdAt = now)

    @Test fun overlappingSlotsClash() {
        val a = task("a", hour, dur = 60)
        val b = task("b", hour + 30 * min, dur = 30)
        assertTrue(Clashes.overlaps(a, b))
        assertEquals(1, Clashes.findAll(listOf(a, b), now).size)
    }

    @Test fun backToBackDoesNotClash() {
        val a = task("a", hour, dur = 30, remind = 30)
        val b = task("b", hour + 30 * min, dur = 30, remind = 0)
        // Slots touch but do not overlap, and the reminders are an hour apart.
        assertFalse(Clashes.overlaps(a, b))
    }

    @Test fun remindersAtSameTimeClash() {
        val a = task("a", 2 * hour, dur = 15, remind = 60) // reminder at +1h
        val b = task("b", hour + 5 * min, dur = 15, remind = 0) // reminder at +1h05
        assertTrue(Clashes.overlaps(a, b))
    }

    @Test fun doneTasksNeverClash() {
        val a = task("a", hour).copy(done = true)
        val b = task("b", hour)
        assertTrue(Clashes.findAll(listOf(a, b), now).isEmpty())
    }

    @Test fun attentionReasons() {
        assertEquals(AttentionReason.OVERDUE, Attention.reasonFor(task("o", -hour), now))
        assertEquals(AttentionReason.DUE_SOON, Attention.reasonFor(task("s", hour), now))
        assertEquals(AttentionReason.NOT_CHECKED, Attention.reasonFor(task("u", null, p = Priority.URGENT, checkedAgo = 2 * day), now))
        assertNull(Attention.reasonFor(task("w", null, p = Priority.CAN_WAIT, checkedAgo = 2 * day), now))
        assertNull(Attention.reasonFor(task("snoozed", -hour).copy(snoozedUntil = now + hour), now))
    }

    @Test fun mergeKeepsNewestAndAddsMissing() {
        val shared = task("x", null, updated = now)
        val phoneA = TodoData(tasks = listOf(shared.copy(title = "old"), task("onlyA", null)))
        val phoneB = TodoData(tasks = listOf(shared.copy(title = "new", updatedAt = now + 1), task("onlyB", null)))
        val merged = Merge.merge(phoneA, phoneB)
        assertEquals(setOf("x", "onlyA", "onlyB"), merged.tasks.map { it.id }.toSet())
        assertEquals("new", merged.tasks.first { it.id == "x" }.title)
        // Same result whichever phone merges, and merging again changes nothing.
        assertEquals(merged.tasks.toSet(), Merge.merge(phoneB, phoneA).tasks.toSet())
        assertEquals(merged.tasks.toSet(), Merge.merge(merged, phoneB).tasks.toSet())
    }

    @Test fun deletionsTravel() {
        val t = task("x", null, updated = now)
        val a = TodoData(tasks = listOf(t))
        val b = TodoData(tasks = listOf(t.copy(deleted = true, updatedAt = now + 5)))
        assertTrue(Merge.merge(a, b).tasks.single().deleted)
    }

    @Test fun symbolsAreGuessedFromTitles() {
        assertEquals("car", IconGuess.guess("Book MOT for the car"))
        assertEquals("shop", IconGuess.guess("Buy milk"))
        assertEquals("decorate", IconGuess.guess("Paint the hallway"))
        assertEquals("house", IconGuess.guess("Clean the kitchen"))
        assertEquals("pets", IconGuess.guess("Walk the dog"))
        assertEquals("health", IconGuess.guess("Pick up prescription"))
        assertEquals("money", IconGuess.guess("Pay the electric bill"))
        assertEquals("reminder", IconGuess.guess("Remember to smile"))
        assertEquals("task", IconGuess.guess("Something else"))
    }

    @Test fun archivedTasksAreNotActive() {
        val t = task("a", hour).copy(done = true, archived = true)
        assertFalse(t.isActive)
        assertTrue(TodoData(tasks = listOf(t)).currentTasks.isEmpty())
    }

    private fun at(y: Int, m: Int, d: Int, h: Int = 12) = Calendar.getInstance().apply { clear(); set(y, m - 1, d, h, 0) }.timeInMillis

    @Test fun weeklyTicksResetOnMonday() {
        val sat = at(2026, 12, 5)   // Saturday
        val sun = at(2026, 12, 6)   // Sunday, same week
        val mon = at(2026, 12, 7)   // Monday, new week
        val bins = Task(listId = "main", title = "Bins", repeat = Repeat.WEEKLY, done = true, doneAt = sat)
        assertNull(Repeats.refresh(bins, sun))           // still this week: stays ticked
        val reset = Repeats.refresh(bins, mon)!!
        assertFalse(reset.done)
        assertNull(reset.doneAt)
        assertEquals(at(2026, 12, 14, 0), Repeats.nextReset(Repeat.WEEKLY, mon))
    }

    @Test fun monthlyTicksResetOnTheFirst() {
        val rent = Task(listId = "main", title = "Rent", repeat = Repeat.MONTHLY, done = true, doneAt = at(2026, 11, 3),
            dueAt = at(2026, 11, 3, 9))
        assertNull(Repeats.refresh(rent, at(2026, 11, 30)))
        val reset = Repeats.refresh(rent, at(2026, 12, 1))!!
        assertFalse(reset.done)
        assertEquals(at(2026, 12, 3, 9), reset.dueAt)    // due date moves on a month
    }

    @Test fun oneOffTasksNeverReset() {
        val t = Task(listId = "main", title = "x", done = true, doneAt = at(2026, 1, 1))
        assertNull(Repeats.refresh(t, at(2026, 12, 7)))
    }

    @Test fun dueSoonGoesToTheTop() {
        val n = at(2026, 12, 7, 15)
        val undatedUrgent = Task(id = "u", listId = "main", title = "u", priority = Priority.URGENT, createdAt = 0)
        val tomorrowSomeday = Task(id = "t", listId = "main", title = "t", priority = Priority.SOMEDAY, dueAt = at(2026, 12, 8, 21), createdAt = 0)
        val nextWeekUrgent = Task(id = "w", listId = "main", title = "w", priority = Priority.URGENT, dueAt = at(2026, 12, 14), createdAt = 0)
        val overdue = Task(id = "o", listId = "main", title = "o", priority = Priority.CAN_WAIT, dueAt = at(2026, 12, 7, 9), createdAt = 0)
        assertTrue(Attention.isComingUp(tomorrowSomeday, n))
        assertFalse(Attention.isComingUp(nextWeekUrgent, n))
        val order = listOf(undatedUrgent, nextWeekUrgent, tomorrowSomeday, overdue).let { com.tickit.app.logic.Importance.top(it, n, 5) }.map { it.id }
        assertEquals(listOf("o", "t", "w", "u"), order) // close dates always come first
    }

    private fun repoWith(vararg tasks: Task): TodoRepository {
        val f = java.io.File.createTempFile("tickit-test", ".json").apply { delete() }
        return TodoRepository(f).apply { update { TodoData(tasks = tasks.toList()) } }
    }

    @Test fun jobStatusFollowsTheSteps() {
        val t = Task(listId = "main", title = "Fix tap")
        assertEquals(JobStatus.TO_DO, t.status)
        assertEquals(JobStatus.STARTED, t.copy(started = true).status)
        assertEquals(JobStatus.STARTED, t.copy(steps = listOf(Step(text = "a", done = true), Step(text = "b"))).status)
        assertEquals(JobStatus.MORE_TO_DO, t.copy(steps = listOf(Step(text = "a", done = true), Step(text = "b", addedLater = true))).status)
        assertEquals(JobStatus.DONE, t.copy(done = true, steps = listOf(Step(text = "b", addedLater = true))).status)
    }

    @Test fun foundMoreToDoReopensAFinishedJob() {
        val repo = repoWith(Task(id = "x", listId = "main", title = "Fix tap", done = true, doneAt = 1, archived = true))
        repo.addSteps("x", listOf("Buy washer", "  ", "Call plumber "))
        val t = repo.task("x")!!
        assertFalse(t.done); assertFalse(t.archived); assertTrue(t.started)
        assertEquals(listOf("Buy washer", "Call plumber"), t.steps.map { it.text })
        assertTrue(t.steps.all { it.addedLater })
        assertEquals(JobStatus.MORE_TO_DO, t.status)
    }

    @Test fun tickingStepsAndFinishingAll() {
        val repo = repoWith(Task(id = "x", listId = "main", title = "Paint", steps = listOf(Step(id = "a", text = "Buy paint"), Step(id = "b", text = "Paint"))))
        repo.toggleStep("x", "a")
        repo.toggleStep("x", "b")
        assertFalse("ticking every step doesn't tick the job for you", repo.task("x")!!.done)
        repo.finishAll("x")
        assertTrue(repo.task("x")!!.done)
        repo.toggleStep("x", "b") // unticking a step re-opens the job
        val t = repo.task("x")!!
        assertFalse(t.done); assertEquals(1, t.openSteps)
    }

    @Test fun weeklyResetDropsSurprisesAndUnticksSteps() {
        val bins = Task(listId = "main", title = "Bins", repeat = Repeat.WEEKLY, done = true, doneAt = at(2026, 12, 8), started = true,
            steps = listOf(Step(text = "Recycling", done = true), Step(text = "Bin bag split", addedLater = true, done = true)))
        val reset = Repeats.refresh(bins, at(2026, 12, 14, 8))!!
        assertEquals(listOf("Recycling"), reset.steps.map { it.text })
        assertFalse(reset.steps.single().done)
        assertFalse(reset.started)
    }

    @Test fun oldSavedDataWithoutStepsStillLoads() {
        val old = """{"lists":[],"tasks":[{"id":"1","listId":"main","title":"Old task"}]}"""
        val repo = repoWith()
        val t = repo.parse(old).tasks.single()
        assertTrue(t.steps.isEmpty()); assertFalse(t.started)
    }

    @Test fun syncEnvelopeRoundTripAndOldFormat() {
        val data = TodoData(tasks = listOf(Task(id = "a", listId = "main", title = "Milk")))
        val env = com.tickit.app.sync.SyncEnvelope(deviceId = "p1", name = "Galaxy", pairKey = "k", data = data)
        val back = com.tickit.app.sync.SyncWire.decode(com.tickit.app.sync.SyncWire.encode(env))!!
        assertEquals("p1", back.deviceId); assertEquals("Milk", back.data.tasks.single().title)
        // A phone still on an older version sends just the list.
        val old = repoWith(Task(id = "b", listId = "main", title = "Bread")).exportJson().toByteArray()
        assertEquals("Bread", com.tickit.app.sync.SyncWire.decode(old)!!.data.tasks.single().title)
        assertNull(com.tickit.app.sync.SyncWire.decode("not json".toByteArray()))
    }

    @Test fun bothPhonesAgreeOnThePairingKey() {
        val w = com.tickit.app.sync.SyncWire
        assertEquals(w.agreedKey("aaa", "keyA", "bbb", "keyB"), w.agreedKey("bbb", "keyB", "aaa", "keyA"))
    }

    @Test fun handshakeOnlyPassesWithTheRightKeyAndConnection() {
        val w = com.tickit.app.sync.SyncWire
        val token = byteArrayOf(1, 2, 3, 4)
        // Phone B proves itself; phone A checks it with its own copy of the key.
        val sentByB = w.authMac("secret", token, "nonceB", "nonceA", "B")
        assertTrue(w.macOk(w.authMac("secret", token, "nonceA", "nonceB", "B"), sentByB))
        assertFalse("wrong key", w.macOk(w.authMac("other", token, "nonceA", "nonceB", "B"), sentByB))
        assertFalse("another connection", w.macOk(w.authMac("secret", byteArrayOf(9), "nonceA", "nonceB", "B"), sentByB))
        assertFalse("replayed as the other phone", w.macOk(w.authMac("secret", token, "nonceA", "nonceB", "A"), sentByB))
        assertFalse(w.macOk("x", null))
    }

    @Test fun autoSyncSettlesWithoutPingPong() {
        // Each phone has something the other doesn't, plus one task both edited.
        val phoneA = repoWith(Task(id = "1", listId = "main", title = "Only on A", updatedAt = 10),
            Task(id = "s", listId = "main", title = "Shared (old)", updatedAt = 10))
        val phoneB = repoWith(Task(id = "2", listId = "main", title = "Only on B", updatedAt = 10),
            Task(id = "s", listId = "main", title = "Shared (new)", updatedAt = 20))
        val w = com.tickit.app.sync.SyncWire
        var sends = 0
        // A sends; B merges and replies only if it has something A lacks; and so on.
        var from = phoneA; var to = phoneB
        var outgoing = from.data.value
        while (sends < 10) {
            sends++
            to.mergeIn(outgoing)
            if (w.fingerprint(to.data.value) == w.fingerprint(outgoing)) break
            outgoing = to.data.value
            val t = from; from = to; to = t
        }
        assertTrue("settled in $sends sends", sends <= 2)
        assertEquals(w.fingerprint(phoneA.data.value), w.fingerprint(phoneB.data.value))
        assertEquals("Shared (new)", phoneA.task("s")!!.title)
        assertEquals(3, phoneA.data.value.tasks.size)
    }

    // ---- Nagging (2.2) ----

    private val loud = com.tickit.app.data.Settings(quietOn = false)
    private fun nag(level: com.tickit.app.data.Pushy, lastNag: Long, at: Long, vararg t: Task, s: com.tickit.app.data.Settings = loud) =
        com.tickit.app.logic.Nag.next(t.toList(), s.copy(pushy = level), lastNag, at)

    @Test fun gentleNeverNags() = assertNull(nag(com.tickit.app.data.Pushy.GENTLE, 0, now, task("a", -hour)))

    @Test fun firmNagsHourlyThenEveryThreeHours() {
        val t = task("a", 0)
        assertEquals(now + hour, nag(com.tickit.app.data.Pushy.FIRM, 0, now + 1, t))
        assertEquals(now + 2 * hour, nag(com.tickit.app.data.Pushy.FIRM, now + hour, now + hour, t))
        assertEquals(now + 6 * hour, nag(com.tickit.app.data.Pushy.FIRM, now + 3 * hour, now + 3 * hour, t))
    }

    @Test fun relentlessNagsEveryTenMinutesThenHalfHourly() {
        val t = task("a", 0)
        var last = 0L; var at = now + 1
        val gaps = (1..8).map { val n = nag(com.tickit.app.data.Pushy.RELENTLESS, last, at, t)!!; val gap = (n - maxOf(last, now)) / min; last = n; at = n; gap }
        assertEquals(listOf(10L, 10L, 10L, 10L, 10L, 10L, 30L, 30L), gaps)
    }

    @Test fun nothingNagsOnceDoneSnoozedOrWithoutReminder() {
        val firm = com.tickit.app.data.Pushy.FIRM
        assertNull(nag(firm, 0, now, task("a", -hour).copy(done = true)))
        assertNull(nag(firm, 0, now, task("a", -hour, remind = null)))
        assertNull(nag(firm, 0, now, task("a", null, p = Priority.CAN_WAIT, checkedAgo = 30 * day)))
        // Snoozed: its own reminder at the end of the snooze, then nags again an hour later.
        assertEquals(now + 2 * hour, nag(firm, now - min, now, task("a", -hour).copy(snoozedUntil = now + hour)))
    }

    @Test fun ignoredDoNowTasksNagEvenWithoutADate() {
        val t = task("a", null, p = Priority.URGENT)
        assertEquals(now + day, nag(com.tickit.app.data.Pushy.FIRM, 0, now, t))
        assertEquals(now + 4 * hour, nag(com.tickit.app.data.Pushy.RELENTLESS, 0, now, t))
    }

    @Test fun manyLateTasksShareOneNag() {
        val firm = com.tickit.app.data.Pushy.FIRM
        val many = (0 until 10).map { task("t$it", -it * 5 * min) }.toTypedArray()
        var last = now; var count = 0
        while (last < now + 6 * hour) { last = nag(firm, last, last, *many)!!; count++ }
        assertTrue("$count nags in 6 hours", count <= 6)
        assertEquals(10, com.tickit.app.logic.Nag.lateTasks(many.toList(), firm, now).size)
    }

    @Test fun quietHoursWaitUntilMorning() {
        val utc = java.time.ZoneId.of("UTC")
        val s = com.tickit.app.data.Settings()
        fun at(d: Int, h: Int, m: Int = 0) = java.time.LocalDateTime.of(2027, 3, d, h, m).atZone(utc).toInstant().toEpochMilli()
        fun shifted(t: Long) = com.tickit.app.logic.Nag.afterQuiet(t, s, utc)
        assertEquals(at(2, 7), shifted(at(1, 23)))
        assertEquals(at(2, 7), shifted(at(2, 3)))
        assertEquals(at(2, 7), shifted(at(2, 7)))
        assertEquals(at(2, 21, 59), shifted(at(2, 21, 59)))
    }

    // ---- Calendar (2.2) ----

    @Test fun calendarFollowsTheTask() {
        val rules = com.tickit.app.calendar.CalendarRules
        val t = task("a", hour)
        fun link(x: Task, id: Long = 5) = com.tickit.app.calendar.EventLink(id, x.dueAt!!, x.durationMinutes, rules.stamp(x))
        val write = com.tickit.app.calendar.CalendarRules.Step.WRITE
        val nothing = com.tickit.app.calendar.CalendarRules.Step.NOTHING
        val remove = com.tickit.app.calendar.CalendarRules.Step.REMOVE
        assertEquals(write, rules.decide(t, null))
        assertEquals(nothing, rules.decide(t, link(t)))
        assertEquals(nothing, rules.decide(t.copy(lastCheckedAt = 1, snoozedUntil = 2, updatedAt = 3), link(t)))
        assertEquals(write, rules.decide(t.copy(done = true), link(t)))
        assertEquals(remove, rules.decide(t.copy(deleted = true), link(t)))
        assertEquals(remove, rules.decide(t.copy(dueAt = null), link(t)))
        assertEquals(nothing, rules.decide(t.copy(done = true), null))
        // Deleted in the calendar: stays away until the task gets a new time.
        assertEquals(nothing, rules.decide(t.copy(title = "x"), link(t, -1)))
        assertEquals(write, rules.decide(t.copy(dueAt = now + 2 * hour), link(t, -1)))
    }

    @Test fun movingTheEventMovesTheTask() {
        val rules = com.tickit.app.calendar.CalendarRules
        val t = task("a", hour)
        val link = com.tickit.app.calendar.EventLink(5, now + hour, 30, rules.stamp(t))
        assertNull(rules.moved(t, link, now + hour, now + hour + 30 * min))
        val m = rules.moved(t, link, now + 3 * hour, now + 4 * hour)!!
        assertEquals(now + 3 * hour, m.dueAt); assertEquals(60, m.durationMinutes)
        // Moved in both places: Tickit's own change wins.
        assertNull(rules.moved(t.copy(dueAt = now + 9 * hour), link, now + 3 * hour, now + 4 * hour))
    }

    // ---- Fixes (2.2) ----

    private fun tempFile() = java.io.File.createTempFile("tickit", ".json").apply { delete(); deleteOnExit() }

    @Test fun snoozingLeavesTheDueTimeAlone() {
        val repo = TodoRepository(tempFile())
        repo.upsertTask(task("a", 5 * day))
        repo.snooze(listOf("a"), 60)
        assertEquals(now + 5 * day, repo.task("a")!!.dueAt)
        val until = repo.task("a")!!.snoozedUntil
        assertTrue(until != null)
        repo.markChecked("a") // opening it doesn't cancel the snooze
        assertEquals(until, repo.task("a")!!.snoozedUntil)
    }

    @Test fun aDamagedFileFallsBackToTheLastGoodCopy() {
        val f = tempFile()
        TodoRepository(f).upsertTask(task("a", null))
        TodoRepository(f) // opening the app keeps a good copy
        f.writeText("{ half a fi")
        assertEquals(listOf("a"), TodoRepository(f).data.value.tasks.map { it.id })
    }

    @Test fun savingNothingNewDoesNothing() {
        val repo = TodoRepository(tempFile())
        repo.upsertTask(task("a", null))
        var saves = 0
        repo.onChanged = { saves++ }
        repo.mergeIn(repo.data.value)
        repo.markChecked("missing")
        assertEquals(0, saves)
    }

    @Test fun quickChangesInTheBackgroundAreAllKept() {
        val f = tempFile()
        val io = java.util.concurrent.Executors.newSingleThreadExecutor()
        val repo = TodoRepository(f, io)
        val threads = (0 until 4).map { n -> Thread { repeat(25) { repo.upsertTask(task("$n-$it", null)) } }.apply { start() } }
        threads.forEach { it.join() }
        io.shutdown(); io.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS)
        assertEquals(100, TodoRepository(f).data.value.tasks.size)
    }

    @Test fun saturdayDoesNotSayTheWeekStartsTomorrow() {
        val sat = Calendar.getInstance().apply { clear(); set(2027, Calendar.MARCH, 6, 5, 0) }.timeInMillis
        assertEquals("Starts again Monday", Repeats.resetLabel(Repeat.WEEKLY, sat))
        assertEquals("Starts again tomorrow", Repeats.resetLabel(Repeat.WEEKLY, sat + day))
    }

    // ---- Every day list and importance (2.3) ----

    @Test fun everydayTicksResetAtMidnight() {
        val t = Task(listId = "main", title = "Wash up", repeat = Repeat.DAILY, done = true, doneAt = at(2026, 12, 7, 23), dueAt = at(2026, 12, 7, 8))
        assertNull(Repeats.refresh(t, at(2026, 12, 7, 23)))
        val next = Repeats.refresh(t, at(2026, 12, 10, 1))!! // phone was off for days
        assertFalse(next.done)
        assertEquals(at(2026, 12, 10, 8), next.dueAt)
        assertEquals(listOf(at(2026, 12, 7, 23)), next.pastDone)
        assertEquals("Starts again tomorrow", Repeats.resetLabel(Repeat.DAILY, at(2026, 12, 7, 9)))
    }

    @Test fun openingTheOtherPhoneLaterDoesNotUndoThisMorningsTick() {
        val yesterday = Task(id = "w", listId = "main", title = "Wash up", repeat = Repeat.DAILY, done = true,
            doneAt = at(2026, 12, 7, 20), updatedAt = at(2026, 12, 7, 20), createdAt = 0, lastCheckedAt = 0)
        val a = repoWith(yesterday); val b = repoWith(yesterday)
        a.refreshRepeating(at(2026, 12, 8, 7))
        a.update { d -> d.copy(tasks = d.tasks.map { it.copy(done = true, doneAt = at(2026, 12, 8, 8), updatedAt = at(2026, 12, 8, 8)) }) }
        b.refreshRepeating(at(2026, 12, 8, 12)) // first opened at lunchtime
        assertTrue(Merge.merge(a.data.value, b.data.value).tasks.single().done)
        // Both resetting on their own gives exactly the same thing, so there's nothing to swap.
        val c = repoWith(yesterday); c.refreshRepeating(at(2026, 12, 8, 9))
        assertEquals(b.data.value.tasks, c.data.value.tasks)
    }

    @Test fun tickitGuessesWhyAJobMatters() {
        val guess = com.tickit.app.logic.Importance::guess
        assertEquals(com.tickit.app.data.Impact.SAFETY, guess("Fit CCTV"))
        assertEquals(com.tickit.app.data.Impact.DAMAGE, guess("Fixing the gutter"))
        assertEquals(com.tickit.app.data.Impact.MONEY, guess("Pay the gas bill"))
        assertEquals(com.tickit.app.data.Impact.HEALTH, guess("Call the dentist"))
        assertEquals(com.tickit.app.data.Impact.NONE, guess("Sort old photos"))
        assertEquals(com.tickit.app.data.Impact.NONE, com.tickit.app.logic.Importance.of(Task(listId = "main", title = "Fit CCTV", impact = com.tickit.app.data.Impact.NONE)))
    }

    @Test fun importantJobsComeBeforeTrivialOnesAndRoutinesStayOut() {
        fun job(id: String, p: Priority = Priority.SOON, due: Long? = null, repeat: Repeat = Repeat.NONE, daysOld: Int = 0) =
            Task(id = id, listId = "main", title = id, priority = p, dueAt = due, repeat = repeat, createdAt = now - daysOld * day)
        val tasks = listOf(
            job("Sort photos"), job("Buy milk", due = now + 6 * hour), job("Fit CCTV", Priority.URGENT), job("Fix the gutter", daysOld = 30),
            job("Wash up", Priority.URGENT, due = now - hour, repeat = Repeat.DAILY), job("Old idea", Priority.SOMEDAY, daysOld = 900), job("Tidy loft"),
        )
        val top = com.tickit.app.logic.Importance.top(tasks, now, 5).map { it.id }
        assertEquals(5, top.size)
        assertFalse("Wash up" in top)
        assertFalse("Old idea" in top)
        assertEquals(setOf("Fit CCTV", "Fix the gutter", "Buy milk"), top.take(3).toSet())
        // A ticked one keeps its place, with five still to do around it.
        val ticked = tasks.map { if (it.id == "Fit CCTV") it.copy(done = true) else it }
        val after = com.tickit.app.logic.Importance.top(ticked, now, 5, listOf("Fit CCTV"))
        assertEquals(top.indexOf("Fit CCTV"), after.indexOfFirst { it.id == "Fit CCTV" })
        assertEquals(5, after.count { !it.done })
    }
}
