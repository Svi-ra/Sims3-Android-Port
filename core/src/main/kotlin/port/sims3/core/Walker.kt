package port.sims3.core

import kotlin.math.abs

/** What a person does: the steps of an action one after another. [target] may be a [Walker] too. */
class Task(val action: Int, val steps: IntArray, /** the pose for steps that have none of their own */ val pose: Int, val target: SceneObject? = null, val p: Int = 0, val q: Int = 0,
    /** what is talked about: bits of [Walker.TOPICS] */ val topics: Int = 1)

/**
 * A person in a scene. [id] is the place in [GameData.people], 0 is the player. What people decide, need and say is not here:
 * this is the body, which walks, sits down and lies, and the steps of actions that only move it. Other steps go to [Life].
 */
class Walker(val id: Int, var look: Look, type: Int, x: Int, y: Int, direction: Int, scene: Scene) : SceneObject(type, x, y, direction, scene) {
    /** The part of the game that knows what steps mean. */
    interface Life {
        /** Whoever is busy does not come nearer to the end of it. */
        val timeStands: Boolean get() = false
        /** Does a step that the body cannot do. It has to end with [Walker.next] or [Walker.fail]. */
        fun step(who: Walker, step: Int, task: Task)
        /** The task is over, [failed] if something was in the way. [target] is the last one. */
        fun ended(who: Walker, task: Task, target: SceneObject?, failed: Boolean) {}
        /** Called all the time while the person has nothing to do. */
        fun idle(who: Walker, ms: Int) {}
        /** The step is over; [cut]: before its time. It can be told more than once. */
        fun end(who: Walker, step: Int, task: Task, cut: Boolean) {}
        /** The person gives up the task. */
        fun givesUp(who: Walker) {}
        /** This thing cannot be used now. */
        fun refuses(who: Walker, thing: SceneObject) = false
        /** The task could not be done; not called when the person was only stopped. */
        fun failed(who: Walker, step: Int, task: Task) {}
        /** What is shown over the head while the person says or does something, -1 is nothing. Null: there is nothing to do. */
        fun speak(who: Walker, step: Int, task: Task): Int? = -1
        /** Returns false if the person must not go there now and does something else. */
        fun mayGo(who: Walker, x: Int, y: Int) = true
        /** The person has opened the door from the street. */
        fun cameIn(who: Walker, door: SceneObject) {}
        /** Begins to walk somewhere, or has stopped. */
        fun walks(who: Walker, on: Boolean) {}
        /** Begins to change the posture to this one. */
        fun moves(who: Walker, posture: Int) {}
        /** While being busy: a new frame is shown. */
        fun frame(who: Walker, frame: Int) {}
        /** What the person waits for has come. */
        fun enough(who: Walker) = false
        fun busy(who: Walker) {}
        /** The time of being busy or hidden has run out, and the next step has begun. */
        fun wasBusy(who: Walker) {}
        /** The time goes by, whatever the person does. */
        fun passes(who: Walker, ms: Int) {}
        /** Has a car, null if it is not known here. */
        fun drives(who: Walker): Boolean? = null
        /** Begins a step. */
        fun starts(who: Walker, step: Int) {}
        /** The person is told to stop. */
        fun stops(who: Walker) {}
        /** Waits for the other one, or listens. */
        fun waits(who: Walker) = who.next()
        fun listens(who: Walker) = who.next()
        /** Begins to be busy; returns another pose if somebody else is in the picture. */
        fun together(who: Walker): Int? = null
        /** Shows a minigame to the other one. */
        fun teaches(who: Walker) {}
        /** The clock of the game, in minutes. */
        val now: Int get() = 0
    }
    var life: Life? = null
    /** Sheets with the colours of this person; until they are ready, nobody is seen. */
    var sheets: Array<out Sheet?>? = null

    // the body

