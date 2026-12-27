package com.example.runner

import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

private const val PLAYER_Z = 4f
private const val FAR_Z = 90f
private const val FOCAL = 6f
private const val LANE_COUNT = 3
private const val LANE_SPREAD = 0.28f

enum class ObstacleType { LOW_BARRIER, HIGH_TRAIN, OVERHEAD_BAR, ONCOMING_TRAIN }
enum class PowerType { SHIELD, MAGNET }

data class Obstacle(var lane: Int, var z: Float, var type: ObstacleType, var passed: Boolean = false)

data class Coin(var lane: Int, var z: Float, var collected: Boolean = false)
data class PowerUp(var lane: Int, var z: Float, var type: PowerType, var collected: Boolean = false)
data class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, var maxLife: Float, var color: Color, var size: Float)
data class Star(var x: Float, var y: Float, var size: Float, var twinkle: Float)
data class SpeedLine(var x: Float, var y: Float, var len: Float, var speed: Float, var alpha: Float)
data class Building(var x: Float, var w: Float, var h: Float, var layer: Int, var windowPhase: Float)
data class RainDrop(var x: Float, var y: Float, var speed: Float, var len: Float)
data class Cloud(var x: Float, var y: Float, var w: Float, var h: Float, var speed: Float)
data class Reflection(var lane: Int, var z: Float, var height: Float, var color: Color)

class Game {
    var playerLane = 1
    var playerX = 1f
    var playerY = 0f
    var playerVy = 0f
    var onGround = true
    var onTrain = false
    var trainY = 0f
    var isSliding = false
    var slideTime = 0f
    var lean = 0f
    var runPhase = 0f
    var jumpRotation = 0f

    val obstacles = mutableListOf<Obstacle>()
    val coins = mutableListOf<Coin>()
    val powerUps = mutableListOf<PowerUp>()
    val particles = mutableListOf<Particle>()
    val stars = mutableListOf<Star>()
    val speedLines = mutableListOf<SpeedLine>()
    val buildings = mutableListOf<Building>()
    val rain = mutableListOf<RainDrop>()
    val clouds = mutableListOf<Cloud>()
    val reflections = mutableListOf<Reflection>()

    var speed = 30f
    var distance = 0f
    var score = 0
    var gameOver = false
    var bestScore = 0
    var shake = 0f
    var scorePulse = 0f
    var flash = 0f
    var time = 0f
    var streak = 0
    var combo = 1
    var dayNight = 0f
    var shieldTime = 0f
    var magnetTime = 0f
    var slowmoTime = 0f
    var lightningTimer = 0f
    var lightningFlash = 0f
    var soundOn = true
    var musicOn = true
    var skinIndex = 0

    private var spawnTimer = 0f
    private var coinTimer = 0f
    private var powerTimer = 0f
    private var oncomingTimer = 0f

    init {
        repeat(80) {
            stars.add(Star(Random.nextFloat(), Random.nextFloat() * 0.32f,
                1f + Random.nextFloat() * 2.5f, Random.nextFloat() * 6.28f))
        }
        repeat(24) {
            val layer = it % 3
            buildings.add(Building(Random.nextFloat(), 0.06f + Random.nextFloat() * 0.08f,
                0.08f + Random.nextFloat() * 0.16f + layer * 0.04f, layer, Random.nextFloat() * 6.28f))
        }
        repeat(70) {
            rain.add(RainDrop(Random.nextFloat(), Random.nextFloat(), 1.5f + Random.nextFloat() * 1.5f,
                0.02f + Random.nextFloat() * 0.03f))
        }
        repeat(10) {
            clouds.add(Cloud(Random.nextFloat(), 0.05f + Random.nextFloat() * 0.15f,
                0.15f + Random.nextFloat() * 0.2f, 0.04f + Random.nextFloat() * 0.03f,
                0.005f + Random.nextFloat() * 0.01f))
        }
    }

    fun reset() {
        playerLane = 1; playerX = 1f
        playerY = 0f; playerVy = 0f; onGround = true
        onTrain = false; trainY = 0f
        isSliding = false; slideTime = 0f
        obstacles.clear(); coins.clear(); powerUps.clear()
        particles.clear(); speedLines.clear(); reflections.clear()
        speed = 30f; distance = 0f; score = 0
        gameOver = false; spawnTimer = 0f; coinTimer = 0f
        powerTimer = 0f; oncomingTimer = 0f
        shake = 0f; scorePulse = 0f; flash = 0f; streak = 0; combo = 1
        lean = 0f; jumpRotation = 0f
        shieldTime = 0f; magnetTime = 0f; slowmoTime = 0f
        lightningTimer = 0f; lightningFlash = 0f
    }

