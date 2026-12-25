package com.akshayapis.shadowhunt

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Whole game: levels, physics, guards with vision cones, shadow clone, gems,
 * unlockable assassins, laser traps, freeze mines, rockets, HUD and drawing.
 * Internal units are "tiles".
 */
class GameView(context: Context, private val audio: Audio) : View(context) {

    companion object {
        const val COLS = 11
        const val ROWS = 17
        const val PLAYER_R = 0.30f
        const val PLAYER_SPEED = 4.2f          // tiles / second (Shade = 1.0x)
        const val GUARD_SPEED = 2.0f
        const val VIEW_DIST = 4.6f
        const val VIEW_HALF_DEG = 38f
        const val KILL_DIST = 0.9f
        const val GEM_DIST = 0.7f
        const val CLONE_DELAY = 60             // frames (~1 s)
        const val CLONE_RESPAWN = 4f
        const val SHOT_INTERVAL = 0.8f
        const val FREEZE_TIME = 3f
        const val LASER_HIT_DIST = 0.15f
        const val LASER_COOLDOWN = 0.8f
        const val ROCKET_SPEED = 3.4f
        const val ROCKET_HIT = 0.35f
        const val SPEED_COST = 5
        const val HEALTH_COST = 8
        private val PIF = PI.toFloat()
        private val TAU = (2 * PI).toFloat()
    }

    private enum class State { PLAY, LEVEL_CLEAR, CAUGHT }

    private class Hero(
        val name: String,
        val cost: Int,          // 0 = free / always owned
        val speedMul: Float,
        val baseHp: Int,
        val color: Int
    )

    private val heroes = listOf(
        Hero("Shade", 0, 1.00f, 3, Color.parseColor("#7C4DFF")),
        Hero("Swift", 10, 1.35f, 2, Color.parseColor("#00E5FF")),
        Hero("Bulwark", 12, 0.90f, 5, Color.parseColor("#FF7043"))
    )
    private val owned = BooleanArray(3).also { it[0] = true }
    private var heroIdx = 0

    private class Guard(val pos: PointF, var angle: Float, val a: PointF, val b: PointF) {
        var target: PointF = b
        var alive = true
        var alert = 0f
        var shootCd = 0f
    }

    private class Gem(val x: Float, val y: Float)
    private class Laser(val x1: Float, val y1: Float, val x2: Float, val y2: Float)
    private class Mine(val x: Float, val y: Float) { var taken = false }
    private class Rocket(val pos: PointF, val vx: Float, val vy: Float) { var life = 4f }

    private val wall = Array(ROWS) { BooleanArray(COLS) }
    private val wallKind = Array(ROWS) { IntArray(COLS) }
    private val guards = mutableListOf<Guard>()
    private val gems = mutableListOf<Gem>()
    private val lasers = mutableListOf<Laser>()
    private val mines = mutableListOf<Mine>()
    private val rockets = mutableListOf<Rocket>()
    private val history = ArrayList<PointF>()

    private val player = PointF()
    private val clone = PointF()
    private var cloneAlive = true
    private var cloneTimer = 0f
    private var pFlash = 0f
    private var laserCd = 0f
    private var frozen = 0f
    private var rocketTimer = 4f

    private var level = 1
    private var gemCount = 0
    private var hpBonus = 0
    private var maxHp = 3
    private var hp = 3
    private var speedLevel = 0
    private var state = State.PLAY

    private var touching = false
    private var tX = 0f
    private var tY = 0f

    private var ts = 40f
    private var ox = 0f
    private var oy = 0f
    private var lastNs = 0L

    private val soundRect = RectF()
    private val btnNext = RectF()
    private val btnSpeed = RectF()
    private val btnHealth = RectF()
    private val btnHero1 = RectF()
    private val btnHero2 = RectF()
    private val btnRetry = RectF()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cone = Path()

    init {
        newGame()
    }

    private fun newGame() {
        level = 1
        gemCount = 0
        hpBonus = 0
        speedLevel = 0
        heroIdx = 0
        owned.fill(false)
        owned[0] = true
        loadLevel()
    }

    private fun hero() = heroes[heroIdx]