    var activity = REST; private set
    /** How the body is held, and how it will be. */
    var posture = STANDING; private set
    var goal = STANDING; private set
    /** Which set of pictures is used: MAN, WOMAN, or in town ON_FOOT, IN_CAR. */
    var figure = if (scene.town) ON_FOOT else if (look.male) MAN else WOMAN; private set
    /** Number of the picture in the set. */
    var poseNumber = 0; private set
    /** What the person sits or lies in. */
    var seat: SceneObject? = null; private set
    /** Milliseconds in this activity. */
    var since = 0; private set
    private var facing: Int? = null
    /** Goes by car in the town. */
    var drives = false
        get() = life?.drives(this) ?: field
    /** What to do when the present task lets go: action, target and numbers. */
    var later: Task? = null

    // others, see [Company]

    /** Who is spoken to, for how long, and the rest after a talk: -1 is over. */
    var partner = -1; var talked = 0; var rests = -1
    /** What the person is going to do, in bits. */
    var wants = 0
    /** Milliseconds without a thought. */
    var thought = 0
    val sleeps get() = task.action in 128..129 && posture == ASLEEP
    /** Shows another pose while somebody else does something. */
    fun strike(pose: Int) { mark(LOOPED, false); setPose(pose) }
    /** Lies in the bed already, as if nothing had been before. */
    fun lieIn(bed: SceneObject) {
        reserve(bed)
        if (spot != -1) move(bed.spotX(spot), bed.spotY(spot))
        face(bed); turn(direction + 2 and 3)
        posture = ASLEEP; goal = ASLEEP; seat = bed; bed.receive(this)
    }
    fun waitAnew() { since = 0 }

    // the task

    var task = NOTHING; private set
    /** Number of the step in the task. */
    private var place = 0
    var step = 0; private set
    /** The target can change while the task goes on. */
    var target: SceneObject? = null
    /** Something was in the way; stays until the end of a task, even when another one has begun meanwhile. */
    private val failed get() = marked(FAILED)
    /** What the person has reserved, and which of its spots. */
    var reserved: SceneObject? = null; private set
    var spot = -1; private set
    private var way = IntArray(0); private var passed = 0
    private var goalX = x; private var goalY = y
    private var targetX = 0; private var targetY = 0

    // being busy

    private var ends = NEVER
    var left = 0; private set
    var sign = -1; private set
    private var signFades = false
    var item = -1; private set
    private var topic = ObjectType.NO_ANIMATION

    init {
        makeLayer(2); makeLayer(1)
        become(figure, 0)
        activity(REST)
    }

    /** Some numbers mean any of several alike pictures. */
    internal fun setPose(number: Int) {
        var n = number
        if (n < 0) {
            val front = direction < 2
            var chance = scene.random.range(0, 99)
            when (n) {
                -2 -> { if (!front) chance = chance * 75 / 100; n = if (chance < 25) 6 else if (chance < 50) 7 else if (chance < 75) 8 else 9 }
                -3 -> n = if (chance < 50) 10 else 11
                -4 -> n = if (chance < 50) 13 else 14
            }
        }
        if (poseNumber != n) { poseNumber = n; pose(scene.types.person(figure, n, false)) }
    }
    private fun become(figure: Int, number: Int = poseNumber) { this.figure = figure; poseNumber = NO_POSE; setPose(number) }
    private fun useFigure(figure: Int) { if (this.figure != figure) become(figure) }