    fun jump() {
        if (gameOver) return
        if (onTrain) {
            // прыжок с крыши поезда
            playerVy = 15f; onGround = false; onTrain = false; jumpRotation = 0f
        } else if (onGround && !isSliding) {
            playerVy = 15f; onGround = false; jumpRotation = 0f
        }
    }
    fun slide() {
        if (onGround && !gameOver && !isSliding) {
            isSliding = true; slideTime = 0.55f
        }
    }
    fun moveLeft() { if (!gameOver && playerLane > 0) { playerLane--; lean = -1f } }
    fun moveRight() { if (!gameOver && playerLane < LANE_COUNT - 1) { playerLane++; lean = 1f } }
        fun update(dt: Float) {
        val realDt = dt
        val speedMul = if (slowmoTime > 0f) 0.3f else 1f
        val d = dt * speedMul

        time += realDt
        dayNight = (sin(time * 0.08f) * 0.5f + 0.5f)
        lightningTimer -= realDt
        if (lightningTimer <= 0f) {
            lightningTimer = 5f + Random.nextFloat() * 10f
            lightningFlash = 1f
        }
        lightningFlash = max(0f, lightningFlash - realDt * 4f)

        if (gameOver) {
            slowmoTime = max(0f, slowmoTime - realDt * 0.5f)
            shake = max(0f, shake - realDt * 3f)
            flash = max(0f, flash - realDt * 2f)
            updateParticles(d)
            return
        }

        slowmoTime = max(0f, slowmoTime - realDt)

        speed = 30f + min(distance * 0.05f, 55f)
        distance += speed * d
        score = max(score, distance.toInt())
        runPhase += d * speed * 0.45f
        skinIndex = (score / 500) % 4

        playerX += (playerLane - playerX) * min(1f, d * 15f)
        lean += (0f - lean) * min(1f, d * 9f)
        scorePulse = max(0f, scorePulse - realDt * 4f)
        shake = max(0f, shake - realDt * 4f)

        if (isSliding) {
            slideTime -= d
            if (slideTime <= 0f) isSliding = false
        }
        if (shieldTime > 0f) shieldTime -= d
        if (magnetTime > 0f) magnetTime -= d

        // Прыжок/падение (учитываем крышу поезда)
        if (!onGround) {
            playerY += playerVy * d
            playerVy -= 50f * d
            jumpRotation += d * 8f
            if (playerY <= 0f) {
                playerY = 0f; playerVy = 0f; onGround = true
                onTrain = false
                repeat(8) {
                    particles.add(Particle(0f, 0f, Random.nextFloat() * 0.8f - 0.4f,
                        -Random.nextFloat() * 0.6f, 0.4f, 0.4f, Color(0xFFAAAAAA), 1f))
                }
            }
        }

        // Тень от игрока + след
        if (onGround && !gameOver) {
            repeat(1) {
                if (Random.nextFloat() < 0.3f) {
                    particles.add(Particle(playerX - 1f, 0f,
                        Random.nextFloat() * 0.2f - 0.1f, -0.2f - Random.nextFloat() * 0.2f,
                        0.3f, 0.3f, Color(0xFF666666), 0.8f))
                }
            }
        }

        // Скоростные линии
        if (speed > 45f && Random.nextFloat() < realDt * 12f) {
            speedLines.add(SpeedLine(Random.nextFloat(), Random.nextFloat(),
                0.1f + Random.nextFloat() * 0.15f, 2f + Random.nextFloat() * 2f, 0.5f))
        }
        val slRm = mutableListOf<SpeedLine>()
        for (s in speedLines) {
            s.y += s.speed * d * 0.8f
            s.alpha -= d * 1.5f
            if (s.alpha <= 0f || s.y > 1f) slRm.add(s)
        }
        speedLines.removeAll(slRm)

        // Обновляем препятствия
        val obsRm = mutableListOf<Obstacle>()
        for (o in obstacles) {
            val obsSpeed = if (o.type == ObstacleType.ONCOMING_TRAIN) speed * 2.2f else speed
            o.z -= obsSpeed * d
            if (o.z < -2f) { obsRm.add(o); continue }

            // Прыжок на крышу высокого поезда (когда он близко и игрок в воздухе)
            if (o.type == ObstacleType.HIGH_TRAIN && abs(o.z - PLAYER_Z) < 1.5f &&
                abs(o.lane - playerX) < 0.4f && !onGround && playerY > 1.5f && !onTrain
            ) {
                onTrain = true
                onGround = true
                playerY = 2.5f
                playerVy = 0f
                score += 25
                combo = min(combo + 1, 5)
                triggerSound(ToneGenerator.TONE_PROP_ACK, 60)
            }

            if (!o.passed && abs(o.z - PLAYER_Z) < 2f) {
                if (abs(o.lane - playerX) < 0.4f) {
                    val safeOnTrain = onTrain && o.type == ObstacleType.HIGH_TRAIN
                    val hit = when (o.type) {
                        ObstacleType.OVERHEAD_BAR -> !isSliding
                        ObstacleType.LOW_BARRIER -> playerY < 1.1f && !safeOnTrain
                        ObstacleType.HIGH_TRAIN -> playerY < 2.3f && !safeOnTrain
                        ObstacleType.ONCOMING_TRAIN -> playerY < 2.3f && !safeOnTrain
                    }
                    if (hit) {
                        if (shieldTime > 0f) {
                            shieldTime = 0f
                            o.passed = true
                            shake = 0.4f
                            triggerVibrate(40)
                            repeat(16) {
                                particles.add(Particle(playerX - 1f, -0.5f,
                                    Random.nextFloat() * 1f - 0.5f, -Random.nextFloat() * 1f,
                                    0.6f, 0.6f, Color(0xFF00AAFF), 1.3f))
                            }
                        } else {
                            gameOver = true
                            slowmoTime = 1.2f
                            bestScore = max(bestScore, score)
                            shake = 1f
                            flash = 1f
                            triggerVibrate(120)
                            repeat(40) {
                                particles.add(Particle(playerX - 1f, 0f,
                                    Random.nextFloat() * 1.6f - 0.8f, -Random.nextFloat() * 1.5f,
                                    1.2f, 1.2f, Color(0xFFFF5533), 1.8f))
                            }
                        }
                    } else {
                        // Уворот — комбо
                        combo = min(combo + 1, 5)
                    }
                }
            }
            if (o.z < PLAYER_Z - 2f) o.passed = true
        }
        obstacles.removeAll(obsRm)

        // Монеты
        val coinRm = mutableListOf<Coin>()
        for (c in coins) {
            c.z -= speed * d
            if (magnetTime > 0f && !c.collected && c.z < 25f && c.z > 0f) {
                c.lane = playerLane
            }
            if (c.z < -2f) { coinRm.add(c); continue }
            if (!c.collected && abs(c.z - PLAYER_Z) < 2f &&
                abs(c.lane - playerX) < 0.5f && playerY < 2.8f
            ) {
                c.collected = true
                streak++
                score += (10 + min(streak, 10) * 2) * combo
                scorePulse = 1f
                triggerSound(ToneGenerator.TONE_PROP_BEEP, 40)
                repeat(14) {
                    particles.add(Particle(c.lane - 1f, -0.5f,
                        Random.nextFloat() * 1f - 0.5f, -Random.nextFloat() * 1f,
                        0.6f, 0.6f, Color(0xFFFFD700), 1.2f))
                }
                coinRm.add(c)
            }
        }
        coins.removeAll(coinRm)

        // Бонусы
        val powRm = mutableListOf<PowerUp>()
        for (p in powerUps) {
            p.z -= speed * d
            if (p.z < -2f) { powRm.add(p); continue }
            if (!p.collected && abs(p.z - PLAYER_Z) < 2f &&
                abs(p.lane - playerX) < 0.5f && playerY < 3f
            ) {
                p.collected = true
                when (p.type) {
                    PowerType.SHIELD -> shieldTime = 10f
                    PowerType.MAGNET -> magnetTime = 10f
                }
                scorePulse = 1f
                triggerSound(ToneGenerator.TONE_PROP_ACK, 80)
                repeat(20) {
                    particles.add(Particle(p.lane - 1f, -0.5f,
                        Random.nextFloat() * 1.2f - 0.6f, -Random.nextFloat() * 1.2f,
                        0.8f, 0.8f, Color(0xFF00AAFF), 1.4f))
                }
                powRm.add(p)
            }
        }
        powerUps.removeAll(powRm)

        // Отражения — динамически обновляем
        reflections.clear()
        for (o in obstacles) {
            if (o.z > 1f && o.z < 60f) {
                reflections.add(Reflection(o.lane, o.z, 2f, Color(0xFFAA1111)))
            }
        }

        updateParticles(d)

        if (coins.none { it.z < PLAYER_Z - 2f && !it.collected }) streak = 0

        // Спавн
        spawnTimer -= d
        if (spawnTimer <= 0f) { spawnObstacle(); spawnTimer = max(0.7f, 1.6f - distance / 800f) }
        coinTimer -= d
        if (coinTimer <= 0f) { spawnCoin(); coinTimer = 0.6f + Random.nextFloat() * 0.5f }
        powerTimer -= d
        if (powerTimer <= 0f) { spawnPowerUp(); powerTimer = 12f + Random.nextFloat() * 8f }

        // Встречные поезда
        oncomingTimer -= d
        if (oncomingTimer <= 0f && distance > 300f) {
            spawnOncoming()
            oncomingTimer = 6f + Random.nextFloat() * 6f
        }

        // Облака (параллакс)
        for (c in clouds) {
            c.x += c.speed * d
            if (c.x > 1.2f) c.x = -0.2f
        }
    }

