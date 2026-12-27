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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

// ───────────────────────────── Константы мира ─────────────────────────────
private const val PLAYER_Z = 4f
private const val FAR_Z = 90f
private const val FOCAL = 6f
private const val LANE_COUNT = 3
private const val LANE_SPREAD = 0.28f

// ───────────────────────────── Модель данных ─────────────────────────────
data class Obstacle(var lane: Int, var z: Float, var height: Float, var passed: Boolean = false)
data class Coin(var lane: Int, var z: Float, var collected: Boolean = false)

class Game {
    var playerLane = 1
    var playerX = 1f
    var playerY = 0f
    var playerVy = 0f
    var onGround = true

    val obstacles = mutableListOf<Obstacle>()
    val coins = mutableListOf<Coin>()

    var speed = 30f
    var distance = 0f
    var score = 0
    var gameOver = false
    var bestScore = 0

    private var spawnTimer = 0f
    private var coinTimer = 0f

    fun reset() {
        playerLane = 1; playerX = 1f
        playerY = 0f; playerVy = 0f; onGround = true
        obstacles.clear(); coins.clear()
        speed = 30f; distance = 0f; score = 0
        gameOver = false; spawnTimer = 0f; coinTimer = 0f
    }

    fun jump() { if (onGround && !gameOver) { playerVy = 15f; onGround = false } }
    fun moveLeft() { if (!gameOver && playerLane > 0) playerLane-- }
    fun moveRight() { if (!gameOver && playerLane < LANE_COUNT - 1) playerLane++ }