    private fun activity(to: Int) {
        if (to == REST && activity == BUSY && posture == LYING && id == 0) facing?.let { turn(it) }
        when (activity) {
            WALKING -> { facing = null; if (to != WALKING) { if (scene.town) useFigure(ON_FOOT); life?.walks(this, false) } }
            MOVING -> if (posture == STANDING) { seat?.dismiss(this); seat = null }
        }
        mark(LOOPED, true)
        val walked = activity == WALKING
        activity = to; since = 0
        if (to == WALKING && !walked) life?.walks(this, true)
        when (to) {
            REST -> setPose(when (posture) { ASLEEP -> 15; 5 -> 49; SITTING, LYING -> 19; 3 -> 23; 6 -> 38; 7 -> 31; else -> 0 })
            MOVING -> move()
            WALKING -> setPose(1)
            BUSY -> {
                val over = makeLayer(2)
                if (sign != -1) {
                    over.play(sign, true, true)
                    if (step == SAY) {
                        val fit = TOPICS.indices.filter { it and 1 == 1 && TOPICS[it] and task.topics != 0 }
                        topic = if (fit.isEmpty()) ObjectType.NO_ANIMATION else TOPICS[fit[scene.random.range(0, fit.size - 1)] - 1]
                    }
                } else over.stop()
                if (ends == NEVER) mark(LOOPED, false)
                if (item == -1) item = task.pose
                life?.together(this)?.let { item = it }
                setPose(item)
            }
            WAITING, COMING, TEACHING -> setPose(0)
            TALKED_TO -> { target?.let { face(it) }; setPose(if ((target as? Walker)?.task?.action in 87..88) 0 else 7) }
            GONE -> remove()
        }
        if (activity == REST && posture == LYING && id == 0) facing = direction
    }

    /** One movement on the way from one posture to another; there may be two of them, through sitting. */
    private fun move() {
        val at = target; var pose = -1; var to = posture
        fun sit(o: SceneObject?) { seat = o; o?.receive(this) }
        when (posture) {
            SITTING -> when (goal) { STANDING -> { pose = 18; to = STANDING }; ASLEEP -> { pose = 17; to = ASLEEP }; 5 -> { pose = 48; to = 5 } }
            LYING -> { pose = 18; to = STANDING }
            3 -> { pose = 25; to = STANDING }
            ASLEEP -> { pose = 16; to = SITTING }
            5 -> { pose = 50; to = SITTING }
            6 -> { pose = 37; to = STANDING }
            7 -> { pose = 30; to = STANDING; seat?.busy(false) }
            else -> when (goal) {
                7 -> { pose = 29; to = 7; seat = at; at?.busy(true) }
                3 -> { pose = 22; to = 3 }
                SITTING, ASLEEP, 5 -> { sit(at); pose = 20; to = SITTING }
                6 -> { pose = 39; to = 6 }
                else -> {
                    // the chair is pushed back, if there is no wall, and the person sits down on it from the side
                    sit(at); at!!
                    val before = direction
                    var dx = STEP_X[before] shl 19; var dy = STEP_Y[before] shl 19
                    turn(at.direction)
                    val sx = STEP_X[at.direction]; val sy = STEP_Y[at.direction]
                    dx += sx shl 17; dy += sy shl 17
                    if (at.roomBehind) { at.move(at.x - sx * PUSH, at.y - sy * PUSH); at.marks = at.marks or PUSHED }
                    else { dx += sx * PUSH; dy += sy * PUSH }
                    move(this.x + dx, this.y + dy)
                    pose = 20; to = LYING
                }
            }
        }
        posture = to
        mark(LOOPED, false)
        setPose(pose)
        life?.moves(this, to)
    }
    /** Gets up from a chair at a table: it is pushed back and the person comes to the side of it that is free. */
    private fun leaveTable(chair: SceneObject) {
        var away = 0x20000
        val fx = STEP_X[direction]; val fy = STEP_Y[direction]
        if (chair.marked(PUSHED)) { chair.marks = chair.marks and PUSHED.inv(); chair.move(chair.x + fx * PUSH, chair.y + fy * PUSH) } else away += PUSH
        val side = 0x80000
        val ax = x + fy * side - fx * away; val ay = y + fx * side - fy * away
        val bx = x - fy * side - fx * away; val by = y - fx * side - fy * away
        fun free(x: Int, y: Int) = scene.grid.free(Grid.cell(x), Grid.cell(y))
        if (free(ax, ay) && (scene.somethingAt(bx, by, 0) || !free(bx, by))) move(ax, ay) else move(bx, by)
    }

    // tasks