    private fun updateParticles(dt: Float) {
        val partRm = mutableListOf<Particle>()
        for (p in particles) {
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += 2f * dt
            p.life -= dt
            if (p.life <= 0f) partRm.add(p)
        }
        particles.removeAll(partRm)
    }

    private fun spawnObstacle() {
        val lane = Random.nextInt(LANE_COUNT)
        val r = Random.nextFloat()
        val type = when {
            r < 0.35f -> ObstacleType.LOW_BARRIER
            r < 0.65f -> ObstacleType.HIGH_TRAIN
            else -> ObstacleType.OVERHEAD_BAR
        }
        val z = FAR_Z + Random.nextFloat() * 5f
        val blocked = mutableSetOf<Int>()
        for (o in obstacles) if (abs(o.z - z) < 15f) blocked.add(o.lane)
        if (blocked.contains(lane) || blocked.size >= 2) return
        obstacles.add(Obstacle(lane, z, type))
    }

    private fun spawnOncoming() {
        val lane = Random.nextInt(LANE_COUNT)
        val z = FAR_Z + 40f
        if (obstacles.any { it.lane == lane && abs(it.z - z) < 25f }) return
        obstacles.add(Obstacle(lane, z, ObstacleType.ONCOMING_TRAIN))
    }

    private fun spawnCoin() {
        val lane = Random.nextInt(LANE_COUNT)
        val z = FAR_Z - Random.nextFloat() * 15f
        if (obstacles.any { it.lane == lane && abs(it.z - z) < 5f }) return
        coins.add(Coin(lane, z))
    }

    private fun spawnPowerUp() {
        val lane = Random.nextInt(LANE_COUNT)
        val z = FAR_Z + 10f
        if (obstacles.any { it.lane == lane && abs(it.z - z) < 10f }) return
        val type = if (Random.nextBoolean()) PowerType.SHIELD else PowerType.MAGNET
        powerUps.add(PowerUp(lane, z, type))
    }

    var vibrator: Vibrator? = null
    var tone: ToneGenerator? = null

    fun triggerVibrate(ms: Long) {
        if (!soundOn) return
        vibrator?.let {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                it.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION")
                it.vibrate(ms)
            }
        }
    }

    fun triggerSound(toneType: Int, ms: Int) {
        if (!soundOn) return
        try {
            tone?.startTone(toneType, ms)
        } catch (_: Exception) {}
    }
}
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) { GameScreen() }
        }
    }
}

