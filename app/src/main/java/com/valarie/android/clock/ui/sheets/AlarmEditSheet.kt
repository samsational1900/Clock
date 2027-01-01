package com.valarie.android.clock.ui.sheets

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.AutoDelete
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Vibration
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.FilledIconToggleButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePickerSelectionMode
import androidx.compose.material3.TimePickerState
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.valarie.android.clock.core.Alarm
import com.valarie.android.clock.core.formatSentenceCase
import com.valarie.android.clock.data.WeekStart
import com.valarie.android.clock.data.order
import com.valarie.android.clock.ui.rememberDeviceUses24HourFormat
import com.valarie.android.clock.ui.theme.Numerals
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Add and edit are the same sheet.
 *
 * The only difference is whether Delete is offered, so making them two screens would mean
 * maintaining two copies of a time picker, a day row and a ringtone picker to save one boolean.
 * A new alarm arrives as an [Alarm] with `id == 0`, which the view model reads as "insert".
 *
 * ## It fits, and it does not scroll
 *
 * Everything is on one screen. A form that scrolls is a form where you cannot see what you are
 * about to save, and inside a sheet the scroll also fights the drag gesture that closes it.
 * Fitting cost three things: the dial is scaled (see [Scaled]); the section headers are gone,
 * since a row of weekday letters and a ringtone name do not need to be told what they are; and
 * there is no sheet title, because the sheet *is* the thing you tapped, so naming it is redundant.
 *
 * ## Saving
 *
 * Changes are only committed (and inactive alarms enabled) when the user explicitly chooses Save.
 * Dismissing with Back, dragging down, or tapping the scrim closes directly when nothing changed,
 * or keeps the sheet visible and asks whether to save or discard when any field was modified.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AlarmEditSheet(
    initial: Alarm,
    weekStart: WeekStart,
    onDismiss: () -> Unit,
    onSave: (Alarm) -> Unit,
    onDelete: ((Long) -> Unit)?,
) {
    val initialLabel = remember(initial.id, initial.label) { formatSentenceCase(initial.label) }
    val labelState = rememberTextFieldState(initialText = initialLabel)
    var days by remember(initial.id) { mutableStateOf(initial.days) }
    var vibrate by rememberSaveable(initial.id) { mutableStateOf(initial.vibrate) }
    var soundUri by rememberSaveable(initial.id) { mutableStateOf(initial.soundUri) }
    var scheduledEpochDay by rememberSaveable(initial.id) { mutableStateOf(initial.scheduledDateEpochDay) }
    var deleteAfterFiring by rememberSaveable(initial.id) { mutableStateOf(initial.deleteAfterFiring) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showDiscardDialog by remember { mutableStateOf(false) }

    // Preserve the selected time while rebuilding TimePickerState if the device's clock
    // format changes while this sheet is open or while the app resumes from system settings.
    val is24Hour = rememberDeviceUses24HourFormat()
    var pickerHour by remember(initial.id) { mutableIntStateOf(initial.time.hour) }
    var pickerMinute by remember(initial.id) { mutableIntStateOf(initial.time.minute) }
    val timeState = key(is24Hour) {
        rememberTimePickerState(
            initialHour = pickerHour,
            initialMinute = pickerMinute,
            is24Hour = is24Hour,
        )
    }
    LaunchedEffect(timeState.hour, timeState.minute) {
        pickerHour = timeState.hour
        pickerMinute = timeState.minute
    }

    val today = LocalDate.now()
    val initialNormalizedEpochDay = remember(initial.id, initial.scheduledDateEpochDay, today) {
        initial.scheduledDateEpochDay?.let(LocalDate::ofEpochDay)?.takeIf { it.isAfter(today) }?.toEpochDay()
    }
    val currentNormalizedEpochDay = scheduledEpochDay
    ?.let(LocalDate::ofEpochDay)
    ?.takeIf { it.isAfter(today) }
    ?.toEpochDay()
    val hasChanges =
    timeState.hour != initial.time.hour ||
    timeState.minute != initial.time.minute ||
    formatSentenceCase(labelState.text.toString().trim()) != formatSentenceCase(initial.label.trim()) ||
    days != initial.days ||
    vibrate != initial.vibrate ||
    soundUri != initial.soundUri ||
    currentNormalizedEpochDay != initialNormalizedEpochDay ||
    deleteAfterFiring != initial.deleteAfterFiring
    val currentHasChanges by rememberUpdatedState(hasChanges)

    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        confirmValueChange = { target ->
            if (target == SheetValue.Hidden && currentHasChanges) {
                showDiscardDialog = true
                false
            } else {
                true
            }
        },
    )

    /** Saving commits all edits and enables the alarm. */
    fun commitAndClose() {
        val nowToday = LocalDate.now()
        val pickedDate = scheduledEpochDay?.let(LocalDate::ofEpochDay)
        val isFuture = pickedDate != null && pickedDate.isAfter(nowToday)
        onSave(
            initial.copy(
                time = LocalTime.of(timeState.hour, timeState.minute),
                label = formatSentenceCase(labelState.text.toString().trim()),
                days = days,
                enabled = true,
                vibrate = vibrate,
                soundUri = soundUri,
                scheduledDateEpochDay = if (isFuture) pickedDate.toEpochDay() else null,
                deleteAfterFiring = deleteAfterFiring,
            )
        )
        onDismiss()
    }

    /** Dismiss directly if untouched; otherwise keep the sheet open and ask the user. */
    fun requestDismiss() {
        if (hasChanges) {
            showDiscardDialog = true
        } else {
            onDismiss()
        }
    }

    val ringtonePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val picked: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
            } else {
                @Suppress("DEPRECATION")
                result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            }
            // A null pick is "Silent", which is a legitimate choice and must be distinguishable
            // from "unset". Storing the literal string keeps that difference in one nullable field.
            soundUri = picked?.toString() ?: SILENT
        }
    }

    ModalBottomSheet(onDismissRequest = { requestDismiss() }, sheetState = sheetState) {
        Column(
            Modifier
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        ) {

            // The field and the dial are composed separately, rather than letting `TimePicker`
            // draw both.
            //
            // Two reasons. `TimePicker` puts a fixed spacer between its display and its dial that
            // no parameter reaches, and its selector boxes are a hard 96 x 80 dp from
            // `TimeSelectorContainerWidth`/`Height`, which is the wrong shape entirely once the
            // digits inside are half again as wide as they are tall. Building the field means the
            // pills can be sized *by the numerals*, and means there is no gap to remove.
            //
            // The dial is still the library's own `ClockFace`, driven by the same `TimePickerState`
            // through an `AnalogTimePickerState`, so dragging, snapping and the auto-advance from
            // hour to minute are all unchanged.
            WideTimeField(state = timeState)

            // Small, but not nothing: the field's pills and the dial's pill are the same shape in
            // the same colour family, and with them touching they read as one container with a
            // notch in it rather than as a readout above a picker.
            Spacer(Modifier.height(8.dp))
            PillDial(
                state = timeState,
                modifier = Modifier.padding(horizontal = EDGE),
                // Same courtesy the library's dial does: picking an hour moves you on to minutes,
                // because nobody sets an alarm for exactly o'clock and then stops.
                onHourPicked = { timeState.selection = TimePickerSelectionMode.Minute },
            )

            Spacer(Modifier.height(12.dp))
            DayToggles(
                order = weekStart.order(systemFirstDay()),
                selected = days,
                onToggle = { d -> days = if (d in days) days - d else days + d },
            )

            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = EDGE),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val scheduledDate = scheduledEpochDay?.let(LocalDate::ofEpochDay)
                val formattedDate = scheduledDate?.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
                FilledTonalButton(
                    onClick = { showDatePicker = true },
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    modifier = Modifier.weight(1f).height(50.dp),
                ) {
                    Icon(Icons.Outlined.CalendarToday, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (formattedDate != null) "Scheduled on $formattedDate" else "Schedule alarm",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.labelLargeEmphasized,
                    )
                }
                AnimatedVisibility(
                    visible = scheduledDate != null,
                    enter = expandHorizontally(
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        expandFrom = Alignment.End,
                    ) + fadeIn(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()),
                    exit = shrinkHorizontally(
                        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                        shrinkTowards = Alignment.End,
                    ) + fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.width(8.dp))
                        FilledIconToggleButton(
                            checked = false,
                            onCheckedChange = { scheduledEpochDay = null },
                            modifier = Modifier.size(50.dp),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear scheduled date")
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))
            // Card 1: Name input matching the reference card layout with live sentence-case formatting.
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CARD_SHAPE,
                modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = EDGE),
            ) {
                Row(
                    modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingIconBadge(Icons.AutoMirrored.Outlined.Label)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Name",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(2.dp))
                        BasicTextField(
                            state = labelState,
                            inputTransformation = {
                                val current = asCharSequence().toString()
                                val formatted = formatSentenceCase(current)
                                if (formatted != current) {
                                    if (formatted.length == current.length) {
                                        for (i in formatted.indices) {
                                            if (formatted[i] != current[i]) {
                                                replace(i, i + 1, formatted[i].toString())
                                            }
                                        }
                                    } else {
                                        replace(0, length, formatted)
                                    }
                                }
                            },
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = MaterialTheme.typography.titleMedium.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth(),
                            decorator = { inner ->
                                Box {
                                    if (labelState.text.isEmpty()) {
                                        Text(
                                            text = "Alarm name",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                        )
                                    }
                                    inner()
                                }
                            },
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            // Card 2: Sound and Vibration grouped card matching the reference screenshot.
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CARD_SHAPE,
                modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = EDGE),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            ringtonePicker.launch(
                                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Alarm sound")
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                                .putExtra(
                                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                                    soundUri?.takeIf { it != SILENT }?.let(Uri::parse),
                                )
                            )
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingIconBadge(Icons.Outlined.MusicNote)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Sound",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = ringtoneName(soundUri),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(end = 2.dp),
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                    )
                    Row(
                        modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Switch) { vibrate = !vibrate }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SettingIconBadge(Icons.Outlined.Vibration)
                        Spacer(Modifier.width(14.dp))
                        Text(
                            text = "Vibration",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = vibrate,
                            onCheckedChange = { vibrate = it },
                            colors = sheetSwitchColors(),
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            // Card 3: Separate Material toggle card below Sound & Vibration, defaulting to off.
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = CARD_SHAPE,
                modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = EDGE),
            ) {
                Row(
                    modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Switch) { deleteAfterFiring = !deleteAfterFiring }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SettingIconBadge(Icons.Outlined.AutoDelete)
                    Spacer(Modifier.width(14.dp))
                    Text(
                        text = "Delete after alarm goes off",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(8.dp))
                    Switch(
                        checked = deleteAfterFiring,
                        onCheckedChange = { deleteAfterFiring = it },
                        colors = sheetSwitchColors(),
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            // Delete and Save share one expressive button group for existing alarms.
            ButtonGroup(
                overflowIndicator = { menuState -> ButtonGroupDefaults.OverflowIndicator(menuState) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = EDGE),
                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            ) {
                val buttonGroupScope = this
                if (onDelete != null) {
                    customItem(
                        buttonGroupContent = {
                            val interactionSource = remember { MutableInteractionSource() }
                            val itemModifier = buttonGroupScope.run {
                                Modifier.weight(1f).animateWidth(interactionSource)
                            }
                            FilledTonalButton(
                                onClick = { onDelete(initial.id); onDismiss() },
                                interactionSource = interactionSource,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                ),
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                modifier = itemModifier.height(ROW_H),
                            ) {
                                Icon(Icons.Outlined.Delete, contentDescription = "Delete alarm", Modifier.size(20.dp))
                            }
                        },
                        menuContent = {},
                    )
                }
                customItem(
                    buttonGroupContent = {
                        val interactionSource = remember { MutableInteractionSource() }
                        val itemModifier = buttonGroupScope.run {
                            Modifier.weight(1f).animateWidth(interactionSource)
                        }
                        Button(
                            onClick = { commitAndClose() },
                            interactionSource = interactionSource,
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            modifier = itemModifier.height(ROW_H),
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = null, Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Save", style = MaterialTheme.typography.labelLargeEmphasized)
                        }
                    },
                    menuContent = {},
                )
            }
        }
    }

    if (showDatePicker) {
        val initialMillis = (scheduledEpochDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now().plusDays(1))
        .atStartOfDay(ZoneOffset.UTC)
        .toInstant()
        .toEpochMilli()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val picked = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            scheduledEpochDay = if (picked.isAfter(LocalDate.now())) picked.toEpochDay() else null
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("Ok")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Cancel") }
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showDiscardDialog) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false,
            ),
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(24.dp),
                ) {
                    Text("Save changes?", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "You have unsaved changes to this alarm. Do you want to save or discard them?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextButton(
                            onClick = {
                                showDiscardDialog = false
                                onDismiss()
                            },
                        ) {
                            Text("Discard")
                        }
                        TextButton(
                            onClick = {
                                showDiscardDialog = false
                                commitAndClose()
                            },
                        ) {
                            Text("Save")
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = { showDiscardDialog = false },
                        modifier = Modifier.fillMaxWidth().height(ROW_H),
                    ) {
                        Text("Continue editing")
                    }
                }
            }
        }
    }
}