    fun begin(task: Task) {
        if (step != 0) end(step, true)
        mark(HURRIED or 0x40000, false)
        this.task = task; target = task.target
        if (target != null) reserve(target)
        place = 0
        run(task.steps[0])
    }
    /** Goes on with the next step. */
    fun next() {
        end(step, false)
        if (place < task.steps.size - 1) { place++; run(task.steps[place]) } else finish()
    }
    /** The task is done, whatever steps are left. */
    fun finish() {
        val done = task; val at = target; val failed = failed
        mark(FAILED or 8, false)
        begin(NOTHING)
        life?.ended(this, done, at, failed)
    }
    /** Something is in the way of the task. [quiet]: the player need not be told. */
    fun fail(quiet: Boolean = false) {
        if (task.action == ACCIDENT) return
        life?.givesUp(this)
        mark(FAILED, true)
        when (step) {
            16, 17, 18, 19 -> next()
            in CUT -> { end(step, true); finish() }
            in GIVEN_UP -> { if (!quiet) life?.failed(this, step, task); finish() }
        }
    }
    /** Somebody or something wants the person to stop: the task fails as soon as the body can. */
    fun interrupt() { if (!marked(HURRIED)) { mark(HURRIED, true); life?.stops(this); fail(true) } }
    private fun end(step: Int, cut: Boolean) {
        life?.end(this, step, task, cut)
        if (step == SAY || step == SAY_MORE || step == SAY_ONCE) { item = -1; ends = NEVER; left = -1; sign = -1; signFades = false }
    }

    private fun run(step: Int) {
        perform(step)
        if (marked(HURRIED)) fail(true)
    }
    private fun perform(step: Int) {
        this.step = step
        life?.starts(this, step)
        val at = target
        when (step) {
            0 -> if (posture == 7 || posture == 6) { place--; run(STAND) } else activity(REST)
            WALK -> walk(at, task.p, task.q)
            2, 3 -> {
                if (at != null && life?.refuses(this, at) == true) { fail(true); return finish() }
                if (at != null) face(at) else face(task.p - x, task.q - y)
                if (step == 3) turn(direction + 2 and 3)
                next()
            }
            4 -> { turn(at!!.direction); next() }
            SAY, SAY_MORE, SAY_ONCE -> {
                val sign = (life ?: Alone).speak(this, step, task)
                val said = task.p != 0 && task.action !in P_IS_NO_SIGN
                if (sign == null) next() else beBusy(-1, if (task.action == 17) 5000 else if (step == SAY_ONCE) -1 else 2000, if (said) SIGNS[task.p and 15] else sign, said)
            }
            WAIT_FOR_SPOT -> activity(WAITING)
            8 -> activity(COMING)
            11 -> activity(TALKED_TO)
            49 -> activity(TEACHING)
            in STAND..37 -> {
                var s = step
                if (s == 30) { if (at!!.of.kind == TABLE_CHAIR) s = 32 else { turn(direction + 2 and 3); s = 31 } }
                val to = when (s) { STAND -> STANDING; 31 -> SITTING; 32 -> LYING; 33 -> 3; 36 -> 6; 34 -> ASLEEP; 35 -> 5; else -> 7 }
                if (posture == to) next() else { goal = to; activity(MOVING) }
            }
            else -> life?.step(this, step, task) ?: next()
        }
    }

    /** [ms] below 0: until the animation ends. [pose] -1 is that of the action. */
    fun beBusy(pose: Int, ms: Int, sign: Int = -1, fades: Boolean = false) {
        item = pose; left = ms; ends = if (ms >= 0) IN_TIME else NEVER; this.sign = sign; signFades = fades
        activity(BUSY)
    }
    /** The same until a minute of the game. */
    fun beBusyUntil(pose: Int, minute: Int) { beBusy(pose, minute); ends = AT_MINUTE }
    /** Is not seen for a while, e.g. behind the door of the bathroom. */
    fun hide(ms: Int) { left = ms; ends = IN_TIME; activity(HIDDEN) }
    /** For as long as was left of the last thing, or until [next]. */
    fun hide() = activity(HIDDEN)
    fun vanish() = activity(GONE)

