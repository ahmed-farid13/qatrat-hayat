package com.qatrat.hayah

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

private val LightColors = lightColorScheme(
    primary = Color(0xFF1E88E5),
    background = Color(0xFFF4F9FF),
    surface = Color.White,
    onSurface = Color(0xFF0D2B45),
    onBackground = Color(0xFF0D2B45),
    onSurfaceVariant = Color(0xFF607D8B)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF64B5F6),
    onPrimary = Color(0xFF06223A),
    background = Color(0xFF0D1B2A),
    surface = Color(0xFF16263A),
    onSurface = Color(0xFFE3F2FD),
    onBackground = Color(0xFFE3F2FD),
    onSurfaceVariant = Color(0xFF9FB3C8)
)

class MainActivity : ComponentActivity() {
    private var tick by mutableIntStateOf(0)
    private var themeMode by mutableIntStateOf(0)

    // نطبّق لغة التطبيق المختارة على الـ Activity كلها
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Loc.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeMode = Prefs.theme(this)
        Notifications.createChannel(this)
        ReminderScheduler.scheduleNext(this)
        WaterWidget.updateAll(this)
        setContent {
            val dark = when (themeMode) {
                1 -> false
                2 -> true
                else -> isSystemInDarkTheme()
            }
            val dir = if (Loc.isRtl(this)) LayoutDirection.Rtl else LayoutDirection.Ltr
            CompositionLocalProvider(LocalLayoutDirection provides dir) {
                MaterialTheme(colorScheme = if (dark) DarkColors else LightColors) {
                    App(
                        tick = tick,
                        themeMode = themeMode,
                        onTheme = {
                            themeMode = it
                            Prefs.setTheme(this@MainActivity, it)
                        },
                        lang = Prefs.lang(this),
                        onLang = {
                            Prefs.setLang(this@MainActivity, it)
                            Notifications.createChannel(this@MainActivity)
                            WaterWidget.updateAll(this@MainActivity)
                            recreate()
                        }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        tick++ // تحديث الكمية لو اتضافت من الإشعار أو الودجت
    }
}

private fun liters(ml: Int): String {
    val s = String.format(Locale.US, "%.2f", ml / 1000f)
    return s.trimEnd('0').trimEnd('.')
}

private fun hourLabel(ctx: Context, h: Int): String {
    val period = ctx.getString(if (h < 12) R.string.am else R.string.pm)
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return ctx.getString(R.string.hour_fmt, h12, period)
}

/** يقرأ رابط النغمة المختارة من نتيجة شاشة اختيار النغمات. */
@Suppress("DEPRECATION")
private fun pickedUri(data: Intent?): Uri? =
    if (Build.VERSION.SDK_INT >= 33) {
        data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
    } else {
        data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
    }

private fun soundName(ctx: Context): String = when (val s = Prefs.sound(ctx)) {
    "" -> ctx.getString(R.string.sound_default_name)
    "silent" -> ctx.getString(R.string.sound_silent)
    else -> runCatching {
        RingtoneManager.getRingtone(ctx, Uri.parse(s))?.getTitle(ctx)
    }.getOrNull() ?: ctx.getString(R.string.sound_custom)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun App(
    tick: Int,
    themeMode: Int,
    onTheme: (Int) -> Unit,
    lang: String,
    onLang: (String) -> Unit
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val primary = MaterialTheme.colorScheme.primary
    val onSurface = MaterialTheme.colorScheme.onSurface

    var intake by remember(tick) { mutableIntStateOf(Prefs.intake(ctx)) }
    var base by remember { mutableIntStateOf(Prefs.baseGoal(ctx)) }
    var smart by remember { mutableStateOf(Prefs.smart(ctx)) }
    var bonusTick by remember { mutableIntStateOf(0) }
    var glass by remember { mutableIntStateOf(Prefs.glass(ctx)) }
    var interval by remember { mutableIntStateOf(Prefs.interval(ctx)) }
    var startH by remember { mutableIntStateOf(Prefs.startHour(ctx)) }
    var endH by remember { mutableIntStateOf(Prefs.endHour(ctx)) }
    var enabled by remember { mutableStateOf(Prefs.enabled(ctx)) }
    var smartRem by remember { mutableStateOf(Prefs.smartReminder(ctx)) }
    var quiet by remember { mutableStateOf(Prefs.quiet(ctx)) }
    var vibrate by remember { mutableStateOf(Prefs.vibrate(ctx)) }
    var weightText by remember {
        mutableStateOf(Prefs.weight(ctx).let { if (it > 0) it.toString() else "" })
    }
    var tone by remember { mutableStateOf(soundName(ctx)) }
    var tipOffset by remember { mutableIntStateOf(0) }

    // الهدف الفعلي وتفاصيل الزيادات (بتتحدث مع أي تغيير)
    val goal = remember(base, tick, bonusTick, smart) { Prefs.goal(ctx) }
    val weatherBonus = remember(base, tick, bonusTick, smart) { Prefs.weatherBonus(ctx) }
    val workoutBonus = remember(base, tick, bonusTick, smart) { Prefs.workoutBonus(ctx) }
    val temp = remember(tick, bonusTick, smart) { Prefs.temp(ctx) }

    fun reschedule() = ReminderScheduler.scheduleNext(ctx)

    fun refreshWeather() {
        scope.launch {
            withContext(Dispatchers.IO) { WeatherFetcher.fetch(ctx) }
            bonusTick++
            reschedule()
        }
    }

    // جلب درجة الحرارة تلقائيًا (مرة في اليوم) لو الهدف الذكي شغال
    LaunchedEffect(smart, tick) {
        if (smart) {
            withContext(Dispatchers.IO) { WeatherFetcher.refreshIfStale(ctx) }
            bonusTick++
        }
    }

    // أذونات: الإشعارات (أندرويد 13+) والموقع التقريبي للطقس
    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> if (granted) refreshWeather() }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // اختيار نغمة من نغمات الموبايل
    val soundPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val uri = pickedUri(result.data)
            Prefs.setSound(ctx, uri?.toString() ?: "silent")
            Notifications.createChannel(ctx)
            tone = soundName(ctx)
        }
    }

    val progress by animateFloatAsState(
        targetValue = (intake.toFloat() / goal).coerceIn(0f, 1f), label = "progress"
    )

    // حركة الموج
    val infinite = rememberInfiniteTransition(label = "wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(2800, easing = LinearEasing), RepeatMode.Restart),
        label = "phase"
    )

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(24.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painterResource(R.drawable.ic_logo),
                contentDescription = stringResource(R.string.logo_desc),
                modifier = Modifier.height(48.dp)
            )
            Text(
                stringResource(R.string.app_name),
                fontSize = 28.sp, fontWeight = FontWeight.Bold, color = primary
            )
        }

