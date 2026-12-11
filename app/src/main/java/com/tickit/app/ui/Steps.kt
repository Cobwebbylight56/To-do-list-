package com.tickit.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tickit.app.data.JobStatus
import com.tickit.app.data.Step
import com.tickit.app.data.Task
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Jobs that grow: "Found more to do", ticking a job that still has steps open,
 * and the "all steps done" nudge. Shared by the home page and the list pages.
 */
@Stable
class JobUi(
    private val vm: TodoViewModel,
    private val snackbar: SnackbarHostState,
    private val scope: CoroutineScope,
    private val buzz: () -> Unit,
) {
    var finishAsk by mutableStateOf<Task?>(null)
    var foundMore by mutableStateOf<Task?>(null)

    /** True when ticking [t] needs asking first because steps are still open. */
    fun needsAsking(t: Task): Boolean {
        if (!t.done && t.openSteps > 0) { finishAsk = t; return true }
        return false
    }

    fun toggleStep(t: Task, s: Step) {
        vm.repo.toggleStep(t.id, s.id)
        if (!s.done && !t.done && t.openSteps == 1) {
            // That was the last one: offer to tick the whole job, but don't do it for them.
            buzz()
            scope.launch {
                snackbar.currentSnackbarData?.dismiss()
                val r = snackbar.showSnackbar("All steps done. Tick off \"${t.title}\"?", "Tick off", duration = SnackbarDuration.Long)
                if (r == SnackbarResult.ActionPerformed) vm.repo.setDone(t.id, true)
            }
        }
    }

    fun addSteps(t: Task, lines: List<String>) {
        val clean = lines.map { it.trim() }.filter { it.isNotEmpty() }
        if (clean.isEmpty()) return
        vm.repo.addSteps(t.id, clean)
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar("Added ${clean.size} step${if (clean.size == 1) "" else "s"} to \"${t.title}\"", duration = SnackbarDuration.Short)
        }
    }

    fun setStarted(t: Task) = vm.repo.setStarted(t.id)

    fun finishAll(t: Task) { buzz(); vm.repo.finishAll(t.id) }
}

@Composable
fun rememberJobUi(vm: TodoViewModel, snackbar: SnackbarHostState, scope: CoroutineScope, buzz: () -> Unit): JobUi {
    val latestBuzz by rememberUpdatedState(buzz)
    return remember(vm, snackbar) { JobUi(vm, snackbar, scope) { latestBuzz() } }
}

/** The two dialogs. [onFinished] runs after "Tick all off". */
@Composable
fun JobDialogs(ui: JobUi, onFinished: (Task) -> Unit = {}) {
    ui.finishAsk?.let { t ->
        AlertDialog(
            onDismissRequest = { ui.finishAsk = null },
            icon = { Icon(Icons.Rounded.Checklist, null) },
            title = { Text("${t.openSteps} step${if (t.openSteps == 1) "" else "s"} still to do") },
            text = { Text("Tick them all off too?") },
            confirmButton = { Button(onClick = { ui.finishAsk = null; ui.finishAll(t); onFinished(t) }) { Text("Tick all off") } },
            dismissButton = { TextButton(onClick = { ui.finishAsk = null }) { Text("Cancel") } },
        )
    }
    ui.foundMore?.let { t ->
        FoundMoreDialog(t, onDismiss = { ui.foundMore = null }, onAdd = { ui.foundMore = null; ui.addSteps(t, it) })
    }
}

