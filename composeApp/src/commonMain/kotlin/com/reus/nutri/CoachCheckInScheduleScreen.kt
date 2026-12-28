package com.reus.nutri

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.jan.supabase.auth.auth
import kotlinx.coroutines.launch

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun CoachCheckInScheduleScreen(padding: androidx.compose.foundation.layout.PaddingValues) {
    val coachId = supabase.auth.currentUserOrNull()?.id
    val scope = rememberCoroutineScope()
    var loaded by remember { mutableStateOf<CoachCheckInScheduleDto?>(null) }
    var frequency by remember { mutableStateOf("daily") }
    var interval by remember { mutableStateOf("1") }
    var weekday by remember { mutableStateOf("1") }
    var localTime by remember { mutableStateOf("09:00") }
    var timezone by remember { mutableStateOf("UTC") }
    var anchorDate by remember { mutableStateOf(currentLocalDate()) }
    var name by remember { mutableStateOf("Default check-in schedule") }
    var status by remember { mutableStateOf("Loading schedule…") }
    var saving by remember { mutableStateOf(false) }
    LaunchedEffect(coachId) {
        val schedule = fetchCoachCheckInSchedule()
        loaded = schedule
        schedule?.let {
            name = it.name
            frequency = it.frequency
            interval = it.interval_weeks.toString()
            weekday = (it.weekday ?: 1).toString()
            localTime = it.local_time.take(5)
            timezone = it.timezone
            anchorDate = it.anchor_date
        }
        status = if (schedule == null) "Set the default schedule for your clients." else "Schedule loaded."
    }
    Column(
        Modifier.fillMaxSize().padding(padding).padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Check-in schedule", color = Ink)
        Text("One default schedule applies to linked clients. Configure an IANA timezone such as Europe/Madrid.", color = Muted)
        Card(colors = CardDefaults.cardColors(containerColor = Card)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Schedule name") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                var expanded by remember { mutableStateOf(false) }
                ExposedDropdownMenuBox(expanded, { expanded = it }) {
                    OutlinedTextField(frequency.replace('_', ' '), {}, readOnly = true, label = { Text("Frequency") }, trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) }, modifier = Modifier.menuAnchor().fillMaxWidth())
                    ExposedDropdownMenu(expanded, { expanded = false }) {
                        listOf("daily", "weekly", "every_n_weeks").forEach { option ->
                            DropdownMenuItem(text = { Text(option.replace('_', ' ')) }, onClick = { frequency = option; expanded = false })
                        }
                    }
                }
                if (frequency == "every_n_weeks") OutlinedTextField(interval, { interval = it.filter(Char::isDigit) }, label = { Text("Repeat every N weeks") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                if (frequency != "daily") OutlinedTextField(weekday, { weekday = it.filter(Char::isDigit).take(1) }, label = { Text("ISO weekday (1 Monday – 7 Sunday)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(localTime, { localTime = it }, label = { Text("Local time (HH:mm)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(timezone, { timezone = it }, label = { Text("IANA timezone") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                OutlinedTextField(anchorDate, { anchorDate = it }, label = { Text("Anchor date (YYYY-MM-DD)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Text(status, color = Muted)
                Button(
                    enabled = !saving && coachId != null,
                    onClick = {
                        val schedule = CoachCheckInScheduleDto(
                            coach_id = coachId.orEmpty(), name = name.trim(), frequency = frequency,
                            interval_weeks = interval.toIntOrNull() ?: 0,
                            weekday = if (frequency == "daily") null else weekday.toIntOrNull(),
                            local_time = localTime, timezone = timezone.trim(), anchor_date = anchorDate,
                        )
                        saving = true
                        scope.launch {
                            val saved = upsertCoachCheckInSchedule(schedule)
                            if (saved) loaded = schedule
                            status = if (saved) "Schedule saved." else "Could not save. Check the values and your coach permissions."
                            saving = false
                        }
                    },
                ) { Text(if (saving) "Saving…" else "Save schedule") }
            }
        }
        if (loaded != null) {
            Spacer(Modifier.height(2.dp))
            Text("The default is read by clients through their active coach link. Per-client overrides can be saved by coach roster tools.", color = Muted)
        }
    }
}
