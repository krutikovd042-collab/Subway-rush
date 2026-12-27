package com.example.runner

import android.os.Bundle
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

// ───────────────────────────── Константы ─────────────────────────────
private const val PLAYER_Z = 4f
private const val FAR_Z = 90f
private const val FOCAL = 6f
private const val LANE_COUNT = 3
private const val LANE_SPREAD = 0.28f

// ───────────────────────────── Модели ─────────────────────────────
data class Obstacle(var lane: Int, var z: Float, var height: Float, var passed: Boolean = false)
data class Coin(var lane: Int, var z: Float, var collected: Boolean = false)
data class Particle(var x: Float, var y: Float, var vx: Float, var vy: Float, var life: Float, var color: Color)
data class Star(var x: Float, var y: Float, var size: Float, var twinkle: Float)

class Game {
    var playerLane = 1
    var playerX = 1f
    var playerY = 0f
    var playerVy = 0f
    var onGround = true
    var lean = 0f              // наклон при смене полосы
    var runPhase = 0f          // фаза бега (для ног)

    val obstacles = mutableListOf<Obstacle>()
    val coins = mutableListOf<Coin>()
    val particles = mutableListOf<Particle>()
    val stars = mutableListOf<Star>()

    var speed = 30f
    var distance = 0f
    var score = 0
    var gameOver = false
    var bestScore = 0
    var shake = 0f             // тряска экрана
    var scorePulse = 0f        // пульсация счёта
    var flash = 0f             // вспышка при game over
    var time = 0f              // общее время для анимаций
    var streak = 0             // монеты подряд

    private var spawnTimer = 0f
    private var coinTimer = 0f

    init {
        // Звёзды на небе
        repeat(60) {
            stars.add(Star(Random.nextFloat(), Random.nextFloat() * 0.32f,
                1f + Random.nextFloat() * 2f, Random.nextFloat() * 6.28f))
        }
    }

    fun reset() {
        playerLane = 1; playerX = 1f
        playerY = 0f; playerVy = 0f; onGround = true
        obstacles.clear(); coins.clear(); particles.clear()
        speed = 30f; distance = 0f; score = 0
        gameOver = false; spawnTimer = 0f; coinTimer = 0f
        shake = 0f; scorePulse = 0f; flash = 0f; streak = 0
    }

    fun jump() { if (onGround && !gameOver) { playerVy = 15f; onGround = false } }
    fun moveLeft() { if (!gameOver && playerLane > 0) { playerLane--; lean = -1f } }
    fun moveRight() { if (!gameOver && playerLane < LANE_COUNT - 1) { playerLane++; lean = 1f } }