    /** Takes a spot of the object instead of the one held now; null only gives that one back. */
    fun reserve(o: SceneObject?): Boolean {
        if (o != null && o === reserved) return true
        reserved?.leave(spot); reserved = null; spot = -1
        if (o == null) return true
        if (!o.hasRoom) return false
        val free = if (o.of.kind == ObjectType.KIND_DOOR) { if (scene.grid[Grid.cell(x), Grid.cell(y)] and Grid.ROOM != 0) 0 else 1 }
            else o.nearestSpot(scene.grid, x, y, true) { cx, cy -> scene.people.any { it !== this && Grid.cell(it.x) == cx && Grid.cell(it.y) == cy } }
        if (free == -1 || !o.take(free)) return false
        reserved = o; spot = free
        return true
    }

    private fun walk(at: SceneObject?, toX: Int, toY: Int) {
        var gx = toX; var gy = toY
        var full = false
        if (at != null) {
            full = !reserve(at)
            val s = if (spot != -1) spot else at.nearestSpot(scene.grid, x, y, false)
            if (s == -1) return fail()
            gx = at.spotX(s); gy = at.spotY(s)
            targetX = at.x; targetY = at.y
        }
        gx = Grid.middle(Grid.cell(gx)); gy = Grid.middle(Grid.cell(gy))
        if ((gx != x || gy != y) && posture != STANDING) { place--; return run(STAND) }
        if (life?.mayGo(this, gx, gy) == false) return
        val people = if (scene.town) emptyList() else scene.people.filter { it !== this }.take(10)
        val manner = if (scene.town) { if (drives) PathFinder.DRIVE else PathFinder.WALK_IN_TOWN } else PathFinder.STRAIGHT or if (scene.people.size > 1) PathFinder.AVOID_PEOPLE else 0
        way = scene.paths.find(x, y, gx, gy, manner, IntArray(people.size * 2) { val p = people[it / 2]; Grid.cell(if (it and 1 == 0) p.x else p.y) })
        if (full && way.size == 2) return run(WAIT_FOR_SPOT)
        passed = 0
        if (way.isNotEmpty()) { goalX = way[0]; goalY = way[1]; return activity(WALKING) }
        val far = abs(x - gx) + abs(y - gy)
        when {
            far > 1 shl 19 -> fail()
            far != 0 -> { goalX = gx; goalY = gy; activity(WALKING) }
            else -> next()
        }
    }

    /** Whether the next two cells of the way have this one. */
    fun comesTo(cellX: Int, cellY: Int): Boolean {
        var cx = Grid.cell(x); var cy = Grid.cell(y)
        if (cx == cellX && cy == cellY) return true
        if (activity != WALKING) return false
        var node = passed; var gx = Grid.cell(goalX); var gy = Grid.cell(goalY)
        repeat(2) {
            if (cx == gx && cy == gy) { node++; if (node * 2 + 1 >= way.size) return false; gx = Grid.cell(way[node * 2]); gy = Grid.cell(way[node * 2 + 1]) }
            if (cx != gx) cx += Integer.signum(gx - cx) else cy += Integer.signum(gy - cy)
            if (cx == cellX && cy == cellY) return true
        }
        return false
    }

    /** Walls have changed while everything stood still: another way to the same end. */
    fun seekAgain() {
        if (activity != WALKING) return
        val end = way.size - 2
        walk(target, if (end < 0) goalX else way[end], if (end < 0) goalY else way[end + 1])
    }

