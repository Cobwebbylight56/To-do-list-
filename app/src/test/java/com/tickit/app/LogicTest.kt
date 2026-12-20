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
        val order = listOf(undatedUrgent, nextWeekUrgent, tomorrowSomeday, overdue).sortedWith(Attention.topOrder(n)).map { it.id }
        assertEquals(listOf("o", "t", "w", "u"), order) // same priority: a dated task comes before an undated one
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
}