    fun update(dt: Float) {
        time += dt
        if (gameOver) {
            shake = max(0f, shake - dt * 3f)
            flash = max(0f, flash - dt * 2f)
            return
        }

        speed = 30f + min(distance * 0.05f, 45f)
        distance += speed * dt
        score = max(score, distance.toInt())
        runPhase += dt * speed * 0.4f

        playerX += (playerLane - playerX) * min(1f, dt * 15f)
        lean += (0f - lean) * min(1f, dt * 10f)
        scorePulse = max(0f, scorePulse - dt * 4f)
        shake = max(0f, shake - dt * 4f)

        if (!onGround) {
            playerY += playerVy * dt
            playerVy -= 50f * dt
            if (playerY <= 0f) {
                playerY = 0f; playerVy = 0f; onGround = true
                // облачко пыли при приземлении
                repeat(6) {
                    particles.add(Particle(0f, 0f, Random.nextFloat() * 0.6f - 0.3f,
                        -Random.nextFloat() * 0.5f, 0.4f, Color(0xFFAAAAAA)))
                }
            }
        }

        val obsRm = mutableListOf<Obstacle>()
        for (o in obstacles) {
            o.z -= speed * dt
            if (o.z < -2f) { obsRm.add(o); continue }
            if (!o.passed && abs(o.z - PLAYER_Z) < 2f) {
                if (abs(o.lane - playerX) < 0.4f && playerY < o.height * 0.9f) {
                    gameOver = true
                    bestScore = max(bestScore, score)
                    shake = 1f
                    flash = 1f
                    repeat(20) {
                        particles.add(Particle(playerX - 1f, 0f,
                            Random.nextFloat() * 1.2f - 0.6f, -Random.nextFloat(), 0.8f, Color(0xFFFF5533)))
                    }
                }
            }
            if (o.z < PLAYER_Z - 2f) o.passed = true
        }
        obstacles.removeAll(obsRm)

        val coinRm = mutableListOf<Coin>()
        for (c in coins) {
            c.z -= speed * dt
            if (c.z < -2f) { coinRm.add(c); continue }
            if (!c.collected && abs(c.z - PLAYER_Z) < 2f &&
                abs(c.lane - playerX) < 0.5f && playerY < 2.5f
            ) {
                c.collected = true
                streak++
                score += 10 + min(streak, 10) * 2
                scorePulse = 1f
                // искры от монеты
                repeat(10) {
                    particles.add(Particle(c.lane - 1f, -0.5f,
                        Random.nextFloat() * 0.8f - 0.4f, -Random.nextFloat() * 0.8f, 0.5f, Color(0xFFFFD700)))
                }
                coinRm.add(c)
            }
        }
        coins.removeAll(coinRm)

        // Частицы
        val partRm = mutableListOf<Particle>()
        for (p in particles) {
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.vy += 2f * dt
            p.life -= dt
            if (p.life <= 0f) partRm.add(p)
        }
        particles.removeAll(partRm)

        // Если монету не собрали — сбрасываем серию
        if (coins.none { it.z < PLAYER_Z - 2f && !it.collected }) streak = 0

        spawnTimer -= dt
        if (spawnTimer <= 0f) { spawnObstacle(); spawnTimer = max(0.7f, 1.6f - distance / 800f) }
        coinTimer -= dt
        if (coinTimer <= 0f) { spawnCoin(); coinTimer = 0.6f + Random.nextFloat() * 0.5f }
    }

    private fun spawnObstacle() {
        val lane = Random.nextInt(LANE_COUNT)
        val height = if (Random.nextFloat() < 0.55f) 1.2f else 2.5f
        val z = FAR_Z + Random.nextFloat() * 5f
        val blocked = mutableSetOf<Int>()
        for (o in obstacles) if (abs(o.z - z) < 15f) blocked.add(o.lane)
        if (blocked.contains(lane) || blocked.size >= 2) return
        obstacles.add(Obstacle(lane, z, height))
    }

    private fun spawnCoin() {
        val lane = Random.nextInt(LANE_COUNT)
        val z = FAR_Z - Random.nextFloat() * 15f
        if (obstacles.any { it.lane == lane && abs(it.z - z) < 5f }) return
        coins.add(Coin(lane, z))
    }
}