        // ===== دائرة التقدم مع الموج =====
        Box(Modifier.size(240.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 22.dp.toPx()
                val inset = stroke / 2
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = primary.copy(alpha = 0.2f), startAngle = -90f, sweepAngle = 360f,
                    useCenter = false, topLeft = Offset(inset, inset), size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
                drawArc(
                    color = primary, startAngle = -90f, sweepAngle = 360f * progress,
                    useCenter = false, topLeft = Offset(inset, inset), size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
            // المياه جوه الدائرة
            Canvas(Modifier.size(190.dp)) {
                val w = size.width
                val h = size.height
                val circle = Path().apply {
                    addOval(androidx.compose.ui.geometry.Rect(0f, 0f, w, h))
                }
                clipPath(circle) {
                    val level = h * (1f - progress)
                    val amp = if (progress <= 0f || progress >= 1f) 0f else 7.dp.toPx()
                    fun wave(ph: Float, color: Color) {
                        val p = Path()
                        p.moveTo(0f, h)
                        var x = 0f
                        while (x <= w) {
                            val y = level + amp * sin(x / w * 2f * PI.toFloat() * 1.5f + ph)
                            if (x == 0f) p.lineTo(0f, y) else p.lineTo(x, y)
                            x += 6f
                        }
                        p.lineTo(w, h)
                        p.close()
                        drawPath(p, color)
                    }
                    wave(phase + 1.6f, primary.copy(alpha = 0.22f))
                    wave(phase, primary.copy(alpha = 0.38f))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(liters(intake), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = onSurface)
                Text(
                    stringResource(R.string.liters_of, liters(goal)),
                    fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text("${(progress * 100).toInt()}%", fontSize = 18.sp, color = primary)
            }
        }

        if (intake >= goal) {
            Text(
                stringResource(R.string.goal_reached),
                fontSize = 18.sp, color = Color(0xFF43A047)
            )
        }

        // ===== أزرار الشرب =====
        Button(
            onClick = {
                intake = Prefs.addIntake(ctx, glass)
                Notifications.cancel(ctx)
                reschedule()
            },
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Text(stringResource(R.string.drink_btn, glass), fontSize = 18.sp)
        }
        TextButton(onClick = {
            intake = Prefs.addIntake(ctx, -glass)
            reschedule()
        }) { Text(stringResource(R.string.undo)) }

        // ===== نصيحة اليوم =====
        val tips = stringArrayResource(R.array.tips)
        val tipIndex = (LocalDate.now().dayOfYear + tipOffset) % tips.size
        SettingsCard(stringResource(R.string.tip_title)) {
            Text(tips[tipIndex], lineHeight = 22.sp)
            TextButton(onClick = { tipOffset++ }) { Text(stringResource(R.string.tip_next)) }
        }

        // ===== الهدف اليومي =====
        SettingsCard(stringResource(R.string.goal_title, liters(goal))) {
            Text(
                stringResource(R.string.base_goal, liters(base)),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = base.toFloat(),
                onValueChange = { base = (it / 100).toInt() * 100 },
                onValueChangeFinished = { Prefs.setBaseGoal(ctx, base); reschedule() },
                valueRange = 1000f..5000f
            )
            OutlinedTextField(
                value = weightText,
                onValueChange = { t -> weightText = t.filter { it.isDigit() }.take(3) },
                label = { Text(stringResource(R.string.weight_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = {
                    val w = weightText.toIntOrNull()
                    if (w != null && w in 20..250) {
                        Prefs.setWeight(ctx, w)
                        // تقريبًا 35 مل لكل كيلو، وتقريب لأقرب 100 مل
                        base = ((w * 35) / 100 * 100).coerceIn(1000, 5000)
                        Prefs.setBaseGoal(ctx, base)
                        reschedule()
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.calc_goal)) }

            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.smart_goal), Modifier.weight(1f))
                Switch(checked = smart, onCheckedChange = {
                    smart = it
                    Prefs.setSmart(ctx, it)
                    if (it) {
                        val has = ContextCompat.checkSelfPermission(
                            ctx, Manifest.permission.ACCESS_COARSE_LOCATION
                        ) == PackageManager.PERMISSION_GRANTED
                        if (has) refreshWeather()
                        else locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                    }
                    bonusTick++
                    reschedule()
                })
            }
            if (smart) {
                Text(
                    stringResource(R.string.smart_hint),
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (weatherBonus > 0 && temp != null) {
                    Text(stringResource(R.string.bonus_weather, weatherBonus, temp.toInt()))
                }
                if (workoutBonus > 0) {
                    Text(stringResource(R.string.bonus_workout, workoutBonus))
                }
                OutlinedButton(
                    onClick = {
                        Prefs.addWorkout(ctx)
                        bonusTick++
                        reschedule()
                    },
                    enabled = workoutBonus < Prefs.MAX_WORKOUT_ML,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.workout_add, Prefs.WORKOUT_ML)) }
                if (workoutBonus > 0) {
                    TextButton(onClick = {
                        Prefs.clearWorkout(ctx)
                        bonusTick++
                        reschedule()
                    }) { Text(stringResource(R.string.workout_clear)) }
                }
            }
        }

        // ===== حجم الكوب =====
        SettingsCard(stringResource(R.string.glass_title)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(150, 200, 250, 300, 500).forEach { v ->
                    FilterChip(
                        selected = glass == v,
                        onClick = { glass = v; Prefs.setGlass(ctx, v) },
                        label = { Text(stringResource(R.string.ml_fmt, v)) }
                    )
                }
            }
        }

        // ===== التذكيرات =====
        SettingsCard(stringResource(R.string.reminders_title)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.enable_reminders), Modifier.weight(1f))
                Switch(checked = enabled, onCheckedChange = {
                    enabled = it
                    Prefs.setEnabled(ctx, it)
                    if (it) reschedule() else ReminderScheduler.cancel(ctx)
                })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.smart_reminder), Modifier.weight(1f))
                Switch(checked = smartRem, onCheckedChange = {
                    smartRem = it
                    Prefs.setSmartReminder(ctx, it)
                    reschedule()
                })
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.remind_every))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(30, 45, 60, 90, 120).forEach { v ->
                    val label = when {
                        v < 60 -> stringResource(R.string.min_fmt, v)
                        v == 60 -> stringResource(R.string.hour_one)
                        else -> stringResource(
                            R.string.hours_fmt, (v / 60.0).toString().removeSuffix(".0")
                        )
                    }
                    FilterChip(
                        selected = interval == v,
                        onClick = { interval = v; Prefs.setInterval(ctx, v); reschedule() },
                        label = { Text(label) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.from_hour, hourLabel(ctx, startH)))
            Slider(
                value = startH.toFloat(),
                onValueChange = { startH = it.toInt().coerceAtMost(endH - 1) },
                onValueChangeFinished = { Prefs.setStartHour(ctx, startH); reschedule() },
                valueRange = 0f..22f, steps = 21
            )
            Text(stringResource(R.string.to_hour, hourLabel(ctx, endH)))
            Slider(
                value = endH.toFloat(),
                onValueChange = { endH = it.toInt().coerceAtLeast(startH + 1) },
                onValueChangeFinished = { Prefs.setEndHour(ctx, endH); reschedule() },
                valueRange = 1f..23f, steps = 21
            )

            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.quiet_title),
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.quiet_hint),
                fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (startH..endH).forEach { h ->
                    FilterChip(
                        selected = quiet.contains(h),
                        onClick = { quiet = Prefs.toggleQuiet(ctx, h); reschedule() },
                        label = { Text(hourLabel(ctx, h)) }
                    )
                }
            }
        }

        // ===== النغمة والاهتزاز =====
        SettingsCard(stringResource(R.string.sound_title)) {
            Text(
                stringResource(R.string.sound_current, tone),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val pickTitle = stringResource(R.string.pick_title)
            Button(
                onClick = {
                    val cur = Prefs.sound(ctx)
                    val i = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, pickTitle)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, true)
                        if (cur.isNotEmpty() && cur != "silent") {
                            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(cur))
                        }
                    }
                    soundPicker.launch(i)
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.pick_sound)) }
            OutlinedButton(
                onClick = {
                    Prefs.setSound(ctx, "")
                    Notifications.createChannel(ctx)
                    tone = soundName(ctx)
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.default_sound_btn)) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.vibrate), Modifier.weight(1f))
                Switch(checked = vibrate, onCheckedChange = {
                    vibrate = it
                    Prefs.setVibrate(ctx, it)
                    Notifications.createChannel(ctx)
                })
            }
            OutlinedButton(
                onClick = { Notifications.show(ctx) },
                modifier = Modifier.fillMaxWidth()
            ) { Text(stringResource(R.string.test_notif)) }
        }

        // ===== المظهر =====
        SettingsCard(stringResource(R.string.theme_title)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    0 to stringResource(R.string.theme_auto),
                    1 to stringResource(R.string.theme_light),
                    2 to stringResource(R.string.theme_dark)
                ).forEach { (v, label) ->
                    FilterChip(
                        selected = themeMode == v,
                        onClick = { onTheme(v) },
                        label = { Text(label) }
                    )
                }
            }
        }

        // ===== اللغة =====
        SettingsCard(stringResource(R.string.lang_title)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "" to stringResource(R.string.lang_auto),
                    "ar" to "العربية",
                    "en" to "English"
                ).forEach { (code, label) ->
                    FilterChip(
                        selected = lang == code,
                        onClick = { if (lang != code) onLang(code) },
                        label = { Text(label) }
                    )
                }
            }
        }

        Text(
            stringResource(R.string.footer),
            fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                title,
                fontWeight = FontWeight.Bold, fontSize = 17.sp,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}
