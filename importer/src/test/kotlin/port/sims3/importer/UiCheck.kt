package port.sims3.importer

import java.io.File
import port.sims3.core.*

/** Repeats what UiDump asked the original for. */
internal fun compareUi(dir: File, g: Graphics, archive: Archive, texts: Texts, fonts: Array<Font>, frame: Frame) = compare(dir, "ui") { expected ->
    texts.language = 1
    val ui = Ui(g, fonts, texts)
    val formData = readForms(archive); var forms = Forms(ui, formData)
    var keys = SoftKeys(); val curtain = Curtain()
    var menu = Menu(0, IntArray(0)); var draw = {}
    var names = IntArray(0); var pick = 0; var step = 3
    val content = object : FormContent {
        override fun list(out: Frame, kind: Int, x: Int, y: Int, w: Int, h: Int, list: ListView) = forms.rows(out, x, y, w, h, { texts[names[it]] }, { it == pick })
    }
    fun hash() = frame.pixels.contentHashCode()
    fun zones(): Int { var h = 1; for (y in 0 until 320 step 7) for (x in 0 until 240 step 9) h = h * 31 + ui.zones.find(x, y); return h }
    fun title(id: Int) = if (id == -1) null else texts[id]
    var inMenu = true
    expected.map { line ->
        val p = line.split(' ')
        val n = p.map { it.toIntOrNull() ?: 0 }
        val asked = p.dropLast(1).joinToString(" ")
        frame.pixels.fill(0xFF405060.toInt()); frame.noClip()
        when (p[0]) {
            "ease" -> "$asked ${Motion.at(n[1], n[2], n[3], n[4])}"
            "panel" -> { ui.panel(frame, n[1], n[2], n[3], n[4]); "$asked ${hash()}" }
            "sheet" -> { ui.sheet(frame, n[1], n[2], n[3], n[4]); "$asked ${hash()}" }
            "box" -> { ui.box(frame, n[1], n[2], n[3], n[4]); "$asked ${hash()}" }
            "button" -> { ui.button(frame, n[1], n[2], n[3], n[4], p[5].toBoolean(), texts[n[6]], n[6] == 489); "$asked ${hash()}" }
            "tab" -> { val h = ui.tab(frame, n[1], n[2], texts[n[4]], n[3]); "tab ${n[1]} ${n[2]} ${n[3]} ${n[4]} $h ${hash()}" }
            "tab2" -> { val h = ui.tab(frame, n[1], n[2], texts[n[3]], title(n[4])); "tab2 ${n[1]} ${n[2]} ${n[3]} ${n[4]} $h ${hash()}" }
            "window" -> { ui.advance(n[1]); ui.window(frame, n[2], n[3], n[4], n[5], title(n[6]), n[7]); "$asked ${hash()}" }
            "scroll" -> { ui.scrollBar(frame, n[1], n[2], n[3], n[4], n[5], n[6], p[7].toBoolean(), p[8].toBoolean()); "$asked ${hash()}" }
            "fitted" -> { ui.fitted(frame, texts[n[1]], n[2], n[3], n[4], n[5]); "$asked ${hash()}" }
            "run" -> {
                if (p[1] == "new") ui.marquee.clear()
                ui.marquee.advance(n[2])
                val align = when (n[9]) { 17 -> Align.CENTER; 24 -> Align.RIGHT; else -> 0 }
                ui.marquee.draw(ui, frame, n[3], texts[n[4]], n[5], n[6], n[7], n[8], align); "$asked ${hash()}"
            }
            "menu" -> {
                inMenu = true
                val m = Menu(n[1], p[2].split(',').map { it.toInt() }.toIntArray())
                m.switches += mapOf(847 to true, 938 to false, 937 to true, 142 to false, 780 to true)
                menu = m; ui.marquee.clear(); ui.zones.clear()
                draw = { m.draw(ui, frame, n[3], intArrayOf(225, 202, 192)[n[4]], n[5], n[6], n[7]) }
                line
            }
            "form" -> {
                inMenu = false
                // the forms of the game come first and are read from its file, ours are described in the line
                val asked = p[1].removeSurrounding("[", "]").split(',').map { it.toInt() }.toIntArray()
                val own = formData.indexOfFirst { it.elements.contentEquals(asked) }
                forms = Forms(ui, if (own >= 0) formData else formData + Form(asked)); forms.content = content
                val id = if (own >= 0) own else formData.size
                p[3].split(',').forEachIndexed { i, v -> ui.slots[i] = v.toInt() }
                names = p[6].split(',').map { it.toInt() }.toIntArray(); pick = n[8]; step = n[10]
                forms.page.set(ui, texts[n[4]], if (n[5] == 1) 172 else 216 * 17 / 20 - ui.scrollBarWidth)
                forms.list.set(names.size, 32, n[7])
                forms.tallList = n[9] == 3; forms.exactScroll = n[9] != 0 && n[9] != 9; forms.switchArrows = n[9] != 9
                ui.zones.clear()
                draw = { forms.draw(frame, id, n[2]) }
                line
            }
            "step" -> if (inMenu) {
                val k = Keys(n[2], n[3])
                val moved = if (n[1] == 0) menu.moveDown(k).also { if (it) ui.marquee.restart() } else menu.moveAcross(k).also { if (it) ui.marquee.clear() }
                ui.marquee.advance(n[4]); draw()
                "step ${p[1]} ${p[2]} ${p[3]} ${p[4]} $moved ${menu.selected} ${zones()} ${hash()}"
            } else {
                val k = Keys(n[2], n[3]); var moved = false
                if (p[1] == "page") forms.page.move(ui, k, n[4]) else moved = forms.list.move(k, n[4], step)
                ui.advance(n[4]); draw()
                "step ${p[1]} ${p[2]} ${p[3]} ${p[4]} $moved ${forms.list.first} ${forms.list.selected} ${forms.page.top} ${zones()} ${hash()}"
            }
            "hold" -> if (p[1] == "new") {
                forms = Forms(ui, formData); forms.list.set(90, 32, n[2]); forms.list.visible = 6
                forms.page.set(ui, List(90) { "a" }.joinToString("|"), 200); forms.page.top = 40
                line
            } else {
                val k = Keys(n[2], n[3]); var moved = false
                if (p[1] == "page") forms.page.move(ui, k, n[4]) else moved = forms.list.move(k, n[4], 1)
                "hold ${p[1]} ${p[2]} ${p[3]} ${p[4]} $moved ${forms.list.first} ${forms.list.selected} ${forms.page.top}"
            }
            "names" -> { keys.show(n[1], n[2]); line }
            "close" -> { curtain.close(); line }
            "open" -> { curtain.open(); line }
            "keys" -> {
                curtain.advance(n[1]); keys.advance(n[1], curtain.moving)
                keys.draw(ui, frame, n[2], curtain.moving); curtain.draw(frame)
                "keys ${p[1]} ${p[2]} ${curtain.moving} ${keys.leftZone} ${keys.rightZone} ${hash()}"
            }
            else -> "?"
        }
    }
}