// ───────────────────────────── Activity ─────────────────────────────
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
    val game = remember { Game() }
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
                fontSize = (36 + game.scorePulse * 8).sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (game.streak >= 2) {
                Text("x${game.streak}", color = Color(0xFFFFD700),
                    fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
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
                Text("← →  смена полосы", color = Color(0xFFAAAAAA), fontSize = 16.sp)
                Text("↑  прыжок через барьер", color = Color(0xFFAAAAAA), fontSize = 16.sp)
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

// ───────────────────────────── Отрисовка ─────────────────────────────
fun DrawScope.drawGame(game: Game) {
    val W = size.width
    val H = size.height
    val horizonY = H * 0.32f
    val cx = W / 2f
    val shakeX = (Random.nextFloat() - 0.5f) * game.shake * 30f
    val shakeY = (Random.nextFloat() - 0.5f) * game.shake * 30f

    fun proj(z: Float, lane: Float): Pair<Offset, Float> {
        val scale = FOCAL / (z + FOCAL)
        val y = horizonY + (H - horizonY) * scale
        val x = cx + lane * W * LANE_SPREAD * scale
        return Offset(x + shakeX, y + shakeY) to scale
    }

    // Небо — градиент
    drawRect(
        Brush.verticalGradient(
            listOf(Color(0xFF05051A), Color(0xFF1A0F3A), Color(0xFF3A1A6A), Color(0xFF6A2A8A)),
            0f, horizonY
        ), Offset.Zero, Size(W, horizonY)
    )

    // Звёзды (мерцают)
    for (s in game.stars) {
        val alpha = 0.4f + 0.6f * abs(sin(game.time * 2f + s.twinkle))
        drawCircle(Color.White.copy(alpha = alpha), s.size, Offset(s.x * W, s.y * H))
    }

    // Луна
    val moonX = W * 0.82f
    val moonY = horizonY * 0.35f
    drawCircle(Color(0xFFFFF4C0).copy(alpha = 0.15f), W * 0.09f, Offset(moonX, moonY))
    drawCircle(Color(0xFFFFF4C0), W * 0.05f, Offset(moonX, moonY))
    drawCircle(Color(0xFFE8DC90), W * 0.02f, Offset(moonX + W * 0.015f, moonY - W * 0.01f))

    // Силуэт города
    val skyline = Path().apply {
        moveTo(0f, horizonY + shakeY)
        var x = 0f; var i = 0
        while (x < W) {
            val bh = (15f + (i * 37 % 50)) * H / 1000f
            val bw = 15f + (i * 23 % 30)
            lineTo(x + shakeX, horizonY - bh + shakeY)
            lineTo(x + bw + shakeX, horizonY - bh + shakeY)
            lineTo(x + bw + shakeX, horizonY + shakeY)
            x += bw; i++
        }
        lineTo(W + shakeX, horizonY + shakeY); close()
    }
    drawPath(skyline, Color(0xFF12082A))

    // Окна в городе (мигают)
    var i = 0; var x = 10f
    while (x < W) {
        val bw = 15f + (i * 23 % 30)
        val bh = (15f + (i * 37 % 50)) * H / 1000f
        if ((i + (game.time * 2).toInt()) % 3 == 0) {
            drawRect(Color(0xFFFFD700).copy(alpha = 0.5f),
                Offset(x + 4 + shakeX, horizonY - bh + 5 + shakeY), Size(4f, 5f))
        }
        x += bw; i++
    }

    // Земля
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF12082A), Color(0xFF05050F)), horizonY, H),
        Offset(0f, horizonY), Size(W, H - horizonY)
    )

    // Дорога
    val halfW = 1.5f
    val (nl, _) = proj(0f, -halfW); val (nr, _) = proj(0f, halfW)
    val (fl, _) = proj(FAR_Z, -halfW); val (fr, _) = proj(FAR_Z, halfW)
    drawPath(Path().apply {
        moveTo(nl.x, nl.y); lineTo(nr.x, nr.y)
        lineTo(fr.x, fr.y); lineTo(fl.x, fl.y); close()
    }, Color(0xFF22223A))

    // Бегущие линии дороги (штрихи)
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
                drawLine(Color(0xFFFFAA00).copy(alpha = 0.7f), p1, p2,
                    (W * 0.008f).coerceAtLeast(1.5f), StrokeCap.Round)
            }
        }
        z += dashLen
    }

    // Бордюры с свечением
    for (off in listOf(-halfW, halfW)) {
        val (n, _) = proj(0f, off); val (f, _) = proj(FAR_Z, off)
        drawLine(Color(0xFFFF00FF).copy(alpha = 0.3f), n, f, W * 0.025f)
        drawLine(Color(0xFFFF44FF), n, f, W * 0.01f)
    }

    // ── Объекты
    data class Item(val z: Float, val draw: () -> Unit)
    val items = mutableListOf<Item>()

    for (o in game.obstacles) {
        if (o.z < -1f || o.z > FAR_Z) continue
        val (pos, scale) = proj(o.z, o.lane - 1f)
        val s = W * 0.22f * scale
        items.add(Item(o.z) {
            if (o.height < 2f) {
                // Низкий барьер (прыжок)
                val w = s; val h = s * 0.5f
                drawOval(Color.Black.copy(alpha = 0.5f),
                    Offset(pos.x - w * 0.55f, pos.y - h * 0.15f), Size(w * 1.1f, h * 0.4f))
                // тень + корпус
                drawRoundRect(Color(0xFFCC5500),
                    Offset(pos.x - w / 2, pos.y - h), Size(w, h), CornerRadius(h * 0.15f))
                drawRoundRect(Color(0xFFFFAA00),
                    Offset(pos.x - w / 2, pos.y - h), Size(w, h * 0.3f), CornerRadius(h * 0.15f))
                // полосы
                for (i in 0 until 4) {
                    val sx = pos.x - w / 2 + (w / 4) * i + w / 4 * 0.2f
                    drawRect(Color.Black.copy(alpha = 0.6f),
                        Offset(sx, pos.y - h * 0.85f), Size(w / 4 * 0.5f, h * 0.6f))
                }
                // блик
                drawLine(Color.White.copy(alpha = 0.4f),
                    Offset(pos.x - w * 0.4f, pos.y - h * 0.95f),
                    Offset(pos.x + w * 0.4f, pos.y - h * 0.95f), 2f)
            } else {
                // Высокий вагон (обход)
                val w = s * 0.8f; val h = s * 2.2f
                drawOval(Color.Black.copy(alpha = 0.5f),
                    Offset(pos.x - w * 0.75f, pos.y - h * 0.1f), Size(w * 1.5f, h * 0.25f))
                // корпус
                drawRoundRect(Color(0xFF7A0000),
                    Offset(pos.x - w / 2, pos.y - h), Size(w, h), CornerRadius(w * 0.15f))
                // крыша
                drawRoundRect(Color(0xFFAA1111),
                    Offset(pos.x - w / 2, pos.y - h), Size(w, h * 0.1f), CornerRadius(w * 0.15f))
                // окна
                val winH = h * 0.2f
                for (i in 0 until 3) {
                    val wy = pos.y - h * 0.85f + winH * 1.6f * i
                    drawRoundRect(Color(0xFF1A3A5A),
                        Offset(pos.x - w * 0.35f, wy), Size(w * 0.7f, winH), CornerRadius(4f))
                    drawRoundRect(Color(0xFF00AAFF).copy(alpha = 0.4f),
                        Offset(pos.x - w * 0.3f, wy + winH * 0.15f), Size(w * 0.3f, winH * 0.5f),
                        CornerRadius(2f))
                }
                // блик
                drawLine(Color.White.copy(alpha = 0.3f),
                    Offset(pos.x - w * 0.35f, pos.y - h * 0.98f),
                    Offset(pos.x - w * 0.35f, pos.y - h * 0.15f), 2f)
            }
        })
    }

    for (c in game.coins) {
        if (c.collected || c.z < -1f || c.z > FAR_Z) continue
        val (pos, scale) = proj(c.z, c.lane - 1f)
        val r = W * 0.055f * scale
        val coinPhase = (game.time * 3f + c.z * 0.1f)
        val widthFactor = abs(cos(coinPhase))  // эффект вращения
        items.add(Item(c.z) {
            // свечение
            drawCircle(Color(0xFFFFD700).copy(alpha = 0.25f), r * 2f,
                Offset(pos.x, pos.y - r * 1.5f))
            drawCircle(Color(0xFFFFD700).copy(alpha = 0.4f), r * 1.4f,
                Offset(pos.x, pos.y - r * 1.5f))
            // монета (овал меняется по ширине)
            drawOval(Color(0xFFFFD700),
                Offset(pos.x - r * widthFactor, pos.y - r * 1.5f - r),
                Size(r * 2f * widthFactor, r * 2f))
            drawOval(Color(0xFFFFAA00),
                Offset(pos.x - r * widthFactor * 0.6f, pos.y - r * 1.5f - r * 0.6f),
                Size(r * 1.2f * widthFactor, r * 1.2f))
            // блик
            drawCircle(Color.White.copy(alpha = 0.6f), r * 0.15f * widthFactor,
                Offset(pos.x - r * widthFactor * 0.4f, pos.y - r * 1.5f - r * 0.4f))
        })
    }

    // Частицы (позади игрока)
    for (p in game.particles) {
        val (pos, scale) = proj(PLAYER_Z, p.x)
        val r = W * 0.02f * scale * p.life
        drawCircle(p.color.copy(alpha = p.life), r, Offset(pos.x + p.x * 10f, pos.y + p.y * 40f))
    }

    // ── Игрок
    val (pPos, pScale) = proj(PLAYER_Z, game.playerX - 1f)
    val jumpPx = game.playerY * pScale * W * 0.12f
    v
