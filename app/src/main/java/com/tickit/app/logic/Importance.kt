package com.tickit.app.logic

import com.tickit.app.data.Impact
import com.tickit.app.data.Priority
import com.tickit.app.data.Repeat
import com.tickit.app.data.Task

/**
 * Works out which one-off jobs matter most, so the front page can put them in order and say why.
 * Everyday, weekly and monthly jobs have their own place and never crowd these out.
 */
object Importance {
    private const val DAY = 86_400_000L

    /** First match wins, so "pay the gas bill" is about money and "gas smell" about safety. */
    private val words: List<Pair<Impact, List<String>>> = listOf(
        Impact.HEALTH to listOf("doctor", "doctors", "gp", "dentist", "prescription", "hospital", "medicine", "meds", "tablets", "vaccine", "jab", "optician", "vet"),
        Impact.MONEY to listOf("bill", "bills", "pay", "tax", "mot", "insurance", "rent", "mortgage", "renew", "invoice", "fine", "refund"),
        Impact.SAFETY to listOf(
            "cctv", "camera", "cameras", "security", "lock", "locks", "alarm", "alarms", "burglar", "smoke", "carbon monoxide", "gas",
            "electrics", "wiring", "socket", "fuse box", "fire", "brakes", "handrail", "banister", "gate", "fence",
        ),
        Impact.DAMAGE to listOf(
            "gutter", "gutters", "guttering", "roof", "leak", "leaks", "leaky", "leaking", "drip", "dripping", "damp", "mould", "mold", "rot", "rotten",
            "pipe", "pipes", "boiler", "drain", "drains", "blocked", "flood", "crack", "cracks", "cracked", "chimney", "rust", "subsidence", "sealant",
        ),
    )

    fun guess(title: String): Impact {
        val text = IconGuess.normalise(title)
        return words.firstOrNull { (_, list) -> list.any { text.contains(" $it ") } }?.first ?: Impact.NONE
    }

    /** What the person chose, or a guess from the title. */
    fun of(t: Task): Impact = t.impact ?: guess(t.title)

    /** Higher = see to it sooner. */
    fun score(t: Task, now: Long): Int {
        val impact = of(t)
        val asked = when (t.priority) { Priority.URGENT -> 40; Priority.SOON -> 25; Priority.CAN_WAIT -> 10; Priority.SOMEDAY -> 0 }
        val matters = when (impact) { Impact.SAFETY, Impact.HEALTH -> 40; Impact.DAMAGE -> 35; Impact.MONEY -> 25; Impact.NONE -> 0 }
        // Overdue, today and tomorrow (snoozed ones wait their turn).
        val due = when {
            t.dueAt == null || (t.snoozedUntil ?: 0L) > now -> 0
            t.dueAt <= now -> 60
            Attention.isComingUp(t, now) -> if (t.dueAt < now + DAY) 50 else 40
            t.dueAt < now + 7 * DAY -> 10
            else -> 0
        }
        // The longer something harmful is left, the further up it creeps.
        val waited = ((now - t.createdAt).coerceAtLeast(0) / DAY).toInt()
        val creep = if (impact == Impact.NONE) (waited / 7).coerceAtMost(5) else (waited / 3).coerceAtMost(15)
        return asked + matters + due + creep
    }

    /** "Gets worse if left · overdue · waiting 3 weeks": why a job is where it is. */
    fun explain(t: Task, now: Long): String {
        val days = ((now - t.createdAt).coerceAtLeast(0) / DAY).toInt()
        return listOfNotNull(
            t.why.ifBlank { null },
            of(t).takeIf { it != Impact.NONE }?.label,
            when {
                t.dueAt == null -> null
                t.dueAt <= now -> "overdue"
                Attention.isComingUp(t, now) || t.dueAt < now + 7 * DAY -> "due ${Format.whenLabel(t.dueAt, now)}"
                else -> null
            },
            "marked ${t.priority.label}",
            when { days >= 14 -> "waiting ${days / 7} weeks"; days >= 2 -> "waiting $days days"; else -> null },
        ).joinToString(" · ")
    }

    /** One-off jobs: overdue, today and tomorrow first, then by how much they matter. Those in [keep] stay in place after being ticked. */
    fun top(tasks: List<Task>, now: Long, count: Int, keep: Collection<String> = emptyList()): List<Task> {
        var open = 0
        return tasks.filter { it.repeat == Repeat.NONE && (!it.done || it.id in keep) }
            .sortedWith(compareBy<Task>({ !(Attention.isComingUp(it, now) && (it.snoozedUntil ?: 0L) <= now) }, { -score(it, now) }, { it.dueAt ?: Long.MAX_VALUE }, { it.createdAt }))
            .takeWhile { t -> (open < count).also { if (it && !t.done) open++ } }
    }
}