    private fun recalcMaxHp() {
        maxHp = hero().baseHp + hpBonus
    }

    // ---------------------------------------------------------------- level

    private fun loadLevel() {
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            wall[r][c] = r == 0 || c == 0 || r == ROWS - 1 || c == COLS - 1
            wallKind[r][c] = Random.nextInt(2)
        }
        val spawnC = COLS / 2
        val spawnR = ROWS - 3
        val density = min(0.10f + level * 0.012f, 0.26f)
        for (r in 2 until ROWS - 2) for (c in 1 until COLS - 1) {
            if (abs(c - spawnC) <= 1 && abs(r - spawnR) <= 2) continue
            if (Random.nextFloat() < density) wall[r][c] = true
        }

        // Flood fill from spawn; sealed pockets become walls so every level is solvable.
        val reach = Array(ROWS) { BooleanArray(COLS) }
        val stack = ArrayDeque<Int>()
        reach[spawnR][spawnC] = true
        stack.add(spawnR * COLS + spawnC)
        val dirs = arrayOf(intArrayOf(0, 1), intArrayOf(0, -1), intArrayOf(1, 0), intArrayOf(-1, 0))
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            val r = cur / COLS
            val c = cur % COLS
            for (d in dirs) {
                val nr = r + d[0]
                val nc = c + d[1]
                if (nr in 0 until ROWS && nc in 0 until COLS && !wall[nr][nc] && !reach[nr][nc]) {
                    reach[nr][nc] = true
                    stack.add(nr * COLS + nc)
                }
            }
        }
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            if (!wall[r][c] && !reach[r][c]) wall[r][c] = true
        }

        val free = ArrayList<Pair<Int, Int>>()
        for (r in 1 until ROWS - 1) for (c in 1 until COLS - 1) {
            if (!wall[r][c]) free.add(r to c)
        }

        guards.clear()
        gems.clear()
        history.clear()
        lasers.clear()
        mines.clear()
        rockets.clear()

        // Guards
        val far = free.filter { (r, c) ->
            hyp(c + 0.5f - (spawnC + 0.5f), r + 0.5f - (spawnR + 0.5f)) > 4f
        }.shuffled()
        val count = min(1 + level, 7)
        for (i in 0 until min(count, far.size)) {
            val (r, c) = far[i]
            val ax = c + 0.5f
            val ay = r + 0.5f
            val near = free.filter { (rr, cc) ->
                val d = hyp(cc + 0.5f - ax, rr + 0.5f - ay)
                d in 1.5f..2.8f
            }
            val bt = if (near.isEmpty()) PointF(ax, ay)
            else near.random().let { PointF(it.second + 0.5f, it.first + 0.5f) }
            guards.add(Guard(PointF(ax, ay), Random.nextFloat() * TAU, PointF(ax, ay), bt))
        }

        // Laser traps: 3-tile horizontal beams on free tiles, from level 2.
        val laserCount = min((level - 1) / 2, 4)
        repeat(laserCount) {
            val cand = free.filter { (r, c) ->
                c + 2 < COLS - 1 && !wall[r][c + 1] && !wall[r][c + 2] &&
                    hyp(c + 1.5f - spawnC, r + 0.5f - spawnR) > 3f
            }
            if (cand.isNotEmpty()) {
                val (r, c) = cand.random()
                lasers.add(Laser(c + 0.2f, r + 0.5f, c + 2.8f, r + 0.5f))
            }
        }

        // Freeze mines (walk over = guards frozen for a few seconds).
        val mineCount = min(1 + level / 3, 3)
        repeat(mineCount) {
            val (r, c) = free.random()
            if (hyp(c + 0.5f - spawnC, r + 0.5f - spawnR) > 2f) mines.add(Mine(c + 0.5f, r + 0.5f))
        }

        player.set(spawnC + 0.5f, spawnR + 0.5f)
        clone.set(player)
        cloneAlive = true
        cloneTimer = 0f
        pFlash = 0f
        laserCd = 0f
        frozen = 0f
        rocketTimer = 4f
        recalcMaxHp()
        hp = maxHp
        state = State.PLAY
    }

    // ---------------------------------------------------------------- physics helpers

    private fun hyp(x: Float, y: Float): Float = sqrt(x * x + y * y)

    private fun segDist(px: Float, py: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
        val dx = x2 - x1
        val dy = y2 - y1
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else ((px - x1) * dx + (py - y1) * dy) / len2
        val tc = t.coerceIn(0f, 1f)
        return hyp(px - (x1 + dx * tc), py - (y1 + dy * tc))
    }

    private fun solidAt(x: Float, y: Float): Boolean {
        val c = floor(x).toInt()
        val r = floor(y).toInt()
        if (r < 0 || c < 0 || r >= ROWS || c >= COLS) return true
        return wall[r][c]
    }

    private fun blocked(x: Float, y: Float, rad: Float): Boolean {
        val c0 = floor(x - rad).toInt()
        val c1 = floor(x + rad).toInt()
        val r0 = floor(y - rad).toInt()
        val r1 = floor(y + rad).toInt()
        for (r in r0..r1) for (c in c0..c1) {
            val outside = r < 0 || c < 0 || r >= ROWS || c >= COLS
            if (outside || wall[r][c]) {
                val nx = x.coerceIn(c.toFloat(), c + 1f)
                val ny = y.coerceIn(r.toFloat(), r + 1f)
                val dx = x - nx
                val dy = y - ny
                if (dx * dx + dy * dy < rad * rad) return true
            }
        }
        return false
    }

    private fun moveEntity(p: PointF, dx: Float, dy: Float, rad: Float): Boolean {
        var moved = false
        if (!blocked(p.x + dx, p.y, rad)) { p.x += dx; moved = true }
        if (!blocked(p.x, p.y + dy, rad)) { p.y += dy; moved = true }
        return moved
    }

    private fun los(ax: Float, ay: Float, bx: Float, by: Float): Boolean {
        val d = hyp(bx - ax, by - ay)
        val steps = max(1, (d / 0.12f).toInt())
        for (i in 1 until steps) {
            val t = i.toFloat() / steps
            if (solidAt(ax + (bx - ax) * t, ay + (by - ay) * t)) return false
        }
        return true
    }

    private fun sees(g: Guard, x: Float, y: Float): Boolean {
        val dx = x - g.pos.x
        val dy = y - g.pos.y
        if (hyp(dx, dy) > VIEW_DIST) return false
        var diff = atan2(dy, dx) - g.angle
        while (diff > PIF) diff -= TAU
        while (diff < -PIF) diff += TAU
        if (abs(diff) > VIEW_HALF_DEG * PIF / 180f) return false
        return los(g.pos.x, g.pos.y, x, y)
    }

    private fun turnToward(cur: Float, tgt: Float, dt: Float): Float {
        var d = tgt - cur
        while (d > PIF) d -= TAU
        while (d < -PIF) d += TAU
        val step = 6f * dt
        return cur + d.coerceIn(-step, step)
    }

    private fun playerDamage(amount: Int) {
        hp -= amount
        pFlash = 0.25f
        if (hp <= 0 && state == State.PLAY) {
            state = State.CAUGHT
            audio.play("lose")
        }
    }

    // ---------------------------------------------------------------- update

    private fun update(dt: Float) {
        if (state != State.PLAY) return

        frozen = max(0f, frozen - dt)
        laserCd = max(0f, laserCd - dt)

        // Player movement (hold finger = walk toward it).
        if (touching) {
            val dx = tX - player.x
            val dy = tY - player.y
            val len = hyp(dx, dy)
            if (len > 0.08f) {
                val speed = PLAYER_SPEED * hero().speedMul * (1f + 0.15f * speedLevel)
                val step = min(speed * dt, len)
                moveEntity(player, dx / len * step, dy / len * step, PLAYER_R)
            }
        }
        pFlash = max(0f, pFlash - dt)

        // Shadow clone replays the path about one second later.
        history.add(PointF(player.x, player.y))
        if (history.size > CLONE_DELAY) history.removeAt(0)
        if (cloneAlive) {
            clone.set(if (history.size >= CLONE_DELAY) history[0] else player)
        } else {
            cloneTimer -= dt
            if (cloneTimer <= 0f) {
                cloneAlive = true
                clone.set(player)
            }
        }

        // Laser traps: hurt the assassin, kill guards who walk into them.
        for (l in lasers) {
            if (laserCd <= 0f && segDist(player.x, player.y, l.x1, l.y1, l.x2, l.y2) < LASER_HIT_DIST) {
                laserCd = LASER_COOLDOWN
                audio.play("shot")
                playerDamage(1)
                if (state != State.PLAY) return
            }
            for (g in guards) {
                if (g.alive && segDist(g.pos.x, g.pos.y, l.x1, l.y1, l.x2, l.y2) < LASER_HIT_DIST) {
                    g.alive = false
                    gems.add(Gem(g.pos.x, g.pos.y))
                    audio.play("boom")
                }
            }
        }

        // Freeze mines: walking over one freezes all guards.
        for (m in mines) {
            if (!m.taken && hyp(m.x - player.x, m.y - player.y) < 0.5f) {
                m.taken = true
                frozen = FREEZE_TIME
                audio.play("freeze")
            }
        }

        // Rockets: periodic, aimed at the assassin's position when launched.
        if (level >= 3) {
            rocketTimer -= dt
            if (rocketTimer <= 0f) {
                rocketTimer = max(2.5f, 5f - level * 0.2f)
                launchRocket()
            }
        }
        val rit = rockets.iterator()
        while (rit.hasNext()) {
            val rk = rit.next()
            rk.pos.x += rk.vx * dt
            rk.pos.y += rk.vy * dt
            rk.life -= dt
            if (rk.life <= 0f || solidAt(rk.pos.x, rk.pos.y)) {
                audio.play("boom")
                rit.remove()
                continue
            }
            if (hyp(rk.pos.x - player.x, rk.pos.y - player.y) < ROCKET_HIT) {
                audio.play("boom")
                rit.remove()
                playerDamage(1)
                if (state != State.PLAY) return
                continue
            }
            for (g in guards) {
                if (g.alive && hyp(rk.pos.x - g.pos.x, rk.pos.y - g.pos.y) < ROCKET_HIT) {
                    g.alive = false
                    gems.add(Gem(g.pos.x, g.pos.y))
                    audio.play("boom")
                    rit.remove()
                    break
                }
            }
        }

        // Guards.
        for (g in guards) {
            if (!g.alive) continue
            g.alert = max(0f, g.alert - dt)
            g.shootCd = max(0f, g.shootCd - dt)
            if (frozen > 0f) {
                g.alert = 0f
                continue
            }
            val seesPlayer = sees(g, player.x, player.y)
            val seesClone = !seesPlayer && cloneAlive && sees(g, clone.x, clone.y)

            if (seesPlayer) {
                g.alert = 1.5f
                g.angle = turnToward(g.angle, atan2(player.y - g.pos.y, player.x - g.pos.x), dt)
                if (g.shootCd <= 0f) {
                    g.shootCd = SHOT_INTERVAL
                    audio.play("shot")
                    playerDamage(1)
                    if (state != State.PLAY) return
                }
            } else if (seesClone) {
                g.alert = 1.5f
                g.angle = turnToward(g.angle, atan2(clone.y - g.pos.y, clone.x - g.pos.x), dt)
                if (g.shootCd <= 0f) {
                    g.shootCd = SHOT_INTERVAL
                    cloneAlive = false
                    cloneTimer = CLONE_RESPAWN
                    audio.play("shot")
                }
            } else {
                val tx = g.target.x - g.pos.x
                val ty = g.target.y - g.pos.y
                val l = hyp(tx, ty)
                if (l < 0.1f) {
                    g.target = if (g.target === g.a) g.b else g.a
                } else {
                    val s = min(GUARD_SPEED * dt, l)
                    val moved = moveEntity(g.pos, tx / l * s, ty / l * s, 0.3f)
                    g.angle = atan2(ty, tx)
                    if (!moved) g.target = if (g.target === g.a) g.b else g.a
                }
            }
        }

        // Elimination: walk into a guard who cannot see you (from behind / unseen).
        for (g in guards) {
            if (!g.alive) continue
            if (hyp(g.pos.x - player.x, g.pos.y - player.y) < KILL_DIST &&
                !sees(g, player.x, player.y)
            ) {
                g.alive = false
                gems.add(Gem(g.pos.x, g.pos.y))
                audio.play("stab")
            }
        }

        // Gems.
        val gemIt = gems.iterator()
        while (gemIt.hasNext()) {
            val gm = gemIt.next()
            if (hyp(gm.x - player.x, gm.y - player.y) < GEM_DIST) {
                gemIt.remove()
                gemCount++
                audio.play("gem")
            }
        }

        if (guards.all { !it.alive }) {
            state = State.LEVEL_CLEAR
            audio.play("win")
        }
    }

    private fun launchRocket() {
        // Launch from a random free edge tile, aimed at the assassin.
        val edges = ArrayList<Pair<Int, Int>>()
        for (c in 1 until COLS - 1) {
            if (!wall[1][c]) edges.add(1 to c)
            if (!wall[ROWS - 2][c]) edges.add((ROWS - 2) to c)
        }
        for (r in 1 until ROWS - 1) {
            if (!wall[r][1]) edges.add(r to 1)
            if (!wall[r][COLS - 2]) edges.add(r to (COLS - 2))
        }
        if (edges.isEmpty()) return
        val (r, c) = edges.random()
        val sx = c + 0.5f
        val sy = r + 0.5f
        val dx = player.x - sx
        val dy = player.y - sy
        val len = max(0.001f, hyp(dx, dy))
        rockets.add(Rocket(PointF(sx, sy), dx / len * ROCKET_SPEED, dy / len * ROCKET_SPEED))
    }

    // ---------------------------------------------------------------- input

    override fun onSizeChanged(w: Int, h: Int, oldW: Int, oldH: Int) {
        val hudH = h * 0.09f
        ts = min(w.toFloat() / COLS, (h - hudH * 2) / ROWS)
        ox = (w - ts * COLS) / 2f
        oy = hudH + (h - hudH * 2 - ts * ROWS) / 2f
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val x = e.x
        val y = e.y
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                if (state == State.PLAY) {
                    if (e.actionMasked == MotionEvent.ACTION_DOWN && soundRect.contains(x, y)) {
                        audio.toggle()
                        return true
                    }
                    touching = true
                    tX = (x - ox) / ts
                    tY = (y - oy) / ts
                }
            }
            MotionEvent.ACTION_UP -> {
                touching = false
                handleTap(x, y)
            }
            MotionEvent.ACTION_CANCEL -> touching = false
        }
        return true
    }

    private fun handleTap(x: Float, y: Float) {
        when (state) {
            State.LEVEL_CLEAR -> when {
                btnNext.contains(x, y) -> {
                    level++
                    loadLevel()
                }
                btnSpeed.contains(x, y) && gemCount >= SPEED_COST -> {
                    gemCount -= SPEED_COST
                    speedLevel++
                }
                btnHealth.contains(x, y) && gemCount >= HEALTH_COST -> {
                    gemCount -= HEALTH_COST
                    hpBonus++
                    recalcMaxHp()
                }
                btnHero1.contains(x, y) -> pickHero(1)
                btnHero2.contains(x, y) -> pickHero(2)
            }
            State.CAUGHT -> if (btnRetry.contains(x, y)) loadLevel()
            State.PLAY -> Unit
        }
    }

    /** Index 1 = Swift, 2 = Bulwark. Buys if not owned and affordable, then equips. */
    private fun pickHero(idx: Int) {
        val h = heroes[idx]
        if (!owned[idx]) {
            if (gemCount < h.cost) return
            gemCount -= h.cost
            owned[idx] = true
        }
        heroIdx = idx
        recalcMaxHp()
        hp = maxHp
    }

    // ---------------------------------------------------------------- drawing

    override fun onDraw(canvas: Canvas) {
        val now = System.nanoTime()
        val dt = if (lastNs == 0L) 0f else min(0.05f, (now - lastNs) / 1e9f)
        lastNs = now
        update(dt)
        drawScene(canvas)
        postInvalidateOnAnimation()
    }

    private fun drawScene(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        c.drawColor(Color.parseColor("#0E1016"))

        // Floor and walls.
        for (r in 0 until ROWS) for (col in 0 until COLS) {
            val x = ox + col * ts
            val y = oy + r * ts
            if (wall[r][col]) {
                drawWall(c, x, y, wallKind[r][col])
            } else {
                paint.style = Paint.Style.FILL
                paint.color = if ((r + col) % 2 == 0) Color.parseColor("#2A2E3A") else Color.parseColor("#252934")
                c.drawRect(x, y, x + ts, y + ts, paint)
            }
        }

        // Freeze mines.
        for (m in mines) {
            if (m.taken) continue
            val cx = ox + m.x * ts
            val cy = oy + m.y * ts
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#2962FF")
            c.drawCircle(cx, cy, ts * 0.22f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = ts * 0.05f
            paint.color = Color.parseColor("#80D8FF")
            c.drawCircle(cx, cy, ts * 0.32f, paint)
            paint.style = Paint.Style.FILL
        }

        // Laser traps.
        for (l in lasers) {
            val x1 = ox + l.x1 * ts
            val y1 = oy + l.y1 * ts
            val x2 = ox + l.x2 * ts
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = ts * 0.14f
            paint.color = Color.argb(90, 255, 30, 30)
            c.drawLine(x1, y1, x2, y1, paint)
            paint.strokeWidth = ts * 0.04f
            paint.color = Color.parseColor("#FF5252")
            c.drawLine(x1, y1, x2, y1, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.parseColor("#FF5252")
            c.drawCircle(x1, y1, ts * 0.08f, paint)
            c.drawCircle(x2, y1, ts * 0.08f, paint)
        }

        // Gems.
        paint.style = Paint.Style.FILL
        for (gm in gems) {
            val cx = ox + gm.x * ts
            val cy = oy + gm.y * ts
            val s = ts * 0.22f
            paint.color = Color.parseColor("#33E0FF")
            val p = Path().apply {
                moveTo(cx, cy - s); lineTo(cx + s, cy); lineTo(cx, cy + s); lineTo(cx - s, cy); close()
            }
            c.drawPath(p, paint)
        }

        // Guards with flashlight cones (rays stop at walls).
        val half = VIEW_HALF_DEG * PIF / 180f
        for (g in guards) {
            if (!g.alive) continue
            val cx = ox + g.pos.x * ts
            val cy = oy + g.pos.y * ts
            cone.reset()
            cone.moveTo(cx, cy)
            val rays = 14
            for (i in 0..rays) {
                val a = g.angle - half + (2 * half) * i / rays
                var dist = 0f
                while (dist < VIEW_DIST) {
                    val nx = g.pos.x + cos(a) * (dist + 0.1f)
                    val ny = g.pos.y + sin(a) * (dist + 0.1f)
                    if (solidAt(nx, ny)) break
                    dist += 0.1f
                }
                cone.lineTo(cx + cos(a) * dist * ts, cy + sin(a) * dist * ts)
            }
            cone.close()
            paint.style = Paint.Style.FILL
            paint.color = when {
                frozen > 0f -> Color.argb(60, 120, 200, 255)
                g.alert > 0f -> Color.argb(90, 255, 70, 70)
                else -> Color.argb(60, 255, 235, 140)
            }
            c.drawPath(cone, paint)

            paint.color = when {
                frozen > 0f -> Color.parseColor("#80D8FF")
                g.alert > 0f -> Color.parseColor("#E53935")
                else -> Color.parseColor("#3D5AFE")
            }
            c.drawCircle(cx, cy, ts * 0.30f, paint)
            paint.color = Color.parseColor("#FFD8B0")
            c.drawCircle(cx + cos(g.angle) * ts * 0.12f, cy + sin(g.angle) * ts * 0.12f, ts * 0.13f, paint)
            paint.color = Color.parseColor("#222222")
            paint.strokeWidth = ts * 0.07f
            paint.style = Paint.Style.STROKE
            c.drawLine(cx, cy, cx + cos(g.angle) * ts * 0.5f, cy + sin(g.angle) * ts * 0.5f, paint)
            paint.style = Paint.Style.FILL
        }

        // Rockets.
        for (rk in rockets) {
            val cx = ox + rk.pos.x * ts
            val cy = oy + rk.pos.y * ts
            val ang = atan2(rk.vy, rk.vx)
            val s = ts * 0.25f
            val p = Path().apply {
                moveTo(cx + cos(ang) * s, cy + sin(ang) * s)
                lineTo(cx + cos(ang + 2.5f) * s * 0.7f, cy + sin(ang + 2.5f) * s * 0.7f)
                lineTo(cx + cos(ang - 2.5f) * s * 0.7f, cy + sin(ang - 2.5f) * s * 0.7f)
                close()
            }
            paint.color = Color.parseColor("#FF9100")
            c.drawPath(p, paint)
        }

        // Shadow clone and assassin (hero colour).
        if (cloneAlive) drawAssassin(c, clone.x, clone.y, 95, hero().color)
        drawAssassin(c, player.x, player.y, 255, hero().color)
        if (pFlash > 0f) {
            paint.style = Paint.Style.FILL
            paint.color = Color.argb((pFlash / 0.25f * 110).toInt(), 255, 0, 0)
            c.drawRect(0f, 0f, w, h, paint)
        }

        drawHud(c, w, h)

        when (state) {
            State.PLAY -> if (level == 1 && gemCount == 0) {
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(200, 255, 255, 255)
                paint.textSize = h * 0.022f
                paint.textAlign = Paint.Align.CENTER
                c.drawText("Hold & drag to move. Walk into guards from behind.", w / 2, h - h * 0.03f, paint)
                paint.textAlign = Paint.Align.LEFT
            }
            State.LEVEL_CLEAR -> drawLevelClear(c, w, h)
            State.CAUGHT -> drawCaught(c, w, h)
        }
    }

    private fun drawWall(c: Canvas, x: Float, y: Float, kind: Int) {
        paint.style = Paint.Style.FILL
        paint.color = if (kind == 0) Color.parseColor("#8A5A2B") else Color.parseColor("#4A5268")
        c.drawRect(x + 2, y + 2, x + ts - 2, y + ts - 2, paint)
        paint.color = if (kind == 0) Color.parseColor("#5C3A1A") else Color.parseColor("#2C3346")
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = ts * 0.06f
        c.drawRect(x + ts * 0.15f, y + ts * 0.15f, x + ts * 0.85f, y + ts * 0.85f, paint)
        if (kind == 0) {
            c.drawLine(x + ts * 0.15f, y + ts * 0.15f, x + ts * 0.85f, y + ts * 0.85f, paint)
            c.drawLine(x + ts * 0.85f, y + ts * 0.15f, x + ts * 0.15f, y + ts * 0.85f, paint)
        }
        paint.style = Paint.Style.FILL
    }

    private fun drawAssassin(c: Canvas, tx: Float, ty: Float, alpha: Int, tint: Int) {
        val cx = ox + tx * ts
        val cy = oy + ty * ts
        val r = PLAYER_R * ts * 1.15f
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(alpha, 20, 20, 26)
        c.drawCircle(cx, cy, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = ts * 0.05f
        paint.color = Color.argb(alpha, Color.red(tint), Color.green(tint), Color.blue(tint))
        c.drawCircle(cx, cy, r * 0.85f, paint)
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(alpha, 255, 60, 60)
        c.drawCircle(cx - r * 0.3f, cy - r * 0.1f, ts * 0.05f, paint)
        c.drawCircle(cx + r * 0.3f, cy - r * 0.1f, ts * 0.05f, paint)
    }

    private fun drawHud(c: Canvas, w: Float, h: Float) {
        val hudH = h * 0.09f
        paint.style = Paint.Style.FILL
        paint.color = Color.parseColor("#B0000000")
        c.drawRect(0f, 0f, w, hudH, paint)
        paint.color = Color.WHITE
        paint.textSize = hudH * 0.36f
        paint.isFakeBoldText = true
        c.drawText("LV $level", w * 0.04f, hudH * 0.62f, paint)
        c.drawText("GEMS $gemCount", w * 0.22f, hudH * 0.62f, paint)
        c.drawText("HP $hp/$maxHp", w * 0.50f, hudH * 0.62f, paint)
        paint.isFakeBoldText = false
        paint.textSize = hudH * 0.30f
        paint.color = Color.parseColor("#33E0FF")
        c.drawText(if (audio.enabled) "SOUND ON" else "SOUND OFF", w * 0.72f, hudH * 0.62f, paint)
        soundRect.set(w * 0.70f, 0f, w, hudH)

        paint.color = Color.parseColor("#B0000000")
        c.drawRect(0f, h - hudH * 0.7f, w, h, paint)
        paint.color = Color.parseColor("#CCCCCC")
        paint.textSize = hudH * 0.28f
        val frz = if (frozen > 0f) "  FROZEN ${"%.1f".format(frozen)}s" else ""
        c.drawText(
            "${hero().name}  Speed +$speedLevel  Guards: ${guards.count { it.alive }}$frz",
            w * 0.04f, h - hudH * 0.2f, paint
        )
    }

    private fun drawButton(c: Canvas, r: RectF, text: String, enabled: Boolean, top: Float, w: Float, h: Float) {
        r.set(w * 0.12f, top, w * 0.88f, top + h * 0.065f)
        paint.style = Paint.Style.FILL
        paint.color = if (enabled) Color.parseColor("#FFB300") else Color.parseColor("#555555")
        c.drawRoundRect(r, 24f, 24f, paint)
        paint.color = Color.BLACK
        paint.textSize = h * 0.027f
        paint.isFakeBoldText = true
        paint.textAlign = Paint.Align.CENTER
        c.drawText(text, r.centerX(), r.centerY() + paint.textSize * 0.35f, paint)
        paint.textAlign = Paint.Align.LEFT
        paint.isFakeBoldText = false
    }

    private fun drawLevelClear(c: Canvas, w: Float, h: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(170, 0, 0, 0)
        c.drawRect(0f, 0f, w, h, paint)
        paint.color = Color.parseColor("#FFD740")
        paint.textSize = h * 0.05f
        paint.isFakeBoldText = true
        paint.textAlign = Paint.Align.CENTER
        c.drawText("LEVEL CLEAR", w / 2, h * 0.30f, paint)
        paint.isFakeBoldText = false
        paint.textAlign = Paint.Align.LEFT
        drawButton(c, btnNext, "NEXT LEVEL", true, h * 0.36f, w, h)
        drawButton(c, btnSpeed, "SPEED UP  ($SPEED_COST gems)", gemCount >= SPEED_COST, h * 0.46f, w, h)
        drawButton(c, btnHealth, "MORE HP  ($HEALTH_COST gems)", gemCount >= HEALTH_COST, h * 0.56f, w, h)
        val h1 = heroes[1]
        val h2 = heroes[2]
        drawButton(
            c, btnHero1,
            if (owned[1]) "USE ${h1.name.uppercase()}" else "BUY ${h1.name.uppercase()} (${h1.cost} gems)",
            owned[1] || gemCount >= h1.cost, h * 0.66f, w, h
        )
        drawButton(
            c, btnHero2,
            if (owned[2]) "USE ${h2.name.uppercase()}" else "BUY ${h2.name.uppercase()} (${h2.cost} gems)",
            owned[2] || gemCount >= h2.cost, h * 0.76f, w, h
        )
    }

    private fun drawCaught(c: Canvas, w: Float, h: Float) {
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(180, 80, 0, 0)
        c.drawRect(0f, 0f, w, h, paint)
        paint.color = Color.WHITE
        paint.textSize = h * 0.05f
        paint.isFakeBoldText = true
        paint.textAlign = Paint.Align.CENTER
        c.drawText("CAUGHT!", w / 2, h * 0.36f, paint)
        paint.isFakeBoldText = false
        paint.textAlign = Paint.Align.LEFT
        drawButton(c, btnRetry, "RETRY LEVEL", true, h * 0.45f, w, h)
    }
}