/** Repeats the steps of EditorDump. */
internal fun compareEditor(dir: File, g: Graphics, archive: Archive, texts: Texts, fonts: Array<Font>, frame: Frame) = compare(dir, "editor") { expected ->
    texts.language = 1
    val wardrobe = readWardrobe(archive)
    lateinit var ui: Ui; lateinit var editor: Editor; var keys = SoftKeys()
    expected.map { line ->
        val p = line.split(' ')
        if (p[0] == "open") {
            ui = Ui(g, fonts, texts); editor = Editor(ui, wardrobe, Random(p[1].toLong()))
            // the names of the keys stay from the visit before
            keys.show(p[2].toInt(), p[3].toInt())
            line
        } else {
            val (now, before, ms) = p.subList(1, 4).map { it.toInt() }
            frame.pixels.fill(0xFF405060.toInt()); frame.noClip(); ui.zones.clear()
            editor.keys(Keys(now, before)); keys.advance(ms, false); editor.advance(ms)
            editor.draw(frame); keys.draw(ui, frame)
            var h = 1
            for (y in 0 until 320 step 7) for (x in 0 until 240 step 9) h = h * 31 + ui.zones.find(x, y)
            "step $now $before $ms ${editor.row} ${editor.value} ${editor.look.values.contentToString().replace(" ", "")} $h ${frame.pixels.contentHashCode()}"
        }
    }
}

