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
 * Whole game lives here: level generation, physics, guards with vision cones,
 * shadow clone, gems, upgrades, HUD and drawing. All units are "tiles" internally.
 */
class GameView(context: Context, private val audio: Audio) : View(context) {

    companion object {
        const val COLS = 11
        const val ROWS = 17
        const val PLAYER_R = 0.30f
        const val PLAYER_SPEED = 4.2f          // tiles / second
        const val GUARD_SPEED = 2.0f
        const val VIEW_DIST = 4.6f             // tiles
        const val VIEW_HALF_DEG = 38f          // flashlight half-angle
        const val KILL_DIST = 0.9f
        const val GEM_DIST = 0.7f
        const val CLONE_DELAY = 60             // frames of history (~1 s at 60 fps)
        const val CLONE_RESPAWN = 4f           // seconds
        const val SHOT_INTERVAL = 0.8f
        const val SPEED_COST = 5
        const val HEALTH_COST = 8
        private val PIF = PI.toFloat()
        private val TAU = (2 * PI).toFloat()
    }

    private enum class State { PLAY, LEVEL_CLEAR, CAUGHT }

    private class Guard(
        val pos: PointF,
        var angle: Float,
        val a: PointF,
        val b: PointF
    ) {
        var target: PointF = b
        var alive = true
        var alert = 0f
        var shootCd = 0f
    }

    private class Gem(val x: Float, val y: Float)

    private val wall = Array(ROWS) { BooleanArray(COLS) }
    private val wallKind = Array(ROWS) { IntArray(COLS) }
    private val guards = mutableListOf<Guard>()
    private val gems = mutableListOf<Gem>()
    private val history = ArrayList<PointF>()

    private val player = PointF()
    private val clone = PointF()
    private var cloneAlive = true
    private var cloneTimer = 0f
    private var pFlash = 0f

    private var level = 1
    private var gemCount = 0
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
    private val btnRetry = RectF()

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cone = Path()

    init {
        newGame()
    }

    private fun newGame() {
        level = 1
        gemCount = 0
        maxHp = 3
        speedLevel = 0
        loadLevel()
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

        // Flood fill from spawn; sealed-off pockets become walls so every level is solvable.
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
            val g = Guard(PointF(ax, ay), Random.nextFloat() * TAU, PointF(ax, ay), bt)
            guards.add(g)
        }