    fun update(dt: Float) {
        if (gameOver) return

        speed = 30f + min(distance * 0.05f, 45f)
        distance += speed * dt
        score = max(score, distance.toInt())

        playerX += (playerLane - playerX) * min(1f, dt * 15f)

        if (!onGround) {
            playerY += playerVy * dt
            playerVy -= 50f * dt
            if (playerY <= 0f) { playerY = 0f; playerVy = 0f; onGround = true }
        }

        val obsRm = mutableListOf<Obstacle>()
        for (o in obstacles) {
            o.z -= speed * dt
            if (o.z < -2f) { obsRm.add(o); continue }

            if (!o.passed && abs(o.z - PLAYER_Z) < 2f) {
                val sameLane = abs(o.lane - playerX) < 0.4f
                if (sameLane && playerY < o.height * 0.9f) {
                    gameOver = true
                    bestScore = max(bestScore, score)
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
                score += 10
                coinRm.add(c)
            }
        }
        coins.removeAll(coinRm)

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

        Column(
            Modifier.align(Alignment.TopCenter).padding(top = 48.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("SCORE", color = Color(0xFFFFAA00), fontSize = 14.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text("${game.score}", color = Color.White, fontSize = 36.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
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

    fun proj(z: Float, lane: Float): Pair<Offset, Float> {
        val scale = FOCAL / (z + FOCAL)
        val y = horizonY + (H - horizonY) * scale
        val x = cx + lane * W * LANE_SPREAD * scale
        return Offset(x, y) to scale
    }

    // Небо
    drawRect(
        Brush.verticalGradient(
            listOf(Color(0xFF0F0F2F), Color(0xFF2A1A5A), Color(0xFF4A2A7A)),
            0f, horizonY
        ), Offset.Zero, Size(W, horizonY)
    )

    // Силуэт города
    val skyline = Path().apply {
        moveTo(0f, horizonY)
        var x = 0f; var i = 0
        while (x < W) {
            val bh = (15f + (i * 37 % 50)) * H / 1000f
            val bw = 15f + (i * 23 % 30)
            lineTo(x, horizonY - bh); lineTo(x + bw, horizonY - bh)
            lineTo(x + bw, horizonY)
            x += bw; i++
        }
        lineTo(W, horizonY); close()
    }
    drawPath(skyline, Color(0xFF1A0F2F))

    // Земля
    drawRect(
        Brush.verticalGradient(listOf(Color(0xFF1A0F2F), Color(0xFF0A0A1A)), horizonY, H),
        Offset(0f, horizonY), Size(W, H - horizonY)
    )

    // Дорога
    val halfW = 1.5f
    val (nl, _) = proj(0f, -halfW); val (nr, _) = proj(0f, halfW)
    val (fl, _) = proj(FAR_Z, -halfW); val (fr, _) = proj(FAR_Z, halfW)
    drawPath(Path().apply {
        moveTo(nl.x, nl.y); lineTo(nr.x, nr.y)
        lineTo(fr.x, fr.y); lineTo(fl.x, fl.y); close()
    }, Color(0xFF2A2A3A))

    // Разделители полос
    for (off in listOf(-0.5f, 0.5f)) {
        val (n, _) = proj(0f, off); val (f, _) = proj(FAR_Z, off)
        drawLine(Color(0xFFAA8800).copy(alpha = 0.8f), n, f, W * 0.008f)
    }

    // Бордюры
    for (off in listOf(-halfW, halfW)) {
        val (n, _) = proj(0f, off); val (f, _) = proj(FAR_Z, off)
        drawLine(Color(0xFFFF00FF).copy(alpha = 0.6f), n, f, W * 0.012f)
    }

    // Объекты
    data class Item(val z: Float, val draw: () -> Unit)
    val items = mutableListOf<Item>()

    for (o in game.obstacles) {
        if (o.z < -1f || o.z > FAR_Z) continue
        val (pos, scale) = proj(o.z, o.lane - 1f)
        val s = W * 0.22f * scale
        items.add(Item(o.z) {
            if (o.height < 2f) {
                val w = s; val h = s * 0.5f
                drawOval(Color.Black.copy(alpha = 0.4f),
                    Offset(pos.x - w * 0.55f, pos.y - h * 0.15f), Size(w * 1.1f, h * 0.4f))
                drawRect(Color(0xFFFF6B35), Offset(pos.x - w / 2, pos.y - h), Size(w, h))
                drawRect(Color(0xFFFFAA00), Offset(pos.x - w / 2, pos.y - h), Size(w, h * 0.25f))
                for (i in 0 until 3) {
                    val sx = pos.x - w / 2 + (w / 3) * i + w / 3 * 0.3f
                    drawRect(Color.Black.copy(alpha = 0.5f),
                        Offset(sx, pos.y - h * 0.75f), Size(w / 3 * 0.4f, h * 0.5f))
                }
            } else {
                val w = s * 0.75f; val h = s * 1.9f
                drawOval(Color.Black.copy(alpha = 0.4f),
                    Offset(pos.x - w * 0.7f, pos.y - h * 0.1f), Size(w * 1.4f, h * 0.25f))
                drawRect(Color(0xFF8B0000), Offset(pos.x - w / 2, pos.y - h), Size(w, h))
                drawRect(Color(0xFFFF3333), Offset(pos.x - w / 2, pos.y - h), Size(w, h * 0.12f))
                drawRect(Color(0xFF330000),
                    Offset(pos.x - w * 0.3f, pos.y - h * 0.75f), Size(w * 0.6f, h * 0.35f))
            }
        })
    }

    for (c in game.coins) {
        if (c.collected || c.z < -1f || c.z > FAR_Z) continue
        val (pos, scale) = proj(c.z, c.lane - 1f)
        val r = W * 0.055f * scale
        items.add(Item(c.z) {
            drawCircle(Color(0xFFFFD700).copy(alpha = 0.3f), r * 1.8f,
                Offset(pos.x, pos.y - r * 1.5f))
            drawCircle(Color(0xFFFFD700), r, Offset(pos.x, pos.y - r * 1.5f))
            drawCircle(Color(0xFFFFAA00), r * 0.55f, Offset(pos.x, pos.y - r * 1.5f))
        })
    }

    // Игрок
    val (pPos, pScale) = proj(PLAYER_Z, game.playerX - 1f)
    val jumpPx = game.playerY * pScale * W * 0.12f
    val py = pPos.y - jumpPx
    val ps = W * 0.19f * pScale
    items.add(Item(PLAYER_Z) {
        val shadowA = (1f - game.playerY * 0.4f).coerceIn(0.15f, 0.5f)
        drawOval(Color.Black.copy(alpha = shadowA),
            Offset(pPos.x - ps * 0.5f, pPos.y - ps * 0.1f), Size(ps, ps * 0.3f))
        drawRoundRect(Color(0xFF00AAFF),
            Offset(pPos.x - ps * 0.35f, py - ps), Size(ps * 0.7f, ps),
            CornerRadius(ps * 0.15f))
        drawRect(Color(0xFF003366),
            Offset(pPos.x - ps * 0.28f, py - ps * 0.3f), Size(ps * 0.56f, ps * 0.3f))
        drawCircle(Color(0xFFFFDDBB), ps * 0.24f, Offset(pPos.x, py - ps * 1.15f))
        drawRect(Color(0xFF222222),
            Offset(pPos.x - ps * 0.22f, py - ps * 1.38f), Size(ps * 0.44f, ps * 0.16f))
        drawRect(Color(0xFFFF00FF),
            Offset(pPos.x - ps * 0.28f, py - ps * 0.1f), Size(ps * 0.2f, ps * 0.1f))
        drawRect(Color(0xFFFF00FF),
            Offset(pPos.x + ps * 0.08f, py - ps * 0.1f), Size(ps * 0.2f, ps * 0.1f))
    })

    // Рисуем всё по порядку (дальние → ближние)
    items.sortByDescending { it.z }
    for (it in items) it.draw()

    // Виньетка
    drawRect(
        Brush.verticalGradient(
            listOf(Color.Black.copy(alpha = 0.3f), Color.Transparent, Color.Black.copy(alpha = 0.4f))
        ), Offset.Zero, Size(W, H)
    )
}
