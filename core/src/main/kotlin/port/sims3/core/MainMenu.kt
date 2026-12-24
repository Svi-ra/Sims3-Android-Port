package port.sims3.core

/** A game as the menu knows it. */
class Slot {
    var name = "A"
    var used = false
    var look = Look.first()
    /** What the person dreams of, a place in [GameData.characters]. */
    var character = -1
    val traits = IntArray(5) { -1 }
    /** The life as it was left, and as it was when it was last surely all right: after a death that one goes on. */
    var life: Saved? = null; var safe: Saved? = null
    var career = -1
    var money = 700
    /** Phrase that names the mood. */
    var mood = 479

    /** What the menu shows of a life. */
    fun show(life: Saved) {
        money = life.number("money", 700); career = life.number("career", -1); mood = life.number("feeling", 479); character = life.number("character", character)
        life["traits"]?.copyInto(traits, endIndex = minOf(5, life["traits"]!!.size))
    }
    fun set(from: Slot) { look = from.look.copy(); character = from.character; from.traits.copyInto(traits); career = from.career; money = from.money; mood = from.mood }
    fun startAgain() { look = Look(); character = -1; traits.fill(-1); career = -1; money = 700; mood = 479 }
}

/** Kept between runs of the game. The switches carry the numbers of their phrases in the menu. */
class Settings {
    val switches = hashMapOf(SOUND to true, VIBRATION to true, 937 to true, 142 to true, 780 to true)
    var language = -1
    /** How houses are shown, see [HouseView.mode]. */
    var view = HouseView.ORIGINAL
    /** Day and night, lamps and shadows. */
    var light = true
    /** Off for the comparison with the original, which has no such lines in its menus. */
    var extras = true
    /** New lives begin in the [SmallHouse], not in the house of the original. */
    var small = true
    /** Wishes that came and that came true in any game, by bits. */
    var wishesGiven = 0L; var wishesDone = 0L
    /** The same for wishes of add-ons, by their names. */
    val addedGiven = sortedSetOf<String>(); val addedDone = sortedSetOf<String>()
    fun given(wish: Wish, n: Int) = if (wish.id != null) wish.id in addedGiven else wishesGiven shr n and 1L != 0L
    fun done(wish: Wish, n: Int) = if (wish.id != null) wish.id in addedDone else wishesDone shr n and 1L != 0L
    companion object {
        const val SOUND = 847; const val VIBRATION = 938
        /** What can be switched while a life is played. */
        val IN_GAME = intArrayOf(SOUND, VIBRATION, 937, 142, 780)
    }
}

/** What a touch means: keys held until the finger is lifted, and those of them that act for one step only. */
class Touch(val held: Int, val once: Int)