@Composable
fun FoundMoreDialog(task: Task, onDismiss: () -> Unit, onAdd: (List<String>) -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
        title = { Text("Found more to do?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("What else needs doing for \"${task.title}\"? Put each job on its own line.")
                OutlinedTextField(
                    value = text, onValueChange = { text = it },
                    placeholder = { Text("e.g. Buy a new pipe\nCall a plumber") },
                    minLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = { Button(onClick = { onAdd(text.lines()) }, enabled = text.isNotBlank()) { Text("Add") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** "Started" / "More to do" chip for the task card. Nothing for a plain task. */
@Composable
fun JobStatusChip(task: Task) {
    val (bg, fg, icon) = when (task.status) {
        JobStatus.STARTED -> Triple(MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer, Icons.Rounded.Build)
        JobStatus.MORE_TO_DO -> Triple(MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer, Icons.Rounded.AddTask)
        else -> return
    }
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(bg).padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, Modifier.size(13.dp), tint = fg)
        Spacer(Modifier.width(3.dp))
        Text(task.status.label, style = MaterialTheme.typography.labelMedium, color = fg)
    }
}

/**
 * Under the card: progress bar, "2/5 steps", and (tap to open) the steps themselves
 * with ticks and a "Found more to do" button.
 */
@Composable
fun CardSteps(task: Task, color: Color, jobs: JobUi?) {
    if (task.steps.isEmpty() || task.done) return
    var open by rememberSaveable(task.id) { mutableStateOf(task.status == JobStatus.MORE_TO_DO) }
    val progress by animateFloatAsState(task.stepsDone.toFloat() / task.steps.size, spring(stiffness = Spring.StiffnessLow), label = "steps")
    Column(Modifier.padding(top = 6.dp)) {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClickLabel = if (open) "Hide steps" else "Show steps") { open = !open }
                .semantics { contentDescription = "${task.status.label}, ${task.stepsDone} of ${task.steps.size} steps done" }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            JobStatusChip(task)
            if (task.status == JobStatus.STARTED || task.status == JobStatus.MORE_TO_DO) Spacer(Modifier.width(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                color = color, trackColor = color.copy(alpha = 0.18f), strokeCap = StrokeCap.Round,
                modifier = Modifier.weight(1f).height(5.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text("${task.stepsDone}/${task.steps.size} steps", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val turn by animateFloatAsState(if (open) 180f else 0f, label = "chev")
            Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp).rotate(turn), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column {
                task.steps.forEach { s ->
                    StepLine(s, color, onToggle = { jobs?.toggleStep(task, s) })
                }
                if (jobs != null) {
                    TextButton(onClick = { jobs.foundMore = task }, contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Found more to do")
                    }
                }
            }
        }
    }
}

@Composable
private fun StepLine(s: Step, color: Color, onToggle: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(8.dp))
            .clickable(role = Role.Checkbox, onClickLabel = if (s.done) "Untick step" else "Tick step") { onToggle() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SmallTick(s.done, color, 22.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            s.text, style = MaterialTheme.typography.bodyMedium,
            textDecoration = if (s.done) TextDecoration.LineThrough else null,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (s.done) 0.5f else 1f),
            modifier = Modifier.weight(1f),
        )
        if (s.addedLater && !s.done) {
            Text("Found later", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

/** A small round tick that pops when ticked. */
@Composable
fun SmallTick(checked: Boolean, color: Color, size: Dp) {
    val scale by animateFloatAsState(if (checked) 1f else 0.9f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium), label = "tick")
    val fill by animateColorAsState(if (checked) color else Color.Transparent, label = "fill")
    Box(
        Modifier.size(size).scale(scale).clip(CircleShape).background(fill).border(2.dp, color, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) Icon(Icons.Rounded.Check, null, Modifier.size(size * 0.7f), tint = Color.White)
    }
}

/** Steps section of the full editor. Works on a local copy, saved with the task. */
@Composable
fun EditorSteps(steps: MutableList<Step>, color: Color, editing: Boolean) {
    var newStep by remember { mutableStateOf("") }
    fun add() {
        val t = newStep.trim()
        if (t.isEmpty()) return
        steps += Step(text = t, addedLater = editing)
        newStep = ""
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.toList().forEachIndexed { i, s ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .clickable(role = Role.Checkbox, onClickLabel = if (s.done) "Untick step" else "Tick step") { steps[i] = s.copy(done = !s.done) },
                    contentAlignment = Alignment.Center,
                ) { SmallTick(s.done, color, 24.dp) }
                Column(Modifier.weight(1f)) {
                    BasicTextField(
                        value = s.text, onValueChange = { steps[i] = s.copy(text = it) },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (s.done) 0.5f else 1f),
                            textDecoration = if (s.done) TextDecoration.LineThrough else null,
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (s.addedLater) Text("Found later", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
                IconButton(onClick = { steps.removeAt(i) }) {
                    Icon(Icons.Rounded.Close, "Remove step", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        OutlinedTextField(
            value = newStep, onValueChange = { newStep = it },
            placeholder = { Text(if (steps.isEmpty()) "Add a step (optional)" else "Add a step") },
            leadingIcon = { Icon(Icons.Rounded.Add, null) },
            trailingIcon = { if (newStep.isNotBlank()) IconButton(onClick = ::add) { Icon(Icons.Rounded.Check, "Add step") } },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { add() }),
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
        )
    }
}