        player.set(spawnC + 0.5f, spawnR + 0.5f)
        clone.set(player)
        cloneAlive = true
        cloneTimer = 0f
        pFlash = 0f
        hp = maxHp
        state = State.PLAY
    }

    // ---------------------------------------------------------------- physics helpers

    private fun hyp(x: Float, y: Float): Float = sqrt(x * x + y * y)

    private fun solidAt(x: Float, y: Float): Boolean {
        val c = floor(x).toInt()
        val r = floor(y).toInt()
        if (r < 0 || c < 0 || r >= ROWS || c >= COLS) return true
        return wall[r][c]
    }

    /** True if a circle of radius [rad] at (x,y) overlaps any wall tile. */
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

    /** Moves with wall sliding: each axis is tried separately. */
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

    // ---------------------------------------------------------------- update

    private fun update(dt: Float) {
        if (state != State.PLAY) return

        // Player: hold finger = walk toward it.
        if (touching) {
            val dx = tX - player.x
            val dy = tY - player.y
            val len = hyp(dx, dy)
            if (len > 0.08f) {
                val step = min(PLAYER_SPEED * (1f + 0.15f * speedLevel) * dt, len)
                moveEntity(player, dx / len * step, dy / len * step, PLAYER_R)
            }
        }
        pFlash = max(0f, pFlash - dt)

        // Shadow clone replays the player's path about one second later.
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

        // Guards.
        for (g in guards) {
            if (!g.alive) continue
            g.alert = max(0f, g.alert - dt)
            g.shootCd = max(0f, g.shootCd - dt)
            val seesPlayer = sees(g, player.x, player.y)
            val seesClone = !seesPlayer && cloneAlive && sees(g, clone.x, clone.y)

            if (seesPlayer) {
                g.alert = 1.5f
                g.angle = turnToward(g.angle, atan2(player.y - g.pos.y, player.x - g.pos.x), dt)
                if (g.shootCd <= 0f) {
                    g.shootCd = SHOT_INTERVAL
                    hp -= 1
                    pFlash = 0.25f
                    audio.play("shot")
                    if (hp <= 0) {
                        state = State.CAUGHT
                        audio.play("lose")
                        return
                    }
                }
            } else if (seesClone) {
                // Guards waste shots on the shadow: a useful distraction, but it dissolves.
                g.alert = 1.5f
                g.angle = turnToward(g.angle, atan2(clone.y - g.pos.y, clone.x - g.pos.x), dt)
                if (g.shootCd <= 0f) {
                    g.shootCd = SHOT_INTERVAL
                    cloneAlive = false
                    cloneTimer = CLONE_RESPAWN
                    audio.play("shot")
                }
            } else {
                // Patrol between two points.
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
                    maxHp++
                    hp = maxHp
                }
            }
            State.CAUGHT -> if (btnRetry.contains(x, y)) loadLevel()
            State.PLAY -> Unit
        }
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
            paint.color = if (g.alert > 0f) Color.argb(90, 255, 70, 70) else Color.argb(60, 255, 235, 140)
            c.drawPath(cone, paint)

            // Body and gun.
            paint.color = if (g.alert > 0f) Color.parseColor("#E53935") else Color.parseColor("#3D5AFE")
            c.drawCircle(cx, cy, ts * 0.30f, paint)
            paint.color = Color.parseColor("#FFD8B0")
            c.drawCircle(cx + cos(g.angle) * ts * 0.12f, cy + sin(g.angle) * ts * 0.12f, ts * 0.13f, paint)
            paint.color = Color.parseColor("#222222")
            paint.strokeWidth = ts * 0.07f
            paint.style = Paint.Style.STROKE
            c.drawLine(cx, cy, cx + cos(g.angle) * ts * 0.5f, cy + sin(g.angle) * ts * 0.5f, paint)
            paint.style = Paint.Style.FILL
        }

        // Shadow clone (translucent copy of the assassin).
        if (cloneAlive) {
            drawAssassin(c, clone.x, clone.y, 95)
        }

        // Assassin.
        drawAssassin(c, player.x, player.y, 255)
        if (pFlash > 0f) {
            paint.color = Color.argb((pFlash / 0.25f * 110).toInt(), 255, 0, 0)
            c.drawRect(0f, 0f, w, h, paint)
        }

        drawHud(c, w, h)

        when (state) {
            State.PLAY -> if (level == 1 && gemCount == 0) {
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

    private fun drawAssassin(c: Canvas, tx: Float, ty: Float, alpha: Int) {
        val cx = ox + tx * ts
        val cy = oy + ty * ts
        val r = PLAYER_R * ts * 1.15f
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(alpha, 20, 20, 26)
        c.drawCircle(cx, cy, r, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = ts * 0.05f
        paint.color = Color.argb(alpha, 124, 77, 255)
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
        c.drawText("GEMS $gemCount", w * 0.25f, hudH * 0.62f, paint)
        c.drawText("HP $hp/$maxHp", w * 0.55f, hudH * 0.62f, paint)
        paint.textSize = hudH * 0.30f
        paint.color = Color.parseColor("#33E0FF")
        c.drawText(if (audio.enabled) "SOUND ON" else "SOUND OFF", w * 0.75f, hudH * 0.62f, paint)
        soundRect.set(w * 0.72f, 0f, w, hudH)
        paint.isFakeBoldText = false

        // Bottom bar: upgrades info
        paint.color = Color.parseColor("#B0000000")
        paint.style = Paint.Style.FILL
        c.drawRect(0f, h - hudH * 0.7f, w, h, paint)
        paint.color = Color.parseColor("#CCCCCC")
        paint.textSize = hudH * 0.28f
        c.drawText("Speed +$speedLevel   Guards left: ${guards.count { it.alive }}", w * 0.04f, h - hudH * 0.2f, paint)
    }

    private fun drawButton(c: Canvas, r: RectF, text: String, enabled: Boolean, top: Float, w: Float) {
        r.set(w * 0.12f, top, w * 0.88f, top + height * 0.075f)
        paint.style = Paint.Style.FILL
        paint.color = if (enabled) Color.parseColor("#FFB300") else Color.parseColor("#555555")
        c.drawRoundRect(r, 24f, 24f, paint)
        paint.color = Color.BLACK
        paint.textSize = height * 0.03f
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
        c.drawText("LEVEL CLEAR", w / 2, h * 0.36f, paint)
        paint.isFakeBoldText = false
        paint.textAlign = Paint.Align.LEFT
        drawButton(c, btnNext, "NEXT LEVEL", true, h * 0.45f, w)
        drawButton(c, btnSpeed, "SPEED UP  ($SPEED_COST gems)", gemCount >= SPEED_COST, h * 0.56f, w)
        drawButton(c, btnHealth, "MORE HP  ($HEALTH_COST gems)", gemCount >= HEALTH_COST, h * 0.67f, w)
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
        drawButton(c, btnRetry, "RETRY LEVEL", true, h * 0.45f, w)
    }
}