    private fun goOn(ms: Int) {
        val grid = scene.grid
        val before = grid[Grid.cell(x), Grid.cell(y)]
        val dx = Integer.signum(goalX - x); val dy = if (dx != 0) 0 else Integer.signum(goalY - y)
        var speed = if (marked(SLOW)) 1638 else if (marked(QUICK)) 2621 else 2048
        if (scene.town) {
            speed = if (marked(SLOW)) 983 else if (marked(QUICK)) 1474 else 1310
            if (drives) {
                val cx = Grid.cell(x); val cy = Grid.cell(y)
                var road = grid[cx, cy] and Grid.WAY != 0
                if (road) {
                    // the car appears only between two cells of the road
                    val ahead = if (dy == 0) (dx < 0 && x <= Grid.middle(cx) || dx > 0 && x >= Grid.middle(cx)) else (dy < 0 && y <= Grid.middle(cy) || dy > 0 && y >= Grid.middle(cy))
                    val sign = if (ahead) 1 else -1
                    road = (if (dy == 0) grid[cx + dx * sign, cy] else grid[cx, cy + dy * sign]) and Grid.WAY != 0
                }
                if (road) speed = 3276
                useFigure(if (road) IN_CAR else ON_FOOT)
            }
        }
        var nx = x + dx * speed * ms; var ny = y + dy * speed * ms
        if (dx > 0 && nx > goalX || dx < 0 && nx < goalX) nx = goalX
        if (dy > 0 && ny > goalY || dy < 0 && ny < goalY) ny = goalY
        face(dx, dy)
        move(nx, ny)
        if (!scene.town && before and Grid.WAY == 0 && grid[Grid.cell(nx), Grid.cell(ny)] and Grid.WAY != 0)
            scene.any(ObjectType.KIND_DOOR)?.let { if (!it.marked(ON)) { it.change(1); life?.cameIn(this, it) } }
        animate(ms)
        if (nx != goalX || ny != goalY) return
        if (!unused && type != 0) return fail(true)
        val at = target
        if (at != null && (at.x != targetX || at.y != targetY)) return walk(at, 0, 0)
        val rest = if (way.isEmpty()) 0 else way.size / 2 - passed
        val full = !reserve(at)
        if (rest > if (full) 2 else 1) {
            // now and then, and always near the end, looks again whether another spot is better
            if (at != null && (rest and 3 == 0 || rest < 4)) {
                if (!full) { reserve(null); reserve(at) }
                return walk(at, 0, 0)
            }
            passed++
            goalX = way[passed * 2]; goalY = way[passed * 2 + 1]
            return
        }
        if (full) run(WAIT_FOR_SPOT) else next()
    }

    override fun advance(ms: Int, real: Int) {
        if (since < 3000000) since += ms
        life?.passes(this, ms)
        when (activity) {
            REST -> { animate(ms); life?.idle(this, ms) }
            MOVING -> {
                animate(ms)
                if (player.playing) return
                if (posture == STANDING) seat?.let { if (it.of.kind == TABLE_CHAIR) leaveTable(it) }
                if (posture == goal) next() else activity(MOVING)
            }
            WALKING -> goOn(ms)
            BUSY -> {
                val frame = player.frame
                animate(ms)
                if (player.frame != frame) life?.frame(this, player.frame)
                makeLayer(2).advance(ms)
                val over = when (ends) { IN_TIME -> { if (life?.timeStands != true) left -= ms; left <= 0 }; AT_MINUTE -> left <= life!!.now; else -> !player.playing }
                if (life?.enough(this) == true) next()
                if (over) { item = -1; left = -1; ends = IN_TIME; next(); life?.wasBusy(this) } else life?.busy(this)
            }
            WAITING -> {
                animate(ms)
                if (since > 4000) fail() else if (reserve(target)) run(WALK)
            }
            HIDDEN -> if (task.action == WORK) {} else if (ends == AT_MINUTE) { if (left <= life!!.now) next() } else if (left > 0) { left -= ms; if (left <= 0) { next(); life?.wasBusy(this) } }
            TEACHING -> if (since > 500) next() else life?.teaches(this)
            COMING -> { animate(ms); life?.waits(this) }
            TALKED_TO -> { animate(ms); life?.listens(this) }
            else -> animate(ms)
        }
    }