/** Walks through the main menu with the keys and touches of the original; whatever the original had after them is compared. */
internal fun compareMenu(dir: File, g: Graphics, archive: Archive, texts: Texts, fonts: Array<Font>, frame: Frame) = compare(dir, "menu") { expected ->
    val wardrobe = readWardrobe(archive); val data = readGameData(archive); val formList = readForms(archive)
    val ui = Ui(g, fonts, texts); val forms = Forms(ui, formList)
    val slots = List(3) { Slot() }; val settings = Settings()
    val order = listOf(Settings.SOUND, Settings.VIBRATION, 937, 142, 780)
    val heard = StringBuilder()
    val sounds = Sounds(settings, object : Speaker {
        var on = false
        override fun play(number: Int, forever: Boolean) { stop(); on = true; heard.append(" play $number $forever") }
        override fun stop() { if (on) heard.append(" stop"); on = false }
        override fun shake(ms: Int) { heard.append(" shake $ms") }
    })
    lateinit var menu: MainMenu
    fun List<String>.state() = Slot().also { s ->
        val (look, traits) = take(2).map { it.trim('[', ']').split(',').map(String::toInt) }
        look.forEachIndexed { i, v -> s.look[i] = v }
        traits.forEachIndexed { i, v -> s.traits[i] = v }
        s.character = this[2].toInt(); s.career = this[3].toInt(); s.money = this[4].toInt(); s.mood = this[5].toInt(); s.used = true
    }
    val shots = System.getenv("SHOTS")?.split(',')?.map { it.toInt() } ?: emptyList() // numbers of lines to look at
    expected.mapIndexed { number, line ->
        val p = line.split(' ')
        if (p[0] == "enter") {
            for (i in p.indices) if (p[i] == "game") slots[p[i + 1].toInt()].let { it.set(p.subList(i + 2, i + 8).state()); it.used = true }
            val from = p.indexOf("settings")
            settings.wishesGiven = p[from + 1].toLong(); settings.wishesDone = p[from + 2].toLong(); settings.language = p[from + 3].toInt()
            order.forEachIndexed { i, id -> settings.switches[id] = p[from + 4 + i].toBoolean() }
            ui.marquee.clear()
            menu = MainMenu(ui, forms, data, wardrobe, Random(p[2].toLong()), slots, settings, "9.8.7", sounds = sounds)
            menu.uncorrected = true
            menu.open(p[1].toInt()); heard.clear()
            return@mapIndexed line
        }
        val touch = if (p[6] == "-") "-" else {
            val x = p[7].toInt(); val y = p[8].toInt()
            val t = when (p[6]) { "press" -> menu.press(x, y); "drag" -> menu.drag(y); else -> menu.release(x, y) }
            "${p[6]} $x $y ${t.held} ${t.once}"
        }
        if (p[4] == "ready") menu.loaded()
        frame.pixels.fill(0xFF405060.toInt()); frame.noClip()
        menu.step(Keys(p[1].toInt(), p[2].toInt()), p[5].toInt())
        menu.draw(frame)
        if (number + 1 in shots) javax.imageio.ImageIO.write(java.awt.image.BufferedImage(240, 320, 1).apply { setRGB(0, 0, 240, 320, frame.pixels, 0, 240) }, "png", File(dir, "menu${number + 1}k.png"))
        var h = 1
        for (y in 0 until 320 step 7) for (x in 0 until 240 step 9) h = h * 31 + ui.zones.find(x, y)
        val left = when (menu.leaving) { null -> ""; MainMenu.Leave.PLAY -> " left 0"; else -> " left -1" }
        val out = StringBuilder(p.subList(0, 6).joinToString(" ") + " $touch : ${menu.screen} ${menu.window} $h " + (if (menu.keysUsed) "0 0" else "${p[3]} ${p[1]}") + left + " ${menu.slot}")
        for (id in order) out.append(if (settings.switches.getValue(id)) " 1" else " 0")
        out.append(" ${settings.wishesGiven} ${settings.wishesDone} ${settings.language}")
        for (s in slots) out.append(" ${s.name}${if (s.used) '+' else '-'}")
        if (menu.leaving == MainMenu.Leave.PLAY) menu.person.let {
            out.append(" ${it.look.values.contentToString()} ${it.traits.contentToString()}".replace(", ", ",") + " ${it.character} ${it.career} ${it.money} ${it.mood}")
        }
        "$out ${if (left != "") 0 else frame.pixels.contentHashCode()} heard$heard".also { heard.clear() }
    }
}
