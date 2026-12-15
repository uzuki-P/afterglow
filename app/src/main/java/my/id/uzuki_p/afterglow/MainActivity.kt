package my.id.uzuki_p.afterglow

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import my.id.uzuki_p.afterglow.faces.Face

internal val Bone = Color(0xFFF9F5ED)
internal val Ash = Color(0xFFB8B6C8)
internal val Soot = Color(0xFF272837)

class MainActivity : ComponentActivity() {
    private var resumeTick by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { SettingsScreen(resumeTick) }
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
        AodTriggerService.sync(this)
    }
}

@Composable
private fun fraunces(weight: Int, opsz: Int): FontFamily {
    val ctx = LocalContext.current
    return remember(weight, opsz) {
        FontFamily(
            Font(
                "fonts/Fraunces.ttf", ctx.assets, FontWeight(weight),
                variationSettings = FontVariation.Settings(
                    FontVariation.weight(weight), FontVariation.Setting("opsz", opsz.toFloat()),
                    FontVariation.Setting("SOFT", 100f),
                ),
            ),
        )
    }
}

@Composable
private fun SettingsScreen(resumeTick: Int) {
    val ctx = LocalContext.current
    val prefs = remember { Prefs(ctx) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var showGallery by rememberSaveable { mutableStateOf(false) }
    var shuffle by remember { mutableStateOf(prefs.shuffleSaved) }
    var saved by remember { mutableStateOf(prefs.savedFaces) }
    var filter by rememberSaveable { mutableStateOf(CollectionFilter.All) }
    val facesGrid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    var face by remember { mutableStateOf(prefs.face) }
    var accent by remember { mutableStateOf(prefs.accent) }
    var glow by remember { mutableStateOf(prefs.glow) }
    var loopFaces by remember { mutableStateOf(prefs.loopFaces) }
    var animateMinute by remember { mutableStateOf(prefs.animateMinute) }
    var replayKey by remember { mutableIntStateOf(0) }
    var autoStart by remember { mutableStateOf(prefs.autoStart) }
    var charging by remember { mutableStateOf(prefs.onlyWhileCharging) }
    var notifications by remember { mutableStateOf(prefs.notifications) }
    var displayMode by remember { mutableStateOf(prefs.displayMode) }
    var wakeOnNotification by remember { mutableStateOf(prefs.wakeOnNotification) }
    var lockAfterPeek by remember { mutableStateOf(prefs.lockAfterPeek) }
    var wakeCooldown by remember { mutableStateOf(prefs.wakeCooldown) }
    var smartSeconds by remember { mutableIntStateOf(prefs.smartSeconds) }
    var smartLock by remember { mutableStateOf(prefs.smartLock) }
    var peekOnLock by remember { mutableStateOf(prefs.peekOnLock) }
    var preload by remember { mutableStateOf(prefs.preload) }
    var systemWake by remember { mutableStateOf(prefs.systemWake) }
    var allowSleep by remember { mutableStateOf(prefs.allowSleep) }
    var quietHours by remember { mutableStateOf(prefs.quietHours) }
    var quietStart by remember { mutableIntStateOf(prefs.quietStart) }
    var quietEnd by remember { mutableIntStateOf(prefs.quietEnd) }
    var shiftPixels by remember { mutableStateOf(prefs.shiftPixels) }
    // Bumped whenever the Peek picture changes, so previews redraw.
    var picture by remember { mutableIntStateOf(0) }
    var hasPicture by remember { mutableStateOf(Outline.file(ctx).exists()) }
    var tracing by remember { mutableStateOf(false) }
    var traceError by remember { mutableStateOf<String?>(null) }
    val pickPicture = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            tracing = true; traceError = null
            Thread {
                val err = runCatching { Outline.make(ctx, uri) }.exceptionOrNull()
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    tracing = false
                    if (err != null) traceError = "Couldn't read that picture. Try a PNG or JPEG."
                    hasPicture = Outline.file(ctx).exists()
                    picture++; replayKey++
                }
            }.start()
        }
    }

    // Re-read system permission states whenever we come back from Settings.
    val canOverlay = remember(resumeTick) { Settings.canDrawOverlays(ctx) }
    val canListen = remember(resumeTick) { NotificationWatcher.isGranted(ctx) }
    val canCover = remember(resumeTick) { ScreenCover.isEnabled(ctx) }
    val unrestricted = remember(resumeTick) {
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    }

    val display = fraunces(300, 144)
    val accentColor = Color(accent.color)
    val body = TextStyle(fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 22.sp, color = Bone)
    val note = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = Ash)
    val heading = TextStyle(fontFamily = display, fontSize = 28.sp, lineHeight = 34.sp, color = Bone)
    val night = Color(0xff10111e)
    val pages = listOf("Faces", "Motion", "Display")
    val scrolls = listOf(rememberScrollState(), rememberScrollState(), rememberScrollState())
    fun save(f: Face) {
        saved = if (f in saved) saved - f else saved + f
        prefs.savedFaces = saved
    }
    if (showGallery) {
        androidx.activity.compose.BackHandler { showGallery = false }
        Gallery(face, accent, heading, note, saved, filter,
            facesGrid,
            onFilter = { filter = it }, onSave = ::save, onClose = { showGallery = false },
            onFace = {
                face = it
                prefs.face = it
                showGallery = false
                replayKey++
            })
        return
    }
    androidx.activity.compose.BackHandler(tab != 0) { tab = 0 }
    Column(Modifier.fillMaxSize().background(night).safeDrawingPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text("Afterglow", style = heading.copy(fontSize = 32.sp, lineHeight = 40.sp), modifier = Modifier.weight(1f))
            Box(Modifier.clip(CircleShape).background(Soot).clickable { AodActivity.showNow(ctx) }
                .padding(horizontal = 18.dp, vertical = 13.dp)) {
                Text("Preview", style = body.copy(fontSize = 14.sp, color = accentColor))
            }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val phone = (maxHeight * .49f / 2.1667f).coerceIn(128.dp, 215.dp)
            Column(Modifier.fillMaxSize().verticalScroll(scrolls[tab])) {
                if (tab != 2) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        NightSky(Modifier.matchParentSize().clip(androidx.compose.ui.graphics.RectangleShape))
                        FacePreview(face, accent, glow, Modifier.padding(vertical = 12.dp).width(phone)
                            .border(1.dp, Color(0xff86839a), RoundedCornerShape(24.dp)),
                            corner = 24,
                            replayKey = replayKey, picture = picture, animate = animateMinute, loopFaces = loopFaces)
                        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            for (delta in listOf(-1, 1)) {
                                Box(Modifier.size(48.dp).clip(CircleShape).background(Color.Black.copy(.32f))
                                    .semantics { contentDescription = if (delta < 0) "Previous face" else "Next face" }
                                    .clickable {
                                        face = Face.entries[(face.ordinal + delta + Face.entries.size) % Face.entries.size]
                                        prefs.face = face
                                    }, contentAlignment = Alignment.Center) {
                                    Arrow(delta)
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(face.label, style = heading, modifier = Modifier.weight(1f))
                        SaveButton(face, face in saved, accentColor) { save(face) }
                        Text("Replay", style = body.copy(color = accentColor, fontSize = 14.sp),
                            modifier = Modifier.clip(CircleShape).clickable { replayKey++ }.padding(13.dp))
                    }
                }
                if (tab == 0) {
                    Text(face.blurb,
                        style = note, modifier = Modifier.padding(horizontal = 20.dp).heightIn(min = 44.dp))
                    GalleryButton("Browse faces", "${Face.entries.size} faces", accentColor, body, note,
                        Modifier.padding(horizontal = 20.dp)) { showGallery = true }
                }
                Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                    if (tab == 0) {
                        ToggleRow("Shuffle saved faces", when (saved.size) {
                            0 -> "Tap the heart to add faces. With none saved, the current face stays on."
                            1 -> "Only ${saved.first().label} is saved. Heart another face for variety."
                            else -> "Pick from ${saved.size} saved faces on each wake. Preview shows your current choice."
                        }, shuffle, accentColor, body, note) {
                            shuffle = it
                            prefs.shuffleSaved = it
                        }
                        if (face == Face.Peek) {
                            Text("Who peeks", style = body, modifier = Modifier.padding(top = 24.dp))
                            Text(
                                when {
                                    tracing -> "Tracing your picture…"
                                    traceError != null -> traceError!!
                                    hasPicture -> "Your picture, traced into glowing lines. Its bottom edge sits on the ledge. Remove it to bring back the drawn girl."
                                    else -> "The drawn girl peeks for now. Pick a picture to trace into glowing lines. Art with dark outlines works best, cropped so the subject peeks up from the bottom edge."
                                },
                                style = note,
                            )
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { pickPicture.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                    enabled = !tracing,
                                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black),
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) { Text(if (hasPicture) "Choose another" else "Choose picture", style = body.copy(color = Color.Black)) }
                                if (hasPicture) Button(
                                    onClick = { Outline.clear(ctx); hasPicture = false; picture++; replayKey++ },
                                    enabled = !tracing,
                                    colors = ButtonDefaults.buttonColors(containerColor = Soot, contentColor = Bone),
                                    modifier = Modifier.weight(1f).height(48.dp),
                                ) { Text("Remove picture", style = body, maxLines = 1) }
                            }
                        }

                        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Colour", style = body, modifier = Modifier.weight(1f))
                            Text(accent.label, style = note.copy(color = accentColor))
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Accent.entries.forEach { a ->
                                val selected = a == accent
                                Box(
                                    Modifier.size(48.dp).clip(CircleShape)
                                        .border(1.5.dp, if (selected) Bone else Color.Transparent, CircleShape)
                                        .selectable(selected, role = Role.RadioButton) { accent = a; prefs.accent = a }
                                        .semantics { contentDescription = a.label }.padding(6.dp).clip(CircleShape).background(Color(a.color)),
                                )
                            }
                        }


                        Text("Brightness", style = body, modifier = Modifier.padding(top = 20.dp))
                        Slider(
                            value = glow, onValueChange = { glow = it }, onValueChangeFinished = { prefs.glow = glow },
                            colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor, inactiveTrackColor = Soot),
                        )

                    } else if (tab == 1) {
                        ToggleRow(
                            "Loop animations",
                            if (!loopFaces) "Play each face’s animation once when the clock appears."
                            else if (face.loopMillis > 0) "Keep ${face.label} and other supported faces moving. Uses more battery."
                            else "${face.label} plays once on wake. Supported faces loop and use more battery.",
                            loopFaces, accentColor, body, note,
                        ) { loopFaces = it; prefs.loopFaces = it }
                        ToggleRow(
                            "Animate each minute",
                            if (loopFaces) "Play a short transition on faces that aren’t looping."
                            else "Play a short transition when the minute changes.",
                            animateMinute, accentColor, body, note,
                        ) { animateMinute = it; prefs.animateMinute = it }

                    } else {
                        Text("Wake & sleep", style = heading, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                        ToggleRow(
                            "Show when the screen turns off",
                            if (canOverlay) "Press the power button again to turn it fully off."
                            else "Needs permission to appear over other apps. Tap to allow it.",
                            autoStart && canOverlay, accentColor, body, note,
                        ) { on ->
                            if (on && !canOverlay) {
                                ctx.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${ctx.packageName}")))
                            }
                            if (on && Build.VERSION.SDK_INT >= 33) {
                                (ctx as? ComponentActivity)?.requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
                            }
                            autoStart = on; prefs.autoStart = on
                            AodTriggerService.sync(ctx)
                        }
                        if (autoStart && canOverlay) {
                            ToggleRow(
                                "Hide the lock screen flash",
                                if (canCover) "Covers the lock screen in black until the display is showing. Turn off in Accessibility settings."
                                else "Needs Afterglow turned on under Accessibility. Tap to open it. If the switch is greyed out, allow restricted settings from Afterglow's App info menu first.",
                                canCover, accentColor, body, note,
                            ) { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                        }
                        ChoiceRow(
                            "Display mode",
                            when (displayMode) {
                                DisplayMode.Smart -> "Show the clock briefly on lock, gestures or notifications, depending on your settings."
                                DisplayMode.Always -> "Stays lit until you press the power button again."
                                DisplayMode.TapOnly -> "Tap to show the clock for 10 seconds. Motion sensing stays off."
                                DisplayMode.TapOrRaise -> "Tap or lift the phone to show the clock for 10 seconds."
                            },
                            DisplayMode.entries, displayMode, { it.label }, accentColor, body, note,
                        ) {
                            displayMode = it
                            prefs.displayMode = it
                            AodTriggerService.sync(ctx)
                        }
                        if (displayMode == DisplayMode.Smart) {
                            if (!autoStart || !canOverlay) {
                                Text("Turn on Show when the screen turns off above to start Smart mode.", style = note.copy(color = accentColor))
                            }
                            ToggleRow(
                                "Show clock on lock",
                                "Turn off to let the screen stay dark when you lock the phone or the lock screen times out.",
                                peekOnLock, accentColor, body, note,
                            ) { peekOnLock = it; prefs.peekOnLock = it }
                            ChoiceRow(
                                "Show clock for",
                                "A tap while the clock is visible restarts the timer.",
                                smartDurations, smartSeconds, { "${it}s" }, accentColor, body, note,
                            ) { smartSeconds = it; prefs.smartSeconds = it }
                            if (Build.VERSION.SDK_INT >= 28) {
                                ToggleRow(
                                    "Lock after each peek",
                                    when {
                                        !canCover -> "Enable Afterglow in Accessibility, then turn this on. Otherwise Android uses its usual screen timeout."
                                        !smartLock -> "Use Android’s normal screen timeout unless this is on."
                                        else -> "Lock the phone after ${smartSeconds}s. Double-tap the clock to dismiss it early. Previews never lock."
                                    },
                                    smartLock && canCover, accentColor, body, note,
                                ) { on ->
                                    if (on && !canCover) ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    else { smartLock = on; prefs.smartLock = on }
                                }
                            }
                            Text("Wake hardware", style = body, modifier = Modifier.padding(top = 12.dp))
                            Text(remember(resumeTick) { SmartWake.capability(ctx) }, style = note)
                            ToggleRow(
                                "Use system wake gestures",
                                "Enable raise or double-tap to wake in your phone settings. This can also show the clock when the power button wakes the lock screen.",
                                systemWake, accentColor, body, note,
                            ) { systemWake = it; prefs.systemWake = it; AodTriggerService.sync(ctx) }
                            if (systemWake && !canCover) ToggleRow(
                                "Preload black screen (experimental)",
                                "Prepare a black screen while asleep to reduce lock screen flashes on raise or double-tap. Turn off if waking or unlocking feels slower.",
                                preload, accentColor, body, note,
                            ) { preload = it; prefs.preload = it; AodTriggerService.sync(ctx) }
                        } else if (displayMode == DisplayMode.Always) {
                            ToggleRow(
                                "Shift to prevent burn-in",
                                "Moves everything a few pixels each minute so no pixel stays lit in one place.",
                                shiftPixels, accentColor, body, note,
                            ) { shiftPixels = it; prefs.shiftPixels = it }
                        } else {
                            ToggleRow(
                                "Allow screen sleep",
                                if (allowSleep && lockAfterPeek && canCover) "Gestures stop once the phone locks."
                                else if (allowSleep) "Android can turn the screen off after its normal timeout. Afterglow stops receiving taps and lifts until the next session."
                                else "Keeps the screen powered even when black so gestures keep working.",
                                allowSleep, accentColor, body, note,
                            ) { allowSleep = it; prefs.allowSleep = it }
                            if (allowSleep && Build.VERSION.SDK_INT >= 28) {
                                ToggleRow(
                                    "Lock after 10 seconds",
                                    if (canCover) "Lock the phone after a peek or 10 seconds without a tap or lift. Previews are excluded."
                                    else "Requires Afterglow in Accessibility. Enable it there, then turn this on to lock the phone after each peek.",
                                    lockAfterPeek && canCover, accentColor, body, note,
                                ) { on ->
                                    if (on && !canCover) {
                                        ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                    } else {
                                        lockAfterPeek = on
                                        prefs.lockAfterPeek = on
                                    }
                                }
                            }
                        }
                        ToggleRow("Only while charging", "Otherwise it stays dark below ${prefs.batteryFloor}% battery.", charging, accentColor, body, note) {
                            charging = it; prefs.onlyWhileCharging = it
                        }
                        ToggleRow(
                            "Quiet hours", "Pause automatic display and notification wakes during these hours.",
                            quietHours, accentColor, body, note,
                        ) { quietHours = it; prefs.quietHours = it }
                        if (quietHours) {
                            fun pick(minutes: Int, save: (Int) -> Unit) {
                                android.app.TimePickerDialog(ctx, { _, h, m -> save(h * 60 + m) },
                                    minutes / 60, minutes % 60, android.text.format.DateFormat.is24HourFormat(ctx)).show()
                            }
                            fun time(minutes: Int) = "%02d:%02d".format(minutes / 60, minutes % 60)
                            LinkRow("Start", time(quietStart), body, note) {
                                pick(quietStart) { quietStart = it; prefs.quietStart = it }
                            }
                            LinkRow("End", time(quietEnd), body, note) {
                                pick(quietEnd) { quietEnd = it; prefs.quietEnd = it }
                            }
                            if (quietStart == quietEnd) Text("Matching times pause the display all day.", style = note)
                        }
                        Text("Notifications", style = heading, modifier = Modifier.padding(top = 24.dp))
                        ToggleRow(
                            "Wake for notifications",
                            if (canListen) "Lights up for a moment when something new arrives while the screen is dark."
                            else "Needs notification access. Tap to allow it.",
                            wakeOnNotification && canListen, accentColor, body, note,
                        ) { on ->
                            if (on && !canListen) ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            wakeOnNotification = on; prefs.wakeOnNotification = on
                        }
                        if (wakeOnNotification && canListen) {
                            ToggleRow(
                                "Notification cooldown",
                                "Wake the clock at most once per minute. New notifications still appear while it’s visible.",
                                wakeCooldown, accentColor, body, note,
                            ) { wakeCooldown = it; prefs.wakeCooldown = it }
                        }
                        ChoiceRow(
                            "Lock screen notifications",
                            when {
                                !canListen -> "Needs notification access. Tap a choice to allow it."
                                notifications == NotificationStyle.Off -> "Nothing about waiting notifications is shown."
                                notifications == NotificationStyle.Icons -> "One small icon for each app that has something waiting."
                                else -> "The newest ones with their text, hidden the same way your lock screen hides private content."
                            },
                            NotificationStyle.entries, if (canListen) notifications else NotificationStyle.Off, { it.label }, accentColor, body, note,
                        ) {
                            if (it != NotificationStyle.Off && !canListen) ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            notifications = it; prefs.notifications = it
                        }
                        Text("Diagnostics", style = heading, modifier = Modifier.padding(top = 24.dp))
                        BatterySettings(accentColor, body, note)
                        Text("System", style = heading, modifier = Modifier.padding(top = 24.dp))
                        if (autoStart && !unrestricted) {
                            LinkRow("Keep it running", "Some phones stop background apps. Allow Afterglow to run unrestricted.", body, note) {
                                ctx.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")))
                            }
                        }
                        LinkRow("Use as screen saver", "Pick Afterglow under screen saver to see it while docked or charging.", body, note) {
                            ctx.startActivity(Intent(Settings.ACTION_DREAM_SETTINGS))
                        }

                        Text("Double-tap the full-screen clock to close it.", style = note, modifier = Modifier.padding(top = 12.dp))
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().background(Color(0xff191a29)).padding(horizontal = 10.dp, vertical = 9.dp)) {
            pages.forEachIndexed { index, name ->
                val active = tab == index
                val color = if (active) accentColor else Ash
                Row(Modifier.weight(1f).clip(CircleShape).background(if (active) accentColor.copy(.13f) else Color.Transparent)
                    .selectable(active, role = Role.Tab) { tab = index }.heightIn(min = 50.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    TabIcon(index, color)
                    Text(name, style = body.copy(fontSize = 14.sp, color = color), modifier = Modifier.padding(start = 7.dp))
                }
            }
        }
    }
}

@Composable
private fun FacePreview(
    face: Face, accent: Accent, glow: Float, modifier: Modifier, corner: Int,
    replayKey: Int = 0, picture: Int = 0, animate: Boolean = true, loopFaces: Boolean = false,
) {
    var view by remember { mutableStateOf<AodView?>(null) }
    LaunchedEffect(replayKey) { if (replayKey > 0) view?.replay() }
    val tap = Modifier.clickable(onClickLabel = "Replay animation") { view?.replay() }
    Box(modifier.aspectRatio(9f / 19.5f).clip(RoundedCornerShape(corner.dp)).background(Color.Black).then(tap)) {
        AndroidView(
            factory = { AodView(it).apply { shiftPixels = false } },
            update = {
                view = it
                it.loopFaces = loopFaces
                it.animateMinute = animate
                it.face = face
                it.accent = accent.color
                it.alpha = 0.45f + glow * 0.55f
                if (it.tag != picture) { it.tag = picture; it.invalidate() }
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun ToggleRow(title: String, detail: String, checked: Boolean, accent: Color, body: TextStyle, note: TextStyle, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = body)
            Text(detail, style = note)
        }
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = accent, checkedThumbColor = Color.Black,
                uncheckedTrackColor = Color.Black, uncheckedBorderColor = Ash, uncheckedThumbColor = Ash,
            ),
        )
    }
}