    override fun hold() = if (graphics.points(player.animation, player.frame) > 0) graphics.point(player.animation, player.frame, 0) else intArrayOf(0, if (scene.town) -7 else -38)

    /** Draws the mark over the player when the place of the head is known. */
    var crystal: ((Frame, Int, Int) -> Unit)? = null
    private fun figure(out: Frame, animation: Int, frame: Int, sx: Int, sy: Int, sheets: Array<out Sheet?>) {
        val at = graphics.drawPerson(out, animation, frame, sx, sy, if (figure == MAN) 601 else 499, look[Look.HAIR], sheets)
        if (at != null) crystal?.invoke(out, at[0], at[1])
    }

    /**
     * The original has beds and baths only with the head at the far end, and so are its pictures of people who lie. When the head is at the near end,
     * the picture for the opposite side is shown turned round, all of it over the bed. While they lie down or get up they first sit.
     */
    private val headNear: Boolean get() = seat.let { it != null && it.direction >= 2 && it.of.sides != 0 && (it.of.kind == BED || it.of.kind == BATH) }
    private fun lies() = when (poseNumber) { 15 -> true; 17 -> player.frame * 2 >= graphics[player.animation].frames; 16 -> player.frame * 2 < graphics[player.animation].frames; else -> false }
    private fun drawTurned(out: Frame, sx: Int, sy: Int, sheets: Array<out Sheet?>) {
        val part = turnedPart ?: Frame(TURNED * 2, TURNED * 2).also { turnedPart = it }; part.pixels.fill(0)
        val frame = if (poseNumber == 15) player.frame else 0; val tall = if (direction < 2) NEAR else FAR
        var top: IntArray? = null
        for (over in listOf(false, true)) {
            val picture = scene.types.person(figure, 15, over); if (picture == 0) continue
            val a = scene.types.picture(picture, direction + 2 and 3); if (a == ObjectType.NO_ANIMATION) continue
            graphics.drawPerson(part, a, minOf(frame, graphics[a].frames - 1), TURNED, TURNED, if (figure == MAN) 601 else 499, look[Look.HAIR], sheets)?.let { top = it }
        }
        for (j in 0 until TURNED * 2) for (i in 0 until TURNED * 2) { val c = part.pixels[j * TURNED * 2 + i]; if (c != 0) out.plot(sx + TURNED - i, sy + TURNED - j - tall, c) }
        top?.let { crystal?.invoke(out, sx + TURNED - it[0], sy + TURNED - it[1] - tall) }
    }

    override fun draw(out: Frame, sx: Int, sy: Int) {
        val sheets = sheets ?: return
        if (activity == HIDDEN) return
        if (headNear && poseNumber in 15..17) {
            // the rest is drawn over the bed
            if (!lies()) figure(out, scene.types.picture(scene.types.person(figure, 19, false), direction), 0, sx, sy, sheets)
            return
        }
        if (poseNumber != IN_STEAM) {
            if (!scene.town && (goal == STANDING || goal == 6)) graphics.draw(out, SHADOW, 0, sx, sy)
            if (scene.town) { player.draw(out, sx, sy, sheets); crystal?.invoke(out, sx, sy - 16) } else figure(out, player.animation, player.frame, sx, sy, sheets)
            (target as? Walker)?.let { if (it.seat == null) it.drawOver(out, sx - screenX, sy - screenY) }
        }
        val over = makeLayer(2)
        if (left > 0 && over.playing && !scene.town) {
            val rise = (if (signFades) Fixed.smoothStep(1000, 2000, left) else 65536) * 10 shr 16
            over.draw(out, sx, sy + rise - 70)
            if (step == SAY) { val p = graphics.point(over.animation, over.frame, 0); graphics.draw(out, topic, 0, sx + p[0], sy + rise - 70 + p[1]) }
        }
    }

