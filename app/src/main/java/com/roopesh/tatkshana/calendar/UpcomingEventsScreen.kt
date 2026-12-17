package com.roopesh.tatkshana.calendar

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.roopesh.tatkshana.reminder.ReminderScheduleEngine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class UpcomingRangeScope(val label: String) {
    THIS_MONTH("This Month"),
    NEXT_MONTH("Next Month"),
    FULL_YEAR("Full Year"),
    NEXT_YEAR("Next Year")
}

private fun upcomingEventDisplayTime(event: SyncedCalendarEvent): String {
    if (event.allDay) return "All Day"
    val timeFmt = SimpleDateFormat("hh:mm a", Locale.getDefault())
    val startStr = timeFmt.format(Date(event.startMillis))
    val endStr = if (event.endMillis > event.startMillis) {
        " – ${timeFmt.format(Date(event.endMillis))}"
    } else {
        ""
    }
    return "$startStr$endStr"
}

private fun upcomingEventDateAndTime(event: SyncedCalendarEvent): String {
    val dateFmt = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    val dateStr = dateFmt.format(Date(event.startMillis))
    return "$dateStr • ${upcomingEventDisplayTime(event)}"
}

private fun isEventStillUpcoming(event: SyncedCalendarEvent, nowMillis: Long): Boolean {
    val effectiveEnd = if (event.endMillis > event.startMillis) {
        event.endMillis
    } else if (event.allDay) {
        Calendar.getInstance().apply {
            timeInMillis = event.startMillis
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    } else {
        event.startMillis
    }
    return effectiveEnd >= nowMillis
}

@Composable
fun UpcomingEventsScreen(
    events: List<SyncedCalendarEvent>,
    syncConfig: CalendarSyncConfig,
    upcomingScope: UpcomingRangeScope,
    onUpcomingScopeChange: (UpcomingRangeScope) -> Unit,
    isEventFiltered: (SyncedCalendarEvent) -> Boolean,
    onSyncConfigChanged: (CalendarSyncConfig) -> Unit,
    onSetReminderForEvent: (SyncedCalendarEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val todayCal = remember { Calendar.getInstance() }
    val todayYear = todayCal.get(Calendar.YEAR)
    val todayMonth = todayCal.get(Calendar.MONTH)

    var expandedEventIds by remember { mutableStateOf(setOf<String>()) }

    val nextMonthLabel = remember(todayYear, todayMonth) {
        val cal = Calendar.getInstance().apply {
            set(Calendar.YEAR, todayYear)
            set(Calendar.MONTH, todayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, 1)
        }
        SimpleDateFormat("MMM yyyy", Locale.getDefault()).format(cal.time)
    }

    val upcomingEventsList = remember(events, upcomingScope, todayYear, todayMonth, isEventFiltered) {
        val nowMillis = System.currentTimeMillis()

        val thisMonthEndMillis = Calendar.getInstance().apply {
            set(Calendar.YEAR, todayYear)
            set(Calendar.MONTH, todayMonth)
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val nextMonthEndMillis = Calendar.getInstance().apply {
            set(Calendar.YEAR, todayYear)
            set(Calendar.MONTH, todayMonth)
            set(Calendar.DAY_OF_MONTH, 1)
            add(Calendar.MONTH, 1)
            set(Calendar.DAY_OF_MONTH, getActualMaximum(Calendar.DAY_OF_MONTH))
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val fullYearEndMillis = Calendar.getInstance().apply {
            set(Calendar.YEAR, todayYear)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 31)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val nextYearEndMillis = Calendar.getInstance().apply {
            set(Calendar.YEAR, todayYear + 1)
            set(Calendar.MONTH, Calendar.DECEMBER)
            set(Calendar.DAY_OF_MONTH, 31)
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis

        val rangeCutoffMillis = when (upcomingScope) {
            UpcomingRangeScope.THIS_MONTH -> thisMonthEndMillis
            UpcomingRangeScope.NEXT_MONTH -> nextMonthEndMillis
            UpcomingRangeScope.FULL_YEAR -> fullYearEndMillis
            UpcomingRangeScope.NEXT_YEAR -> nextYearEndMillis
        }

        events
            .filter { ev ->
                isEventStillUpcoming(ev, nowMillis) &&
                        isEventFiltered(ev) &&
                        ev.startMillis <= rangeCutoffMillis
            }
            .sortedBy { it.startMillis }
    }

    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = Color(0xFF161F31)),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFF28354D), RoundedCornerShape(14.dp))
        ) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                items(UpcomingRangeScope.entries) { scope ->
                    val selected = upcomingScope == scope
                    val chipText = when (scope) {
                        UpcomingRangeScope.NEXT_MONTH -> "Next Month ($nextMonthLabel)"
                        UpcomingRangeScope.NEXT_YEAR -> "Next Year (${todayYear + 1})"
                        else -> scope.label
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onUpcomingScopeChange(scope) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF34D399).copy(alpha = 0.22f),
                            selectedLabelColor = Color(0xFF34D399)
                        ),
                        label = {
                            Text(
                                text = chipText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    )
                }
            }
        }

        if (upcomingEventsList.isEmpty()) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF141C2B)),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .border(1.dp, Color(0xFF28354D), RoundedCornerShape(16.dp))
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(20.dp)
                ) {
                    Text(
                        text = "No upcoming events found for ${upcomingScope.label.lowercase()}.",
                        color = Color(0xFF94A3B8),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                items(upcomingEventsList, key = { it.id }) { ev ->
                    val isReminderOn = GoogleCalendarSync.isEventReminderEnabled(context, ev, syncConfig)
                    val isExpanded = ev.id in expandedEventIds
                    val accent = if (!isReminderOn) {
                        Color(0xFF64748B)
                    } else if (ev.isMeetingItem) {
                        Color(0xFFA78BFA)
                    } else {
                        Color(0xFFC084FC)
                    }
                    val autoLead = ReminderScheduleEngine.defaultLeadOptionForEvent(ev)
                    val typeTag = if (ev.isBirthdayItem) "Birthday" else ev.itemKind.label

                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFF161F31)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .animateContentSize()
                            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                            .clickable {
                                expandedEventIds = if (isExpanded) {
                                    expandedEventIds - ev.id
                                } else {
                                    expandedEventIds + ev.id
                                }
                            }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                        Text(
                                            text = ev.title,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFF8FAFC),
                                            maxLines = if (isExpanded) 3 else 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "${upcomingEventDateAndTime(ev)} • $typeTag",
                                        fontSize = 10.sp,
                                        color = accent,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }

                                Spacer(modifier = Modifier.width(6.dp))

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = if (isReminderOn) "Rem On" else "Rem Off",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isReminderOn) Color(0xFF34D399) else Color(0xFF94A3B8)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Switch(
                                        checked = isReminderOn,
                                        onCheckedChange = { turnOn ->
                                            val nextCfg = GoogleCalendarSync.setEventReminderActive(
                                                context = context,
                                                eventId = ev.id,
                                                enabled = turnOn,
                                                event = ev
                                            )
                                            onSyncConfigChanged(nextCfg)
                                            if (turnOn) {
                                                onSetReminderForEvent(ev)
                                            }
                                        },
                                        colors = SwitchDefaults.colors(
                                            checkedThumbColor = Color(0xFF06131C),
                                            checkedTrackColor = Color(0xFF38BDF8)
                                        )
                                    )
                                }
                            }

                            if (!isExpanded) {
                                Text(
                                    text = "Miniature • Tap card for complete details",
                                    fontSize = 10.sp,
                                    color = Color(0xFF64748B)
                                )
                            } else {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(Color(0xFF0F1623))
                                        .border(1.dp, Color(0xFF233046), RoundedCornerShape(10.dp))
                                        .padding(10.dp)
                                ) {
                                    Text(
                                        text = "Reminder Status: ${if (isReminderOn) "ON (${autoLead.title})" else "OFF (toggle switch to set reminder)"}",
                                        fontSize = 11.sp,
                                        color = if (isReminderOn) Color(0xFF60A5FA) else Color(0xFF94A3B8),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    if (ev.meetingHint.isNotBlank()) {
                                        Text(
                                            text = "Platform: ${ev.meetingHint}",
                                            fontSize = 11.sp,
                                            color = Color(0xFFA78BFA)
                                        )
                                    }
                                    if (ev.calendarName.isNotBlank() || ev.accountName.isNotBlank()) {
                                        Text(
                                            text = "Calendar: ${ev.calendarName.ifBlank { ev.accountName }} (${ev.accountName})",
                                            fontSize = 11.sp,
                                            color = Color(0xFF94A3B8)
                                        )
                                    }
                                    if (ev.location.isNotBlank()) {
                                        Text(
                                            text = "Location / Link: ${ev.location}",
                                            fontSize = 12.sp,
                                            color = Color(0xFFE2E8F0)
                                        )
                                    }
                                    if (ev.description.isNotBlank()) {
                                        Text(
                                            text = "Details:\n${ev.description}",
                                            fontSize = 12.sp,
                                            color = Color(0xFFCBD5E1)
                                        )
                                    }
                                    Text(
                                        text = "▲ Tap card to collapse",
                                        fontSize = 10.sp,
                                        color = Color(0xFF38BDF8),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}