@Composable
private fun <T> ChoiceRow(
    title: String, detail: String, options: List<T>, selected: T, label: (T) -> String,
    accent: Color, body: TextStyle, note: TextStyle, onPick: (T) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text(title, style = body)
        Row(
            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp).clip(RoundedCornerShape(22.dp)).background(Soot).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            options.forEach { o ->
                val on = o == selected
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(if (on) accent else Color.Transparent)
                        .selectable(on, role = Role.RadioButton) { onPick(o) }.padding(vertical = 10.dp, horizontal = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label(o), style = note.copy(color = if (on) Color.Black else Bone), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
        Text(detail, style = note)
    }
}

@Composable
private fun LinkRow(title: String, detail: String, body: TextStyle, note: TextStyle, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp)) {
        Text(title, style = body)
        Text(detail, style = note)
    }
}

@Composable
private fun BatterySettings(accent: Color, body: TextStyle, note: TextStyle) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(Prefs(ctx).batteryLogging) }
    fun notify(message: String) = android.widget.Toast.makeText(ctx, message, android.widget.Toast.LENGTH_SHORT).show()
    val saveLog = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) BatteryLog.read(ctx, uri) { report ->
            notify(when {
                report == null -> "Couldn't save the log."
                report.isBlank() -> "No battery events recorded yet."
                else -> "Battery log saved."
            })
        }
    }
    ToggleRow(
        "Battery debug log",
        "Records phone model, build, wake sensors, screen time and battery changes. No notification text. Keeps up to 64 KB on this device.",
        enabled, accent, body, note,
    ) {
        BatteryLog.toggle(ctx, it)
        AodTriggerService.sync(ctx)
        enabled = it
    }
    if (enabled) Text("Use Afterglow as usual, then turn logging off and share the log.", style = note)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text("Save log", style = body.copy(color = accent),
            modifier = Modifier.clip(CircleShape).clickable {
                BatteryLog.read(ctx) { report ->
                    when {
                        report == null -> notify("Couldn't read the log.")
                        report.isBlank() -> notify("No battery events recorded yet.")
                        else -> saveLog.launch("afterglow-battery.txt")
                    }
                }
            }.padding(horizontal = 10.dp, vertical = 14.dp))
        Text("Share log", style = body.copy(color = accent),
            modifier = Modifier.clip(CircleShape).clickable {
                BatteryLog.read(ctx) { report ->
                    when {
                        report == null -> notify("Couldn't read the log.")
                        report.isBlank() -> notify("No battery events recorded yet.")
                        else -> {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "Afterglow battery log")
                                putExtra(Intent.EXTRA_TEXT, report)
                            }
                            ctx.startActivity(Intent.createChooser(send, "Share battery log"))
                        }
                    }
                }
            }.padding(horizontal = 12.dp, vertical = 14.dp))
        Text("Clear log", style = body.copy(color = Ash),
            modifier = Modifier.clip(CircleShape).clickable {
                android.app.AlertDialog.Builder(ctx)
                    .setTitle("Clear battery log?")
                    .setMessage("This deletes all recorded events on this device.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Clear") { _, _ ->
                        BatteryLog.clear(ctx) { notify(if (it) "Battery log cleared." else "Couldn't clear the log.") }
                    }.show()
            }.padding(horizontal = 12.dp, vertical = 14.dp))
    }
}