/**
 * Hour and minute as two pills that **hug their digits**.
 *
 * The library's selector is a fixed 96 x 80 dp box, which is portrait, and portrait is the wrong
 * proportion for numerals that are half again as wide as they are tall. These are built from
 * [Numerals], whose box *is* its ink, so the pill is exactly the digits plus a constant padding:
 * short because the cap height is 30 dp, wide because `wdth` 151 makes each digit 1.55 x that.
 * Nothing is guessed and nothing is left over.
 *
 * Tapping a pill sets `TimePickerState.selection`, which is the same public property the library's
 * own display writes, so the dial follows without any wiring between them.
 */
@Composable
private fun WideTimeField(state: TimePickerState) {
    val hour = if (state.is24hour) state.hour else ((state.hour % 12).takeIf { it != 0 } ?: 12)
    val onHour = state.selection == TimePickerSelectionMode.Hour

    Row(
        Modifier.fillMaxWidth().padding(horizontal = EDGE),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FieldPill(
            text = "%02d".format(hour),
            selected = onHour,
            onClick = { state.selection = TimePickerSelectionMode.Hour },
        )
        Text(
            ":",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 6.dp),
        )
        FieldPill(
            text = "%02d".format(state.minute),
            selected = !onHour,
            onClick = { state.selection = TimePickerSelectionMode.Minute },
        )
        if (!state.is24hour) {
            Spacer(Modifier.width(10.dp))
            // AM over PM has to come to exactly the pill's height, gap included, because the two
            // columns sit side by side and any surplus reads as the meridiem being misaligned
            // rather than as a generous gap. Both chip heights are therefore derived from the pill
            // rather than set: whatever the digits' cap height becomes, this follows it.
            Column(verticalArrangement = Arrangement.spacedBy(MERIDIEM_GAP)) {
                MeridiemChip("AM", state.hour < 12) { if (state.hour >= 12) state.hour -= 12 }
                MeridiemChip("PM", state.hour >= 12) { if (state.hour < 12) state.hour += 12 }
            }
        }
    }
}