@Composable
fun GameScreen() {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("subway_prefs", 0) }
    val game = remember { Game() }
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    LaunchedEffect(Unit) {
        game.bestScore = prefs.getInt("best", 0)
        game.soundOn = prefs.getBoolean("sound", true)
        game.musicOn = prefs.getBoolean("music", true)
        game.vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = ctx.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vm.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            ctx.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        game.tone = try {
            ToneGenerator(AudioManager.STREAM_MUSIC, 70)
        } catch (_: Exception) { null }
        try {
            val resId = ctx.resources.getIdentifier("bgmusic", "raw", ctx.packageName)
            if (resId != 0) {
                mediaPlayer = MediaPlayer.create(ctx, resId)
                mediaPlayer?.isLooping = true
                mediaPlayer?.setVolume(0.3f, 0.3f)
                if (game.musicOn) mediaPlayer?.start()
            }
        } catch (_: Exception) {}
    }

    DisposableEffect(Unit) {
        onDispose {
            game.tone?.release()
            mediaPlayer?.release()
        }
    }

    LaunchedEffect(game.musicOn) {
        if (game.musicOn) mediaPlayer?.start() else mediaPlayer?.pause()
    }

    var tick by remember { mutableStateOf(0) }
    var started by remember { mutableStateOf(false) }

    tick

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 0f
                else ((now - last) / 1_000_000_000.0).toFloat().coerceAtMost(0.05f)
                last = now
                if (started) game.update(dt)
                tick++
            }
        }
    }

    LaunchedEffect(game.gameOver) {
        if (game.gameOver && game.score > prefs.getInt("best", 0)) {
            prefs.edit().putInt("best", game.score).apply()
            game.bestScore = game.score
        }
    }

    val gesture = Modifier.pointerInput(Unit) {
        var total = Offset.Zero
        detectDragGestures(
            onDragStart = { total = Offset.Zero },
            onDrag = { ch, amt -> ch.consume(); total += amt },
            onDragEnd = {
                val th = 40f
                if (total.y < -th && abs(total.y) >= abs(total.x)) {
                    when {
                        !started -> started = true
                        game.gameOver -> game.reset()
                        else -> game.jump()
                    }
                } else if (total.y > th && abs(total.y) >= abs(total.x)) {
                    if (started && !game.gameOver) game.slide()
                } else if (abs(total.x) > th && abs(total.x) > abs(total.y)) {
                    if (started && !game.gameOver) {
                        if (total.x > 0) game.moveRight() else game.moveLeft()
                    }
                }
                total = Offset.Zero
            }
        )
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF0A0A1A)).then(gesture)) {
        Canvas(Modifier.fillMaxSize()) {
            tick
            drawGame(game)
        }

        // HUD
        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("SCORE", color = Color(0xFFFFAA00), fontSize = 14.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("${game.score}", color = Color.White,
                fontSize = (36 + game.scorePulse * 10).sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("BEST: ${game.bestScore}", color = Color(0xFFAAAAAA), fontSize = 14.sp)
            if (game.combo > 1) {
                Text("COMBO x${game.combo}", color = Color(0xFFFF00FF),
                    fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            if (game.streak >= 2) {
                Text("x${game.streak}", color = Color(0xFFFFD700),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (game.shieldTime > 0f) {
                    Text("SHIELD ${game.shieldTime.toInt()}s",
                        color = Color(0xFF00AAFF), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                }
                if (game.magnetTime > 0f) {
                    Text("MAGNET ${game.magnetTime.toInt()}s",
                        color = Color(0xFFFF33AA), fontSize = 14.sp,
                        fontWeight = FontWeight.Bold)
                }
            }
        }

        // Кнопки настроек в правом верхнем углу
        Column(
            Modifier.align(Alignment.TopEnd).padding(top = 48.dp, end = 16.dp),
            horizontalAlignment = Alignment.End
        ) {
            Text(
                text = if (game.soundOn) "🔊" else "🔇",
                fontSize = 26.sp,
                modifier = Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.changes.any { it.pressed }) {
                                game.soundOn = !game.soundOn
                                prefs.edit().putBoolean("sound", game.soundOn).apply()
                            }
                        }
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (game.musicOn) "🎵" else "🚫",
                fontSize = 26.sp,
                modifier = Modifier.pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            val ev = awaitPointerEvent()
                            if (ev.changes.any { it.pressed }) {
                                game.musicOn = !game.musicOn
                                prefs.edit().putBoolean("music", game.musicOn).apply()
                            }
                        }
                    }
                }
            )
        }

        if (!started) {
            Column(Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("SUBWAY RUSH", color = Color(0xFF00FF88),
                    fontSize = 42.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(24.dp))
                Text("SWIPE UP to start", color = Color.White,
                    fontSize = 20.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(12.dp))
                Text("← → смена полосы", color = Color(0xFFAAAAAA), fontSize = 16.sp)
                Text("↑ прыжок / на крышу поезда", color = Color(0xFFAAAAAA), fontSize = 16.sp)
                Text("↓ подкат", color = Color(0xFFAAAAAA), fontSize = 16.sp)
            }
        }

        if (game.gameOver) {
            Box(Modifier.fillMaxSize().background(Color(0xAA000000)),
                contentAlignment = Alignment.Center) {
                Column(Modifier.padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("GAME OVER", color = Color(0xFFFF3333),
                        fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(20.dp))
                    Text("Score: ${game.score}", color = Color.White,
                        fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Text("Best: ${game.bestScore}", color = Color(0xFFFFD700), fontSize = 20.sp)
                    Spacer(Modifier.height(24.dp))
                    Text("Свайп вверх — заново", color = Color(0xFFAAAAAA), fontSize = 16.sp)
                }
            }
        }
    }
}
fun DrawScope.drawGame(game: Game) {
    val W = size.width
    val H = size.height
    val horizonY = H * 0.32f
    val cx = W / 2f
    val dn = game.dayNight
    val shakeX = (Random.nextFloat() - 0.5f) * game.shake * 35f
    val shakeY = (Random.nextFloat() - 0.5f) * game.shake * 35f

    fun proj(z: Float, lane: Float): Pair<Offset, Float> {
        val scale = FOCAL / (z + FOCAL)
        val y = horizonY + (H - horizonY) * scale
        val x = cx + lane * W * LANE_SPREAD * scale
        return Offset(x + shakeX, y + shakeY) to scale
    }

    fun lerp(a: Color, b: Color, t: Float): Color {
        return Color(
            a.red + (b.red - a.red) * t,
            a.green + (b.green - a.green) * t,
            a.blue + (b.blue - a.blue) * t,
            a.alpha + (b.alpha - a.alpha) * t
        )
    }

    val skyTop = lerp(Color(0xFF1A3A6A), Color(0xFF05051A), dn)
    val skyMid = lerp(Color(0xFF4A6A9A), Color(0xFF1A0F3A), dn)
    val skyHorizon = lerp(Color(0xFFFF9966), Color(0xFF3A1A6A), dn)
    val groundColor = lerp(Color(0xFF4A4A5A), Color(0xFF12082A), dn)
    val groundFar = lerp(Color(0xFF2A2A3A), Color(0xFF05050F), dn)
    val roadColor = lerp(Color(0xFF55556A), Color(0xFF22223A), dn)

    // Небо
    drawRect(
        Brush.verticalGradient(listOf(skyTop, skyMid, skyHorizon), 0f, horizonY),
        Offset.Zero, Size(W, horizonY)
    )

    // Облака (параллакс)
    for (c in game.clouds) {
        drawOval(Color.White.copy(alpha = 0.15f + 0.1f * (1f - dn)),
            Offset(c.x * W + shakeX, c.y * H + shakeY),
            Size(c.w * W, c.h * H))
    }

    // Солнце/луна
    val sunX = W * 0.75f
    val sunY = horizonY * (0.4f + 0.2f * dn)
    val sunColor = lerp(Color(0xFFFFEE88), Color(0xFFFFF4C0), dn)
    drawCircle(sunColor.copy(alpha = 0.15f), W * 0.12f, Offset(sunX, sunY))
    drawCircle(sunColor, W * 0.06f, Offset(sunX, sunY))

    // Звёзды
    if (dn > 0.3f) {
        for (s in game.stars) {
            val alpha = ((dn - 0.3f) / 0.7f) * (0.4f + 0.6f * abs(sin(game.time * 2f + s.twinkle)))
            drawCircle(Color.White.copy(alpha = alpha), s.size, Offset(s.x * W, s.y * H))
        }
    }

    // Параллакс-город
    for (b in game.buildings) {
        val layerSpeed = 0.02f + b.layer * 0.015f
        val offset = (game.distance * layerSpeed) % 1f
        var bx = ((b.x - offset + 1f) % 1f) * W
        if (bx > W) bx -= W
        val bh = b.h * horizonY
        val bw = b.w * W
        val layerAlpha = 0.4f + b.layer * 0.2f
        val buildingColor = lerp(Color(0xFF2A2A4A), Color(0xFF0F0A22), dn)
        drawRect(buildingColor.copy(alpha = layerAlpha),
            Offset(bx + shakeX, horizonY - bh + shakeY), Size(bw, bh))
        val cols = (bw / 8f).toInt().coerceAtLeast(1)
        val rows = (bh / 12f).toInt().coerceAtLeast(1)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val lit = ((r * 7 + c * 13 + (b.windowPhase * 10).toInt() + (game.time * 1.5f).toInt()) % 5) == 0
                if (lit) {
                    val wx = bx + 4 + c * 8 + shakeX
                    val wy = horizonY - bh + 6 + r * 12 + shakeY
                    val winColor = lerp(Color(0xFFFFDD88).copy(alpha = 0.6f),
                        Color(0xFFFFD700).copy(alpha = 0.7f), dn)
                    drawRect(winColor, Offset(wx, wy), Size(4f, 6f))
                }
            }
        }
    }

    // Туман
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Transparent, lerp(Color(0xFFAA99BB).copy(alpha = 0.3f),
                Color(0xFF4433AA).copy(alpha = 0.4f), dn), Color.Transparent),
            horizonY - H * 0.08f, horizonY + H * 0.04f
        ),
        Offset(0f, horizonY - H * 0.08f), Size(W, H * 0.12f)
    )

    // Земля
    drawRect(
        Brush.verticalGradient(listOf(groundColor, groundFar), horizonY, H),
        Offset(0f, horizonY), Size(W, H - horizonY)
    )

    // Дорога
    val halfW = 1.5f
    val (nl, _) = proj(0f, -halfW); val (nr, _) = proj(0f, halfW)
    val (fl, _) = proj(FAR_Z, -halfW); val (fr, _) = proj(FAR_Z, halfW)
    val roadPath = Path().apply {
        moveTo(nl.x, nl.y); lineTo(nr.x, nr.y)
        lineTo(fr.x, fr.y); lineTo(fl.x, fl.y); close()
    }
    drawPath(roadPath, roadColor)

    // Мокрое отражение полос
    for (i in 0 until 3) {
        val z = 5f + i * 20f
        val (pl, _) = proj(z, -halfW * 0.85f)
        val (pr, _) = proj(z, halfW * 0.85f)
        drawLine(lerp(Color.White.copy(alpha = 0.08f), Color(0xFF00AAFF).copy(alpha = 0.15f), dn),
            pl, pr, W * 0.02f)
    }

    // Бегущие штрихи
    val dashLen = 4f
    val dashOffset = (game.distance % dashLen)
    var z = dashOffset - dashLen
    while (z < FAR_Z) {
        val z1 = max(0f, z)
        val z2 = max(0f, z + dashLen * 0.6f)
        if (z2 > 0.5f) {
            for (off in listOf(-0.5f, 0.5f)) {
                val (p1, _) = proj(z1, off)
                val (p2, _) = proj(z2, off)
                drawLine(Color(0xFFFFAA00).copy(alpha = 0.75f), p1, p2,
                    (W * 0.008f).coerceAtLeast(1.5f), StrokeCap.Round)
            }
        }
        z += dashLen
    }

    // Бордюры
    for (off in listOf(-halfW, halfW)) {
        val (n, _) = proj(0f, off); val (f, _) = proj(FAR_Z, off)
        val glowColor = lerp(Color(0xFFFF00FF), Color(0xFF00FFFF), dn)
        drawLine(glowColor.copy(alpha = 0.25f), n, f, W * 0.028f)
        drawLine(glowColor.copy(alpha = 0.5f), n, f, W * 0.016f)
        drawLine(glowColor, n, f, W * 0.008f)
    }

    // Отражения объектов на дороге (перевёрнутые, полупрозрачные)
    for (r in game.reflections) {
        val (pos, scale) = proj(r.z, r.lane - 1f)
        val s = W * 0.22f * scale
        val reflH = s * r.height * 0.5f
        drawRect(r.color.copy(alpha = 0.15f),
            Offset(pos.x - s * 0.3f, pos.y),
            Size(s * 0.6f, reflH))
    }

    // ── Объекты
    data class Item(val z: Float, val draw: () -> Unit)
    val items = mutableListOf<Item>()

    for (o in game.obstacles) {
        if (o.z < -1f || o.z > FAR_Z) continue
        val (pos, scale) = proj(o.z, o.lane - 1f)
        val s = W * 0.22f * scale
        items.add(Item(o.z) {
            when (o.type) {
                ObstacleType.OVERHEAD_BAR -> {
                    val w = s * 1.0f
                    val h = s * 0.18f
                    val barY = pos.y - s * 1.2f
                    drawRect(Color(0xFF666666),
                        Offset(pos.x - w * 0.55f, barY), Size(w * 0.06f, s * 1.2f))
                    drawRect(Color(0xFF666666),
                        Offset(pos.x + w * 0.49f, barY), Size(w * 0.06f, s * 1.2f))
                    drawRoundRect(
                        Brush.verticalGradient(listOf(Color(0xFFFFDD00), Color(0xFFAA7700))),
                        Offset(pos.x - w / 2, barY), Size(w, h), CornerRadius(h * 0.3f))
                    for (i in 0 until 6) {
                        val sx = pos.x - w / 2 + (w / 6) * i + w / 6 * 0.2f
                        drawRect(Color.Black.copy(alpha = 0.5f),
                            Offset(sx, barY + h * 0.15f), Size(w / 6 * 0.4f, h * 0.7f))
                    }
                }
                ObstacleType.LOW_BARRIER -> {
                    val w = s; val h = s * 0.5f
                    drawOval(Color.Black.copy(alpha = 0.5f),
                        Offset(pos.x - w * 0.55f, pos.y - h * 0.15f), Size(w * 1.1f, h * 0.4f))
                    drawRoundRect(
                        Brush.verticalGradient(listOf(Color(0xFFFFAA00), Color(0xFFCC5500))),
                        Offset(pos.x - w / 2, pos.y - h), Size(w, h), CornerRadius(h * 0.15f))
                    for (i in 0 until 4) {
                        val sx = pos.x - w / 2 + (w / 4) * i + w / 4 * 0.2f
                        drawRect(Color.Black.copy(alpha = 0.6f),
                            Offset(sx, pos.y - h * 0.85f), Size(w / 4 * 0.5f, h * 0.6f))
                    }
                    drawLine(Color.White.copy(alpha = 0.5f),
                        Offset(pos.x - w * 0.4f, pos.y - h * 0.95f),
                        Offset(pos.x + w * 0.4f, pos.y - h * 0.95f), 2f)
                }
                ObstacleType.HIGH_TRAIN, ObstacleType.ONCOMING_TRAIN -> {
                    val w = s * 0.85f; val h = s * 2.3f
                    val isOncoming = o.type == ObstacleType.ONCOMING_TRAIN
                    val bodyColor1 = if (isOncoming) Color(0xFFFF3333) else Color(0xFFAA1111)
                    val bodyColor2 = if (isOncoming) Color(0xFF880000) else Color(0xFF550000)
                    drawOval(Color.Black.copy(alpha = 0.55f),
                        Offset(pos.x - w * 0.8f, pos.y - h * 0.1f), Size(w * 1.6f, h * 0.28f))
                    drawRoundRect(
                        Brush.verticalGradient(listOf(bodyColor1, bodyColor2)),
                        Offset(pos.x - w / 2, pos.y - h), Size(w, h), CornerRadius(w * 0.12f))
                    drawRoundRect(if (isOncoming) Color(0xFFFF6666) else Color(0xFFDD3333),
                        Offset(pos.x - w / 2, pos.y - h), Size(w, h * 0.08f), CornerRadius(w * 0.12f))
                    val winH = h * 0.18f
                    for (i in 0 until 4) {
                        val wy = pos.y - h * 0.88f + winH * 1.4f * i
                        drawRoundRect(Color(0xFF0A1A2A),
                            Offset(pos.x - w * 0.35f, wy), Size(w * 0.7f, winH), CornerRadius(4f))
                        drawRoundRect(Color(0xFF00AAFF).copy(alpha = 0.35f),
                            Offset(pos.x - w * 0.3f, wy + winH * 0.15f),
                            Size(w * 0.25f, winH * 0.5f), CornerRadius(2f))
                    }
                    drawRect(if (isOncoming) Color(0xFFFFFFFF) else Color(0xFFFFDD00),
                        Offset(pos.x - w / 2, pos.y - h * 0.18f), Size(w, h * 0.06f))
                    val lightAlpha = 0.6f + 0.4f * dn
                    drawCircle(Color(0xFFFFFFAA).copy(alpha = 0.5f * lightAlpha),
                        w * 0.15f, Offset(pos.x - w * 0.25f, pos.y - h * 0.05f))
                    drawCircle(Color(0xFFFFFFAA).copy(alpha = 0.5f * lightAlpha),
                        w * 0.15f, Offset(pos.x + w * 0.25f, pos.y - h * 0.05f))
                    drawCircle(Color.White, w * 0.07f, Offset(pos.x - w * 0.25f, pos.y - h * 0.05f))
                    drawCircle(Color.White, w * 0.07f, Offset(pos.x + w * 0.25f, pos.y - h * 0.05f))
                    drawCircle(Color(0xFF111111), w * 0.1f, Offset(pos.x - w * 0.3f, pos.y - h * 0.02f))
                    drawCircle(Color(0xFF111111), w * 0.1f, Offset(pos.x + w * 0.3f, pos.y - h * 0.02f))
                }
            }
        })
    }

    for (c in game.coins) {
        if (c.collected || c.z < -1f || c.z > FAR_Z) continue
        val (pos, scale) = proj(c.z, c.lane - 1f)
        val r = W * 0.055f * scale
        val coinPhase = (game.time * 3f + c.z * 0.1f)
        val widthFactor = abs(cos(coinPhase))
        items.add(Item(c.z) {
            drawCircle(Color(0xFFFFD700).copy(alpha = 0.15f), r * 2.5f,
                Offset(pos.x, pos.y - r * 1.5f))
            drawCircle(Color(0xFFFFD700).copy(alpha = 0.3f), r * 1.7f,
                Offset(pos.x, pos.y - r * 1.5f))
            drawOval(Color(0xFFFFD700),
                Offset(pos.x - r * widthFactor, pos.y - r * 1.5f - r),
                Size(r * 2f * widthFactor, r * 2f))
            drawOval(Color(0xFFFFAA00),
                Offset(pos.x - r * widthFactor * 0.6f, pos.y - r * 1.5f - r * 0.6f),
                Size(r * 1.2f * widthFactor, r * 1.2f))
            drawCircle(Color.White.copy(alpha = 0.7f), r * 0.15f * widthFactor,
                Offset(pos.x - r * widthFactor * 0.4f, pos.y - r * 1.5f - r * 0.4f))
        })
    }

    for (p in game.powerUps) {
        if (p.collected || p.z < -1f || p.z > FAR_Z) continue
        val (pos, scale) = proj(p.z, p.lane - 1f)
        val r = W * 0.065f * scale
        val pulse = 0.8f + 0.2f * sin(game.time * 6f)
        items.add(Item(p.z) {
            val color = if (p.type == PowerType.SHIELD) Color(0xFF00AAFF) else Color(0xFFFF33AA)
            drawCircle(color.copy(alpha = 0.25f), r * 2.2f * pulse, Offset(pos.x, pos.y - r * 1.5f))
            drawCircle(color.copy(alpha = 0.5f), r * 1.4f * pulse, Offset(pos.x, pos.y - r * 1.5f))
            if (p.type == PowerType.SHIELD) {
                val path = Path().apply {
                    moveTo(pos.x, pos.y - r * 2.4f)
                    lineTo(pos.x + r, pos.y - r * 1.5f)
                    lineTo(pos.x, pos.y - r * 0.6f)
                    lineTo(pos.x - r, pos.y - r * 1.5f)
                    close()
                }
                drawPath(path, color)
                drawPath(path, Color.White, style = Stroke(2f))
            } else {
                drawCircle(color, r, Offset(pos.x, pos.y - r * 1.5f))
                drawCircle(Color.White, r * 0.5f, Offset(pos.x, pos.y - r * 1.5f))
                drawRect(color, Offset(pos.x - r * 0.15f, pos.y - r * 1.8f), Size(r * 0.3f, r * 0.6f))
            }
        })
    }

    for (p in game.particles) {
        val (pos, scale) = proj(PLAYER_Z, p.x)
        val lifeRatio = (p.life / p.maxLife).coerceIn(0f, 1f)
        val r = W * 0.018f * scale * lifeRatio * p.size
        drawCircle(p.color.copy(alpha = lifeRatio), r,
            Offset(pos.x + p.x * 10f, pos.y + p.y * 40f))
    }

    // ── Игрок
    val (pPos, pScale) = proj(PLAYER_Z, game.playerX - 1f)
    val jumpPx = game.playerY * pScale * W * 0.12f
    val py = pPos.y - jumpPx
    val ps = W * 0.19f * pScale
    val legSwing = sin(game.runPhase) * if (game.onGround) 1f else 0.3f
    val slideScale = if (game.isSliding) 0.5f else 1f

    // Цвет скина
    val skinColors = listOf(
        Pair(Color(0xFF00CCFF), Color(0xFF0066AA)),
        Pair(Color(0xFFFF33AA), Color(0xFF880044)),
        Pair(Color(0xFF33FF88), Color(0xFF006622)),
        Pair(Color(0xFFFFDD00), Color(0xFF886600))
    )
    val skin = skinColors[game.skinIndex]

    items.add(Item(PLAYER_Z) {
        val shadowA = (1f - game.playerY * 0.4f).coerceIn(0.15f, 0.55f)
        drawOval(Color.Black.copy(alpha = shadowA),
            Offset(pPos.x - ps * 0.5f, pPos.y - ps * 0.1f), Size(ps, ps * 0.3f))

        if (game.shieldTime > 0f) {
            val auraAlpha = 0.3f + 0.2f * sin(game.time * 6f)
            drawCircle(Color(0xFF00AAFF).copy(alpha = auraAlpha),
                ps * 1.4f, Offset(pPos.x, py - ps * 0.9f))
            drawCircle(Color(0xFF00AAFF), ps * 1.4f, Offset(pPos.x, py - ps * 0.9f),
                style = Stroke(2f))
        }

        val leanX = game.lean * ps * 0.15f

        val legTop = py - ps * 0.3f
        val legH = ps * 0.35f * slideScale
        val legW = ps * 0.22f
        drawRoundRect(Color(0xFF003366),
            Offset(pPos.x - ps * 0.28f + legSwing * ps * 0.1f + leanX, legTop),
            Size(legW, legH), CornerRadius(legW * 0.3f))
        drawRoundRect(Color(0xFF003366),
            Offset(pPos.x + ps * 0.06f - legSwing * ps * 0.1f + leanX, legTop),
            Size(legW, legH), CornerRadius(legW * 0.3f))
        drawRoundRect(Color(0xFFFF00FF),
            Offset(pPos.x - ps * 0.30f + legSwing * ps * 0.1f + leanX, legTop + legH * 0.75f),
            Size(legW * 1.1f, legH * 0.3f), CornerRadius(legH * 0.1f))
        drawRoundRect(Color(0xFFFF00FF),
            Offset(pPos.x + ps * 0.04f - legSwing * ps * 0.1f + leanX, legTop + legH * 0.75f),
            Size(legW * 1.1f, legH * 0.3f), CornerRadius(legH * 0.1f))

        val bodyH = ps * 0.85f * slideScale
        val bodyY = py - bodyH
        drawRoundRect(
            Brush.verticalGradient(listOf(skin.first, skin.second)),
            Offset(pPos.x - ps * 0.35f + leanX, bodyY),
            Size(ps * 0.7f, bodyH),
            CornerRadius(ps * 0.18f * slideScale)
        )
        drawRect(Color(0xFFFF00FF),
            Offset(pPos.x - ps * 0.35f + leanX, bodyY + bodyH * 0.25f),
            Size(ps * 0.7f, ps * 0.08f))

        val armH = ps * 0.45f * slideScale
        val armW = ps * 0.16f
        val armY = bodyY - armH * 0.3f
        drawRoundRect(skin.first,
            Offset(pPos.x - ps * 0.48f + leanX, armY + legSwing * ps * 0.1f),
            Size(armW, armH), CornerRadius(armW * 0.5f))
        drawRoundRect(skin.first,
            Offset(pPos.x + ps * 0.32f + leanX, armY - legSwing * ps * 0.1f),
            Size(armW, armH), CornerRadius(armW * 0.5f))

        val headY = if (game.isSliding) py - ps * 0.7f else py - ps * 1.15f
        drawCircle(Color(0xFFFFDDBB), ps * 0.24f * slideScale, Offset(pPos.x + leanX, headY))
        drawRoundRect(Color(0xFF222222),
            Offset(pPos.x - ps * 0.24f * slideScale + leanX, headY - ps * 0.25f * slideScale),
            Size(ps * 0.48f * slideScale, ps * 0.18f * slideScale),
            CornerRadius(ps * 0.08f * slideScale))
        drawCircle(Color.Black, ps * 0.03f * slideScale,
            Offset(pPos.x - ps * 0.08f * slideScale + leanX, headY))
        drawCircle(Color.Black, ps * 0.03f * slideScale,
            Offset(pPos.x + ps * 0.08f * slideScale + leanX, headY))
    })

    items.sortByDescending { it.z }
    for (it in items) it.draw()

    // Дождь
    for (d in game.rain) {
        val dropY = ((d.y + game.time * d.speed * 0.5f) % 1f) * H
        drawLine(Color(0xFF88AAFF).copy(alpha = 0.4f),
            Offset(d.x * W, dropY),
            Offset(d.x * W - 6f, dropY + d.len * H), 1.5f, StrokeCap.Round)
    }

    // Молния
    if (game.lightningFlash > 0f) {
        val flashAlpha = game.lightningFlash * 0.7f
        drawRect(Color.White.copy(alpha = flashAlpha * 0.3f), Offset.Zero, Size(W, H))
        val boltX = W * 0.3f
        val boltPath = Path().apply {
            moveTo(boltX, 0f)
            lineTo(boltX - W * 0.02f, horizonY * 0.3f)
            lineTo(boltX + W * 0.02f, horizonY * 0.35f)
            lineTo(boltX - W * 0.01f, horizonY * 0.6f)
            lineTo(boltX + W * 0.015f, horizonY * 0.65f)
            lineTo(boltX, horizonY * 0.85f)
        }
        drawPath(boltPath, Color(0xFFEEEEFF).copy(alpha = flashAlpha),
            style = Stroke(3f, cap = StrokeCap.Round))
    }

    // Скоростные линии
    for (s in game.speedLines) {
        val lineX = s.x * W
        val lineY = s.y * H
        drawLine(Color.White.copy(alpha = s.alpha * 0.5f),
            Offset(lineX, lineY), Offset(lineX, lineY + s.len * H), 2f, StrokeCap.Round)
    }

    // Slow-mo эффект — тонировка
    if (game.slowmoTime > 0f) {
        drawRect(Color(0xFF0044AA).copy(alpha = 0.2f), Offset.Zero, Size(W, H))
    }

    // Виньетка
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent, Color.Black.copy(alpha = 0.45f))
        ), Offset.Zero, Size(W, H)
    )

    // Вспышка при game over
    if (game.flash > 0f) {
        drawRect(Color(0xFFFF3333).copy(alpha = game.flash * 0.4f), Offset.Zero, Size(W, H))
    }
}
