package com.tickit.app.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

data class Symbol(val key: String, val label: String, val icon: ImageVector, val color: Color)

/** The picture shown next to each task and list. */
object Symbols {
    val all: List<Symbol> = listOf(
        Symbol("car", "Car", Icons.Rounded.DirectionsCar, Color(0xFF2F80ED)),
        Symbol("shop", "Shopping", Icons.Rounded.ShoppingCart, Color(0xFF16A34A)),
        Symbol("house", "House", Icons.Rounded.Home, Color(0xFFEA580C)),
        Symbol("decorate", "Decorating", Icons.Rounded.FormatPaint, Color(0xFFDB2777)),
        Symbol("repair", "Repairs", Icons.Rounded.Build, Color(0xFF64748B)),
        Symbol("garden", "Garden", Icons.Rounded.LocalFlorist, Color(0xFF65A30D)),
        Symbol("reminder", "Reminder", Icons.Rounded.NotificationsActive, Color(0xFFC2410C)),
        Symbol("money", "Bills & money", Icons.Rounded.Payments, Color(0xFF059669)),
        Symbol("health", "Health", Icons.Rounded.LocalHospital, Color(0xFFDC2626)),
        Symbol("gift", "Gifts & birthdays", Icons.Rounded.CardGiftcard, Color(0xFFC026D3)),
        Symbol("food", "Food", Icons.Rounded.Restaurant, Color(0xFFD97706)),
        Symbol("laundry", "Laundry", Icons.Rounded.LocalLaundryService, Color(0xFF0891B2)),
        Symbol("pets", "Pets", Icons.Rounded.Pets, Color(0xFFA16207)),
        Symbol("call", "Call", Icons.Rounded.Call, Color(0xFF0D9488)),
        Symbol("email", "Email & post", Icons.Rounded.Email, Color(0xFF1D4ED8)),
        Symbol("event", "Appointment", Icons.Rounded.Event, Color(0xFF9333EA)),
        Symbol("travel", "Travel", Icons.Rounded.Flight, Color(0xFF0284C7)),
        Symbol("work", "Work", Icons.Rounded.Work, Color(0xFF475569)),
        Symbol("school", "School", Icons.Rounded.School, Color(0xFFCA8A04)),
        Symbol("fitness", "Fitness", Icons.Rounded.FitnessCenter, Color(0xFFE11D48)),
        Symbol("task", "General", Icons.Rounded.TaskAlt, Color(0xFF0F766E)),
    )

    private val byKey = all.associateBy { it.key }

    fun of(key: String?): Symbol = byKey[key] ?: byKey.getValue("task")
}

/** A coloured circle with the symbol in it. Animates when the symbol changes. */
@Composable
fun SymbolBubble(key: String?, modifier: Modifier = Modifier, size: Dp = 38.dp, faded: Boolean = false) {
    AnimatedContent(
        targetState = Symbols.of(key),
        transitionSpec = { scaleIn(spring(Spring.DampingRatioMediumBouncy)) togetherWith scaleOut() },
        label = "symbol",
        modifier = modifier,
    ) { s ->
        val c = if (faded) s.color.copy(alpha = 0.45f) else s.color
        Box(
            Modifier.size(size).clip(CircleShape).background(c.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(s.icon, s.label, tint = c, modifier = Modifier.size(size * 0.55f))
        }
    }
}