    /** The part of the figure that is in front of others or of the furniture. The place of the scene on the screen is given. */
    fun drawOver(out: Frame, left: Int, top: Int) {
        val sheets = sheets ?: return
        if (headNear && poseNumber in 15..17) {
            if (lies()) return drawTurned(out, left + screenX, top + screenY, sheets)
            val sits = scene.types.picture(scene.types.person(figure, 19, true), direction)
            if (sits != ObjectType.NO_ANIMATION) figure(out, sits, 0, left + screenX, top + screenY, sheets)
            return
        }
        val picture = scene.types.person(figure, poseNumber, true)
        if (picture == 0) return
        val animation = scene.types.picture(picture, direction)
        if (animation == ObjectType.NO_ANIMATION) return
        var sx = left + screenX; var sy = top + screenY
        if (poseNumber == IN_STEAM) target!!.let { val s = it.layer(2)!!; val p = graphics.point(s.animation, s.frame, 0); sx = left + it.screenX + p[0]; sy = top + it.screenY + p[1] }
        figure(out, animation, player.frame, sx, sy, sheets)
    }

    companion object {
        private val NOTHING = Task(0, intArrayOf(0), 0)
        private const val NO_POSE = Int.MIN_VALUE
        private const val BATH = 3; private const val BED = 4
        /** Half of the place for a picture that is turned round, and twice the height people lie at on the near side of the bed and on the far one. */
        private const val TURNED = 72; private const val NEAR = 34; private const val FAR = 24
        private var turnedPart: Frame? = null
        const val MAN = 0; const val WOMAN = 1; const val ON_FOOT = 2; const val IN_CAR = 3
        /** Activities. */
        const val REST = 1; const val MOVING = 2; const val WALKING = 3; const val BUSY = 4; const val WAITING = 6; const val TALKED_TO = 7; const val HIDDEN = 8; const val GONE = 9
        const val COMING = 5; const val TEACHING = 10
        /** Postures; the others are those of a few special objects. LYING is also sitting at a table, where the person is in the chair. */
        const val STANDING = 0; const val SITTING = 1; const val LYING = 2; const val ASLEEP = 4
        /** Steps. */
        const val WALK = 1; const val SAY = 5; const val SAY_MORE = 6; const val SAY_ONCE = 7; const val WAIT_FOR_SPOT = 9; const val STAND = 29
        private val CUT = intArrayOf(5, 6, 7, 8, 9, 11, 13, 14, 15, 20, 21, 22, 24, 27, 47, 48, Deeds.ACT)
        private val GIVEN_UP = intArrayOf(1, 12, 23, 38, 39, 40, 43, 44)
        /** Nothing can stop this action. */
        const val ACCIDENT = 4
        /** Lasts until the time has been skipped. */
        const val WORK = 183
        /** For these actions the first number of the task is what to plant or whom to call. */
        private val P_IS_NO_SIGN = intArrayOf(119, 143, 144)
        private val Alone = object : Life { override fun step(who: Walker, step: Int, task: Task) = who.next() }
        private const val NEVER = 0; private const val IN_TIME = 1; private const val AT_MINUTE = 2
        private const val TABLE_CHAIR = 6; private const val SHADOW = 109; private const val IN_STEAM = 45
        private const val PUSH = 0x30000; private const val PUSHED = 0x20000; private const val HURRIED = 2; private const val FAILED = 4
        private val STEP_X = intArrayOf(1, 0, -1, 0); private val STEP_Y = intArrayOf(0, 1, 0, -1)
        /** Pictures of what people talk about, and when each fits. */
        val TOPICS = intArrayOf(2, 5, 5, 9, 10, 1, 11, 289, 13, 321, 15, 1, 16, 289, 18, 257, 19, 261, 20, 257, 21, 257, 22, 1, 23, 513, 24, 257, 25, 257, 27, 257, 28, 305, 29, 1073, 30, 257, 359, 2)
        private val SIGNS = intArrayOf(689, 688, 687, 359, 690, 691, 692)
    }
}