@Composable
private fun FieldPill(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        shape = CircleShape,
        onClick = onClick,
    ) {
        Box(Modifier.padding(horizontal = 22.dp, vertical = FIELD_PAD_V)) {
            Numerals(
                text = text,
                capHeight = FIELD_CAP,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                width = 151f,
                weight = 460,
            )
        }
    }
}

@Composable
private fun MeridiemChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.height(MERIDIEM_CHIP_H),
        color = if (selected) {
            MaterialTheme.colorScheme.tertiaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
        },
        contentColor = if (selected) {
            MaterialTheme.colorScheme.onTertiaryContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        shape = CircleShape,
        onClick = onClick,
    ) {
        Box(Modifier.padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.labelLargeEmphasized)
        }
    }
}

/** One inset for every row in the sheet, so nothing is a pixel out of line with anything else. */
private val EDGE = 24.dp
private val ROW_H = 56.dp
private val CARD_SHAPE = RoundedCornerShape(24.dp)

@Composable
private fun SettingIconBadge(icon: ImageVector) {
    Box(
        modifier = Modifier
        .size(42.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun sheetSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
    checkedTrackColor = MaterialTheme.colorScheme.secondary,
    checkedBorderColor = MaterialTheme.colorScheme.secondary,
    uncheckedThumbColor = MaterialTheme.colorScheme.outline,
    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
    uncheckedBorderColor = MaterialTheme.colorScheme.outline,
)
private val FIELD_CAP = 30.dp
private val FIELD_PAD_V = 14.dp
/** The digits' ink plus its padding: [FieldPill]'s height, and the one the meridiem must match. */
private val FIELD_PILL_H = FIELD_CAP + FIELD_PAD_V * 2
private val MERIDIEM_GAP = 4.dp
private val MERIDIEM_CHIP_H = (FIELD_PILL_H - MERIDIEM_GAP) / 2

/**
* Digits wider than they are tall.
*
* `wdth` 151 is the top of Google Sans Flex's width axis. Paired with a cap height well under the
* advance it produces numerals that read as *set into* a wide pill rather than dropped into one.
* That is the opposite of the ultra-condensed 25 the alarm grid uses, and deliberately so: the
* grid is a wall of numerals and this is one field.
*/

/** The literal stored for a deliberately silent alarm, as distinct from "never chose one". */
const val SILENT = "silent"

/**
 * How much of the screen a sheet may take.
 *
 * The remainder is what makes it legible as a sheet rather than a screen: you can see what you came
 * from, and dragging down is obviously the way back.
 */
const val SHEET_MAX_FRACTION = 0.88f

@Composable
private fun ringtoneName(uri: String?): String {
    val context = LocalContext.current
    return remember(uri) {
        when {
            uri == null -> "Default"
            uri == SILENT -> "Silent"
            else -> runCatching {
                RingtoneManager.getRingtone(context, Uri.parse(uri))?.getTitle(context)
            }.getOrNull() ?: "Default"
        }
    }
}

/**
 * Seven day toggles.
 *
 * [ToggleButton] is the M3 Expressive control for exactly this case, a persistent on/off whose
 * *shape* changes with state, not only its fill. Its default shape set is the round-to-squircle
 * pair, which is the tactic that makes a selected day readable without relying on colour alone.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayToggles(order: List<DayOfWeek>, selected: Set<DayOfWeek>, onToggle: (DayOfWeek) -> Unit) {
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = EDGE),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
    ) {
        order.forEachIndexed { index, day ->
            val checked = day in selected
            val interactionSource = remember(day) { MutableInteractionSource() }
            val pressed by interactionSource.collectIsPressedAsState()
            val weight by animateFloatAsState(
                targetValue = when {
                    pressed -> 1.32f
                    checked -> 1.18f
                    else -> 1f
                },
                animationSpec = spatialSpec,
                label = "dayWeight-${day.name}",
            )
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                order.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = checked,
                onCheckedChange = { onToggle(day) },
                shapes = shapes,
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                interactionSource = interactionSource,
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.weight(weight).height(52.dp),
            ) {
                Text(
                    day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                )
            }
        }
    }
}

/** The locale's own first day, used when the setting says "system default". */
fun systemFirstDay(): DayOfWeek =
java.time.temporal.WeekFields.of(Locale.getDefault()).firstDayOfWeek