/** Everything before the game itself: from the first question to a new person. */
class MainMenu(
    private val ui: Ui, private val forms: Forms, private val data: GameData, private val wardrobe: Wardrobe, private val random: Random,
    val slots: List<Slot>, val settings: Settings, private val version: String, private val otherGames: Boolean = false,
    private val sounds: Sounds = Sounds(settings),
) {
    /** Repeats what is corrected here, for the comparison with the original. */
    var uncorrected = false
    enum class Leave { PLAY, QUIT, OTHER_GAMES }

    private val g = ui.graphics.also { it.common = it.sheets }
    private val texts = ui.texts
    private val figure = Figure(g, wardrobe)
    private val arrows = Arrows(g)
    private val up = AnimationPlayer(g); private val down = AnimationPlayer(g)
    private val soft = SoftKeys(); private var rightKey = 0; private var leftKey = 0
    private val curtain = Curtain()
    private var editor: Editor? = null

    var screen = LOADING; private set
    /** A window over the main menu or [NONE]. */
    var window = NONE; private set
    private var parent = NONE
    private var next = 0
    private var afterLoading = MAIN
    private var loaded = false
    /** Set when the player leaves the menu. */
    var leaving: Leave? = null; private set
    /** The keys held now must count as released until they are pressed anew. */
    var keysUsed = false; private set

    private val main = Menu(457, listOfNotNull(849, if (otherGames) 489 else null, 349, 622, 362, 8, 342).toIntArray())
    private val options = Menu(622, Settings.IN_GAME + intArrayOf(3, 777))
    private val help = Menu(362, HELP)
    private val languages = Menu(3, IntArray(texts.languages.size) { it }, texts.languages.indices.map { texts.languageName(it) })
    /** The line chosen before the last touch or key: a second touch of the same line opens it. */
    private var chosenBefore = -1

    // splash
    private var part = 0; private var partTime = 0; private var partLength = 0

    /** The chosen game, and the person that is seen: that of the chosen game or the one being made. */
    var slot = 0; private set
    val person = Slot()
    private var confirmed = 0
    private var onDelete = false
    private val name = StringBuilder("A")
    private var letter = 0; private var letterCode = 0; private var blink = 0

    init { languages.selected = maxOf(0, settings.language); texts.language = languages.selected }

    fun open(to: Int) {
        choose(0); chooseHint()
        if (to == LANGUAGE || to == SOUND) { afterLoading = SPLASH; go(to) } else { afterLoading = to; go(LOADING) }
    }
    fun loaded() { loaded = true }

    private fun softKeys(right: Int, left: Int) { rightKey = right; leftKey = left; soft.choose(right, left) }
    private fun ok(k: Keys) = k.pressed(Keys.LEFT_SOFT) && leftKey != 0
    private fun cancel(k: Keys) = k.pressed(Keys.RIGHT_SOFT) && rightKey != 0 || k.pressed(Keys.BACK)
    private fun yes(k: Keys) = k.pressed(Keys.OK) || ok(k)
    private fun ask(text: Int, title: Int) { ui.slots[0] = title; page(text, 172) }
    private fun page(text: Int, width: Int) = forms.page.set(ui, if (text == 9) Texts.fill(texts[9], version) else texts[text], width, false)

    private fun show(to: Int) {
        val menu = menuOf(to)
        if (window == NONE && menu != null) { chosenBefore = 0; menu.selected = 0 }
        menu?.rewind()
        parent = NONE
        when (to) {
            RESET -> { ask(778, 777); parent = OPTIONS; softKeys(512, 256) }
            TONGUE -> { languages.selected = texts.language; softKeys(32768, 16384) }
            HELP_TEXT -> { parent = HELPS; softKeys(4, 0) }
            ABOUT -> softKeys(4, 0)
            else -> softKeys(4, 16)
        }
        window = to
    }
    private fun menuOf(window: Int) = when (window) { OPTIONS -> options; HELPS -> help; TONGUE -> languages; else -> null }

    private fun fade(to: Int) { next = to; if (!curtain.closing) curtain.close() }
    private fun go(to: Int) {
        ui.zones.clear(); soft.clearZones()
        val from = screen
        screen = to
        when (to) {
            LOADING -> { softKeys(0, 0); loaded = false; main.selected = 0; chosenBefore = -1 }
            QUIT -> leaving = Leave.QUIT
            LANGUAGE -> softKeys(0, 16384)
            SOUND -> { softKeys(512, 256); ask(848, 847) }
            SPLASH -> { sounds.music(true); softKeys(0, 0); curtain.stop(); splash(0) }
            MAIN -> { part = SPLASH_END; softKeys(0, 16) }
            GOALS -> { forms.list.set(data.wishes.size, 3 * ui.lineHeight + 6, -1); softKeys(4, 0) }
            EDITOR -> {
                if (from != DREAM && from != LEAVE_EDITOR) { editor = Editor(ui, wardrobe, random, figure, arrows).also { person.look = it.look } }
                else if (from == DREAM) figure.stand(person.look, false)
                editor!!.resume()
                softKeys(4, 2)
            }
            DREAM -> { forms.list.set(data.characters.size, Forms.ROW, 0); figure.stand(person.look, true); page(219, 192); softKeys(4, if (person.character != -1) 2 else 0) }
            TRAITS -> { forms.list.set(USUAL_TRAITS, Forms.ROW, 0); figure.stand(person.look, true); page(223, 192); softKeys(4, if (-1 in person.traits) 0 else 2) }
            NAME -> {
                if (from != START) { letter = name.length - 1; blink = 0; letterCode = name.last() - 'A' }
                up.play(678, true, true); down.play(672, true, true)
                softKeys(4, 2)
            }
            LEAVE_EDITOR -> { ask(7, 6); softKeys(512, 256) }
            START -> { ask(527, 526); softKeys(512, 256) }
            GAMES -> { onDelete = false; dress(); softKeys(4, 16) }
            DELETE -> { onDelete = false; if (slot != 0) { choose(0); dress() }; softKeys(64, if (slots[slot].used) 32 else 0) }
            DELETE_SURE -> { softKeys(512, 256); ask(265, 264) }
            QUIT_SURE -> { ask(343, 342); softKeys(512, 256) }
        }
    }
    private fun dress() { figure.stand(person.look, false); figure.dress(person.look) }
    private fun choose(n: Int) { slot = n; if (slots[n].used) person.set(slots[n]) }
    private fun forget(n: Int) { slots[n].name = "A"; slots[n].used = false; slots[n].life = null; slots[n].safe = null }

    /** One step of the game; [draw] shows its result. */
    fun step(keys: Keys, ms: Int) {
        ui.zones.clear(); soft.clearZones(); keysUsed = screen == LOADING
        curtain.advance(ms)
        if (screen != LOADING && !curtain.moving) {
            if (next != 0) { go(next); curtain.open(); next = 0 }
            else if (window != NONE) { if (window == TONGUE) language(keys) else overlay(keys, ms); if (window == NONE) go(screen) }
            else input(keys, ms)
        }
        soft.advance(ms, curtain.moving)
        if (screen == LOADING) { if (!curtain.moving && loaded) go(afterLoading); return }
        if (screen != LANGUAGE && screen != SOUND) sounds.music(true)
        ui.marquee.advance(ms)
        when (screen) {
            SPLASH -> { partTime += ms; if (partTime >= partLength) if (part == 13) partTime %= 750 else splash(part + 1) }
            EDITOR -> editor!!.advance(ms)
            DREAM -> figure.advance(ms, person.look, true)
            TRAITS -> { figure.advance(ms, person.look, true); ui.marquee.advance(ms) }
            NAME -> blink += ms
            GAMES -> figure.advance(ms, person.look, false)
        }
    }
    private fun splash(n: Int) { if (n >= PARTS.size) go(MAIN) else partLength = PARTS[n]; part = n; partTime = 0 }

    private fun overlay(k: Keys, ms: Int) {
        if (window == HELP_TEXT || window == ABOUT) forms.page.move(ui, k, ms)
        else if (window == RESET && ok(k)) {
            for (i in slots.indices) forget(i)
            settings.wishesGiven = 0; settings.wishesDone = 0; settings.addedGiven.clear(); settings.addedDone.clear()
            person.startAgain()
            main.select(622)
            show(NONE)
        }
        val menu = menuOf(window)
        if (menu != null) {
            if (yes(k)) {
                val item = menu.items[menu.selected]
                val topic = HELP.indexOf(item)
                when {
                    topic >= 0 -> { ui.slots[0] = item; page(HELP_TEXTS[topic], 216 * 17 / 20 - ui.scrollBarWidth); forms.page.top = 0; show(HELP_TEXT) }
                    item in settings.switches -> switch(item)
                    item == 3 -> show(TONGUE)
                    item == 777 -> show(RESET)
                }
                keysUsed = true
                return
            }
            move(menu, k)
        }
        if (cancel(k)) show(parent)
    }
    private fun switch(item: Int) {
        val on = !settings.switches.getValue(item)
        if (!on && item == Settings.SOUND) sounds.music(false)
        settings.switches[item] = on
        if (on && item == Settings.SOUND) sounds.music(true)
        if (item == Settings.VIBRATION) sounds.shake(600)
    }
    private fun move(menu: Menu, k: Keys) { val was = menu.selected; if (menu.moveDown(k)) { chosenBefore = was; ui.marquee.restart() } }
    private fun language(k: Keys) {
        if (yes(k)) {
            settings.language = languages.selected; texts.language = languages.selected; ui.marquee.clear()
            if (window == TONGUE) show(OPTIONS) else fade(SOUND)
        } else if (cancel(k)) { if (window == TONGUE) { texts.language = settings.language; show(OPTIONS) } }
        else { val was = languages.selected; move(languages, k); if (languages.selected != was) texts.language = languages.selected }
    }

    private fun input(k: Keys, ms: Int) {
        when (screen) {
            LANGUAGE -> language(k)
            SOUND -> if (yes(k)) { settings.switches[Settings.SOUND] = true; fade(LOADING) } else if (k.pressed(Keys.RIGHT_SOFT)) { settings.switches[Settings.SOUND] = false; fade(LOADING) }
            SPLASH -> if (part == 13 && k.pressed(Keys.OK) && !k.pressed(Keys.LEFT_SOFT)) splash(14)
            MAIN -> if (yes(k)) when (main.items[main.selected]) {
                849 -> { confirmed = 0; choose(0); go(GAMES) }
                349 -> go(GOALS)
                622 -> show(OPTIONS)
                8 -> { ui.slots[0] = 8; page(9, 216 * 17 / 20 - ui.scrollBarWidth); forms.page.top = 0; show(ABOUT) }
                362 -> show(HELPS)
                489 -> leaving = Leave.OTHER_GAMES
                342 -> go(QUIT_SURE)
            } else if (cancel(k)) go(QUIT_SURE) else move(main, k)
            GOALS -> { forms.list.move(k, ms, 3); if (cancel(k)) go(MAIN) }
            EDITOR -> if (cancel(k)) go(LEAVE_EDITOR) else if (ok(k)) fade(DREAM) else editor!!.keys(k)
            LEAVE_EDITOR -> if (yes(k)) go(GAMES) else if (cancel(k)) go(EDITOR)
            DREAM -> {
                forms.list.move(k, ms, 1)
                if (cancel(k)) go(EDITOR) else if (ok(k)) go(TRAITS)
                else if (k.pressed(Keys.OK) && !k.pressed(Keys.LEFT_SOFT)) dream(forms.list.selected)
            }
            TRAITS -> {
                forms.list.move(k, ms, 1)
                if (cancel(k)) go(DREAM) else if (ok(k)) go(NAME)
                else if (k.pressed(Keys.OK) && !k.pressed(Keys.LEFT_SOFT)) trait(forms.list.selected)
            }
            NAME -> name(k)
            START -> if (yes(k)) begin() else if (cancel(k)) go(NAME)
            GAMES, DELETE -> games(k)
            DELETE_SURE -> if (yes(k)) { forget(slot); go(GAMES) } else if (cancel(k)) go(DELETE)
            QUIT_SURE -> if (yes(k)) go(QUIT) else if (cancel(k)) go(MAIN)
        }
    }
    private fun dream(n: Int) { person.character = n; softKeys(4, 2) }
    /** Opposite traits exclude each other. */
    private fun trait(n: Int) {
        val t = person.traits
        fun drop(v: Int) { val i = t.indexOf(v); if (i != -1) t[i] = -1 }
        if (n in t) drop(n) else { data.traits[n].opposite.let { if (it != -1) drop(it) }; val free = t.indexOf(-1); if (free != -1) t[free] = n }
        softKeys(4, if (-1 in t) 0 else 2)
    }
    private fun begin() {
        val s = slots[slot]
        val mask = data.characters[person.character].mask
        for ((i, w) in data.wishes.withIndex()) if (w.mask and mask != 0) settings.wishesGiven = settings.wishesGiven or (1L shl i)
        s.set(person); s.name = name.toString(); s.used = true; s.life = null; s.safe = null
        leaving = Leave.PLAY
    }

    private fun put(at: Int, code: Int) { val c = 'A' + Math.floorMod(code, 26); if (at >= name.length) name.append(c) else name.setCharAt(at, c) }
    private fun name(k: Keys) {
        fun back() { if (letter != 0) letter--; letterCode = name[letter] - 'A' }
        when {
            ok(k) -> go(START)
            k.pressed(Keys.BACK) -> {
                val was = letter
                if (was == 0 && letterCode == 0) { go(TRAITS); return }
                back()
                if (letter == 0 && was == 0) { letterCode = 0; put(0, 0) }
                name.setLength(letter + 1)
            }
            cancel(k) -> go(TRAITS)
            k.pressed(Keys.LEFT) -> { back(); name.setLength(letter + 1) }
            k.pressed(Keys.RIGHT or Keys.OK) -> { if (letter < LONGEST_NAME - 1) { letter++; letterCode = 0 }; put(letter, letterCode) }
            k.pressed(Keys.UP) -> put(letter, ++letterCode)
            k.pressed(Keys.DOWN) -> put(letter, --letterCode)
        }
    }

    private fun games(k: Keys) {
        val any = k.pressed(Keys.OK) || k.pressed(Keys.LEFT_SOFT)
        // the key under the screen opens at once, the middle one asks for a second press
        if (ok(k)) confirmed = slot
        val was = if (onDelete) slots.size else slot
        var now = was
        val deleting = screen == DELETE
        if (cancel(k)) { confirmed = 0; go(if (deleting) GAMES else MAIN) }
        else if (yes(k)) {
            if (onDelete) go(DELETE)
            else if (deleting) { if (slots[slot].used) go(DELETE_SURE) }
            else if (confirmed == slot) {
                if (slots[slot].used) { person.set(slots[slot]); leaving = Leave.PLAY }
                else { person.startAgain(); go(EDITOR); dress(); letter = 0; name.setLength(0); name.append('A') }
            }
        } else if (k.pressed(Keys.UP)) { if (now > 0) now-- } else if (k.pressed(Keys.DOWN) && now < slots.size - if (deleting) 1 else 0) now++
        if (now != was) point(now)
        if (any) confirmed = slot
    }
    private fun point(n: Int) {
        onDelete = n == slots.size
        if (!onDelete) { choose(n); if (slots[slot].used) dress() }
        if (screen == DELETE) softKeys(64, if (slots[slot].used) 32 else 0)
    }

    // touches ---------------------------------------------------------------------------------------------------------------------

    private var downX = 0; private var downY = 0; private var dragY = 0; private var zone = -1

    fun press(x: Int, y: Int): Touch {
        downX = x; downY = y; dragY = y
        zone = ui.zones.find(x, y)
        var once = 0
        fun corner(from: Int, w: Int) = x > from && x < from + w && y > 295 && y < 395
        if (soft.left >= 0 && corner(0, soft.leftZone)) { zone = 10; once = once or ZONE_KEYS[10] }
        if (soft.right >= 0 && corner(240 - soft.rightZone, soft.rightZone)) { zone = 11; once = once or ZONE_KEYS[11] }
        if (zone in 1..11) return Touch(ZONE_KEYS[zone], once)
        val n = zone - Zones.ROWS
        if (zone == -1) return NOTHING
        val menu = menuOf(window)
        if (window != NONE) {
            if (menu != null) { chosenBefore = menu.selected; menu.selected = n }
            if (window == TONGUE) texts.language = languages.selected
        } else when (screen) {
            MAIN -> { chosenBefore = main.selected; main.selected = n }
            LANGUAGE -> { chosenBefore = languages.selected; languages.selected = n; if (chosenBefore != n) texts.language = n else fade(SOUND) }
            DREAM -> { forms.list.selected = n; dream(n) }
            TRAITS -> { forms.list.selected = n; trait(n) }
            GAMES, DELETE -> if (n != if (onDelete) slots.size else slot) point(n)
        }
        return NOTHING
    }
    /** A finger that started on an empty place scrolls: a line for every 15 pixels. */
    fun drag(y: Int): Touch {
        if (ui.zones.find(downX, downY) != -1 || screen == MAIN && window == NONE) return NOTHING
        val lines = (dragY - y) / 15
        if (lines == 0) return NOTHING
        dragY = y
        return if (lines < 0) Touch(Keys.DOWN, Keys.DOWN) else Touch(Keys.UP, Keys.UP)
    }
    fun release(x: Int, y: Int): Touch {
        val same = zone != -1 && ui.zones.find(x, y) == zone
        val menu = if (window != NONE) menuOf(window) else if (screen == MAIN || screen == GAMES || screen == DELETE) main else null
        val open = same && menu != null && chosenBefore == menu.selected
        return Touch(if (open) Keys.OK else 0, (if (open) Keys.OK else 0) or if (zone in 1..11) ZONE_KEYS[zone] else 0)
    }

    // pictures --------------------------------------------------------------------------------------------------------------------

    private fun whole(out: Frame, color: Int) = ui.fill(out, color, 0, 0, 240, 320)
    fun draw(out: Frame) {
        forms.content = content
        forms.tallList = screen == GOALS; forms.exactScroll = screen != DREAM && screen != TRAITS; forms.switchArrows = true
        if (window != NONE) {
            backdrop(out)
            when (window) {
                OPTIONS -> { options.switches.putAll(settings.switches); options.draw(ui, out, Menu.FRAMED, 225) }
                HELPS -> help.draw(ui, out, Menu.FRAMED)
                TONGUE -> languages.draw(ui, out, Menu.FRAMED)
                RESET -> forms.draw(out, QUESTION)
                HELP_TEXT, ABOUT -> forms.draw(out, LONG_TEXT)
            }
            soft.draw(ui, out)
        } else when (screen) {
            LOADING -> drawLoading(out)
            LANGUAGE -> { whole(out, 48); languages.draw(ui, out, Menu.FRAMED); soft.draw(ui, out) }
            SOUND -> { whole(out, 48); question(out) }
            SPLASH -> drawSplash(out)
            MAIN -> { backdrop(out); drawMain(out) }
            GOALS -> {
                ui.written[9] = "${texts[350]}${java.lang.Long.bitCount(settings.wishesDone) + data.wishes.count { it.id != null && it.id in settings.addedDone }}${texts[346]}${data.wishes.size}"
                ui.written[8] = "${texts[351]}${java.lang.Long.bitCount(settings.wishesGiven) + data.wishes.count { it.id != null && it.id in settings.addedGiven }}${texts[346]}${data.wishes.size}"
                ui.slots[1] = -9; ui.slots[2] = -8
                forms.draw(out, 3); soft.draw(ui, out)
            }
            EDITOR -> { editor!!.draw(out); soft.draw(ui, out, 0, curtain.moving) }
            LEAVE_EDITOR -> { editor!!.draw(out); ui.shade(out); question(out) }
            DREAM, TRAITS -> { forms.draw(out, if (screen == DREAM) 20 else 21); figure.drawCentered(out, person.look, 240, 295); soft.draw(ui, out, 0, curtain.moving) }
            NAME -> drawName(out)
            START -> { drawName(out); ui.shade(out); question(out) }
            GAMES, DELETE -> drawGames(out)
            DELETE_SURE -> { drawGames(out); ui.shade(out); question(out) }
            QUIT_SURE -> { backdrop(out); drawMain(out); ui.shade(out); question(out) }
        }
        curtain.draw(out)
    }
    private fun drawLoading(out: Frame) {
        whole(out, 48)
        forms.draw(out, LOADING_TEXT, -25)
        g.draw(out, 717, loadingFrame, 120, loadingY)
        loadingFrame = (loadingFrame + 1) % g[717].frames
    }
    /** The clock of the loading screen stands over the place of a hint, which the game never shows here. */
    private fun chooseHint() {
        var n: Int
        do n = random.range(0, HINTS - 1) while (n == hint)
        hint = n
        loadingFrame = 0
        loadingY = 290 - ui.lineHeight * (ui.use(Ui.PLAIN).wrap(texts[FIRST_HINT + n], 192).size - 1) - 2 * ui.lineHeight + 15
    }
    private var hint = -1; private var loadingFrame = 0; private var loadingY = 0
    private fun question(out: Frame) { forms.draw(out, QUESTION); soft.draw(ui, out, 0, curtain.moving) }
    private fun backdrop(out: Frame) = g.draw(out, 361, 8, 120, 160)

    private fun drawSplash(out: Frame) {
        ui.zones[9, 0, 0, 240] = 320
        when (part) {
            0, 4 -> whole(out, 0)
            1, 2, 3 -> { whole(out, 31); g.draw(out, 360, 0, 120, 160) }
            5 -> { val v = minOf(partTime * 255 / partLength, 255); out.color(v shl 16 or (v shl 8) or v); out.fillRect(0, 0, 240, 320) }
            6 -> whole(out, 1)
            in 7..11 -> { whole(out, 1); logo(out) }
            12, 13, 14 -> { backdrop(out); logo(out); if (part == 14) drawMain(out) }
            15, 16, 17 -> { backdrop(out); drawMain(out) }
        }
    }
    private fun share() = if (partLength != 0) ((partTime.toLong() shl 16) / partLength).toInt() else 0
    private fun logo(out: Frame) {
        val t = share()
        if (part >= 12) backdrop(out)
        if (part >= 11) g.draw(out, 361, 6, 120, 160)
        g.draw(out, 361, 0, 120, 160)
        val slide = if (part == 10) Motion.at(240, 120, t, 3) else 120
        val pushed = minOf(0, slide - 120)
        if (part >= 8) {
            val y = if (part == 8) Motion.at(-g.height(361, 1), 160, t, 4) else 160
            if (y >= 160) g.draw(out, 361, 2, 120, 160)
            g.draw(out, 361, 1, pushed + 120, y)
            val p = g.point(361, 9, 1)
            subtitle(out, pushed + 120 + p[0], y + p[1], Align.BOTTOM)
        }
        if (part >= 9) {
            val x = if (part == 9) Motion.at(0, 120, t, 3) else 120
            val p = g.point(361, 3, 0)
            ui.text(out, texts[852], 3, x + pushed + p[0], 160 + p[1], Align.CENTER or Align.MIDDLE)
        }
        if (part >= 10) { g.draw(out, 361, 4, slide, 160); if (slide <= 120) g.draw(out, 361, 5, slide, 160) }
        if (part == 13 && partTime % 750 < 375) {
            val p = g.point(361, 7, 0); val f = ui.use(Ui.BOLD); val text = texts[645]
            f.drawLines(out, text, f.wrap(text, 224), 120 + p[0], 160 + p[1], Align.CENTER, gap = 1)
        }
        ui.zones[9, 0, 0, 240] = 320
    }
    private fun subtitle(out: Frame, x: Int, y: Int, align: Int) {
        if (align == Align.BOTTOM) ui.use(5).draw(out, texts[939], x, y, align) else ui.text(out, texts[939], 5, x, y, align)
    }

    private fun drawMain(out: Frame) {
        val rows = main.size; val h = rows * 36 - 1 + 14 + 19 + 4; val y = (308 - h shr 1) + 5
        val t = share()
        val tall = if (part == 14) Motion.at(25, h, t, 0) else h
        ui.window(out, 25, if (part == 14) (320 - tall shr 1) + 5 else y, 190, tall, null, Ui.WINDOW_MESSAGE)
        if (part >= 15) {
            val x = 120 - (g.width(361, 9) shr 1); val to = y + 9
            val at = if (part == 15) Motion.at(-g.height(361, 9), to, t, 3) else to
            g.draw(out, 361, 9, x, at)
            val a = g.point(361, 9, 0); ui.text(out, texts[852], 4, x + a[0], at + a[1], Align.CENTER or Align.MIDDLE)
            val b = g.point(361, 9, 2); subtitle(out, x + b[0], at + b[1], Align.MIDDLE)
        }
        if (part >= 16) {
            val moving = if (part == 16) partTime / 200 else rows
            for (i in 0 until rows) {
                val top = y + 28 + i * 36
                ui.zones[Zones.ROWS + i, 32, top, 176] = 35
                if (i > moving) break
                val id = main.items[i]
                ui.button(out, 32, top + if (i == moving) Motion.at(-3, 0, ((partTime % 200 shl 16) / 200), 5) else 0, 176, 35, i == main.selected, texts[id], id == 489)
            }
        }
        if (part >= 17) soft.draw(ui, out, if (part == 17) 25 - Motion.at(0, 25, t, 0) else 0, curtain.moving)
    }

    private fun drawName(out: Frame) {
        ui.studio(out, 0, 0, 240, 295)
        val small = ui.lineHeight + 2
        val tall = small * 6 + 31
        ui.tab(out, 36, 168, texts[523], null)
        val face = g.height(797); val y = if (face > 249 - tall) face + 47 else 299 - tall
        val x = 36 + (168 - ui.width(name, Ui.PLAIN) shr 1)
        val line = ui.lineHeight - 2; val ah = g.height(674); val aw = g.width(674)
        val lx = 36 - aw shr 1; val rx = 240 - lx - aw + 1; val ay = 30 - (ah - line shr 1); val vy = lx + 44
        val ux = 78 - (aw shr 1); val dx = 162 - (aw shr 1) - 1
        arrows.left.draw(out, lx, ay); arrows.right.draw(out, rx + aw, ay); up.draw(out, ux, vy); down.draw(out, dx, vy)
        ui.zones[Zones.PREVIOUS, lx - 30, ay - 30, aw + 60] = ah + 60; ui.zones[Zones.NEXT, rx - 30, ay - 30, aw + 60] = ah + 60
        ui.zones[Editor.UP, ux - 30, vy - 30 shr 1, aw + 60] = ah + 60; ui.zones[Editor.DOWN, dx - 30, vy - 30 shr 1, aw + 60] = ah + 60
        ui.text(out, name, Ui.PLAIN, x, 25)
        if (blink / 750 % 2 == 1) ui.fill(out, 0, x + ui.font.width(name, 0, letter), line + 30, if (letter < name.length) ui.font.width(name, letter, letter + 1) else 5, 1)
        val middle = (y - 44 shr 1) + 44
        g.draw(out, 797, 0, 120, middle)
        val p = g.point(797, 0, 0); figure.drawFace(out, person.look, 120 + p[0], middle + p[1])
        ui.window(out, 36, y, 168, tall, texts[data.characters[person.character].name], Ui.WINDOW)
        ui.box(out, 39, y + 21, 162, small * 5 + 6)
        for ((i, t) in person.traits.withIndex()) ui.text(out, texts[data.traits[t].name], Ui.PLAIN, 120, y + 25 + small * i, Align.CENTER)
        soft.draw(ui, out, 0, curtain.moving)
    }

    private fun drawGames(out: Frame) {
        val choosing = screen == GAMES; val filled = !onDelete && slots[slot].used
        ui.fill(out, if (choosing) 48 else 14, 0, 0, 240, 295)
        out.rows(3, 289) { ui.studio(out, 3, 3, 64, 289) }
        out.color(g.colors[0]); out.drawRect(3, 3, 63, 288)
        if (filled) figure.draw(out, person.look, 35, 253)
        var y = ui.tab(out, 70, 167, texts[if (choosing) 790 else 263]) + 3
        val line = ui.lineHeight + 2; val low = (line shl 2) + 8; val bottom = 270 - low; val tall = (bottom - 3 - y - 6) / 3
        for ((i, s) in slots.withIndex()) {
            ui.button(out, 70, y, 167, tall, !onDelete && i == slot, if (s.used) s.name else texts[526])
            ui.zones[Zones.ROWS + i, 70, y, 167] = tall
            y += tall + 3
        }
        ui.box(out, 70, bottom, 167, low, 0)
        if (filled) {
            y = bottom + 5
            ui.text(out, texts[data.characters[person.character].name], Ui.PLAIN, 74, y); y += line
            ui.text(out, texts[850], Ui.PLAIN, 74, y); ui.text(out, texts[person.mood], Ui.PLAIN, 233, y, Align.RIGHT); y += line
            val job = texts[if (person.career == -1) 204 else data.careers[person.career].name]
            val long = ui.width(texts[162], Ui.PLAIN) + ui.width(job, Ui.PLAIN) > 142
            ui.text(out, texts[162], Ui.PLAIN, 74, y); ui.text(out, job, Ui.PLAIN, 233, if (long) y + line else y, Align.RIGHT)
            // a long name of the job takes the row of the money; the original then wrote the money under the box
            if (long && !uncorrected) ui.text(out, texts.money(person.money), Ui.PLAIN, 233, bottom + 5, Align.RIGHT)
            else ui.text(out, texts.money(person.money), Ui.PLAIN, 74, if (long) y + 2 * line - 1 else y + line)
        }
        if (choosing) { ui.button(out, 70, 273, 167, 19, onDelete, texts[264]); ui.zones[Zones.ROWS + 3, 70, 273, 167] = 19 }
        soft.draw(ui, out, 0, curtain.moving)
    }

    private val content = object : FormContent {
        override fun list(out: Frame, kind: Int, x: Int, y: Int, w: Int, h: Int, list: ListView) = when (kind) {
            0 -> forms.rows(out, x, y, w, h, { texts[data.characters[it].name] }, { it == person.character })
            1 -> forms.rows(out, x, y, w, h, { texts[data.traits[it].name] }, { it in person.traits })
            2 -> goals(out, x, y, w, h, list)
            else -> {}
        }
        override fun own(out: Frame?, element: Int, value: Int, box: Box) = when (element) { 30 -> about(out, box); 31 -> chosenTraits(out, box); else -> 0 }
    }
    /** First the wishes that came true, then those that came, then the unknown ones. */
    private fun goals(out: Frame, x: Int, y: Int, w: Int, h: Int, list: ListView) {
        fun given(n: Int) = settings.given(data.wishes[n], n)
        fun done(n: Int) = given(n) && settings.done(data.wishes[n], n)
        val all = data.wishes.indices
        val order = all.filter(::done) + all.filter { given(it) && !done(it) }
        ui.wishRows(out, x, y, w, h, list, bottom = h) { i ->
            order.getOrNull(i).let { if (it == null) WishRow(329, 682, 2) else WishRow(data.wishes[it].text, 682, if (done(it)) 1 else 0) }
        }
    }
    /** The description of the dream under the cursor. The box has room for the longest one, so the original never comes to scrolling it. */
    private fun about(out: Frame?, b: Box): Int {
        val line = ui.lineHeight + 1; val width = b.w - 25
        val most = maxOf(4, data.characters.maxOf { ui.font.wrap(texts[it.about], width).size })
        val h = 8 + most * line
        if (out == null) return h
        ui.box(out, b.x, b.y, b.w, h)
        val text = texts[data.characters[forms.list.selected].about]
        val font = ui.use(Ui.PLAIN); val lines = font.wrap(text, width)
        ui.text(out, texts[218], Ui.PLAIN, b.x + 4, b.y + 4)
        font.drawLines(out, text, lines, b.x + 4, b.y + 4 + line, gap = 1)
        return h
    }
    private fun chosenTraits(out: Frame?, b: Box) = ui.traitBox(out, b, 224, person.traits.toList(), data)

    companion object {
        const val NONE = -1
        /** Screens, numbered as in the original. */
        const val LOADING = 1; const val QUIT = 3; const val LANGUAGE = 4; const val SOUND = 5; const val SPLASH = 6; const val MAIN = 7; const val GOALS = 8
        const val EDITOR = 10; const val DREAM = 11; const val TRAITS = 12; const val NAME = 13; const val GAMES = 14; const val DELETE = 15; const val DELETE_SURE = 16
        const val LEAVE_EDITOR = 17; const val START = 18; const val QUIT_SURE = 19
        /** Windows over the main menu. */
        const val OPTIONS = 0; const val RESET = 2; const val HELPS = 3; const val HELP_TEXT = 4; const val ABOUT = 5; const val TONGUE = 6
        private const val LOADING_TEXT = 0; private const val FIRST_HINT = 425; private const val HINTS = 32
        private const val QUESTION = 1; private const val LONG_TEXT = 2
        /** The last traits come with the dream and cannot be chosen. */
        private const val USUAL_TRAITS = 17
        private const val LONGEST_NAME = 8
        private const val SPLASH_END = 18
        private val PARTS = intArrayOf(500, 1000, 3000, 600, 500, 600, 300, 750, 700, 600, 600, 300, 750, 750, 500, 750, 1000, 500, 0)
        val HELP = intArrayOf(923, 1023, 1025, 1027, 1031, 1029, 1034, 898, 914, 928, 935, 903, 901, 916, 931)
        val HELP_TEXTS = intArrayOf(924, 1022, 1024, 1026, 1030, 1028, 1032, 899, 915, 929, 936, 904, 902, 917, 932)
        private val ZONE_KEYS = intArrayOf(0, 8, 16, 32, 64, 128, 256, 512, 1024, 1, 2048, 4096)
        private val NOTHING = Touch(0, 0)
    }
}
