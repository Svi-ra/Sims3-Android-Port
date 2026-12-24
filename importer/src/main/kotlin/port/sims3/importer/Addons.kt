package port.sims3.importer

import java.io.File
import port.sims3.core.*
import port.sims3.core.Animation.Companion.POINT
import port.sims3.core.Animation.Companion.SPRITE
import port.sims3.core.Animation.Companion.SPRITE_MIRRORED

/** A folder with addon.json and pictures, see docs/ADDONS.md. */
interface AddonSource { val folder: String; /** null if there is no such file */ fun read(file: String): ByteArray? }

/** What became of a folder: [error] is null if the add-on is in the game. */
class AddonResult(val folder: String, val name: String, val error: String?) { override fun toString() = if (error == null) "$folder: $name" else "$folder: NOT LOADED: $error" }

/** The add-ons in the folders of [dir]. */
fun addonsIn(dir: File): List<AddonSource> = dir.listFiles { f -> File(f, DESCRIPTION).isFile }.orEmpty().sortedBy { it.name }.map { f ->
    object : AddonSource {
        override val folder = f.name
        override fun read(file: String) = File(f, file).takeIf { it.isFile && it.length() < 4_000_000 }?.readBytes()
    }
}
private const val DESCRIPTION = "addon.json"
private val ID = Regex("[a-z][a-z0-9_]{0,31}")
private val FILE = Regex("([A-Za-z0-9_-]+/)*[A-Za-z0-9_-]+\\.png")

/** The game with add-ons. One that has a mistake is left out as a whole, with all others as they are. The order does not matter for saved lives. */
fun Content.with(addons: List<AddonSource>, results: MutableList<AddonResult> = ArrayList()): Content {
    if (addons.isEmpty()) return this
    var parts = Parts(this); val ids = HashSet<String>()
    // those that need others wait for them
    var left = addons.map { a ->
        try {
            val text = a.read(DESCRIPTION) ?: throw AddonError("no $DESCRIPTION")
            val f = Fields(Json(text.toString(Charsets.UTF_8)).read() as? Map<*, *> ?: throw AddonError("$DESCRIPTION must be { ... }"), DESCRIPTION)
            f.number("format", 1..1)
            val id = f.text("id"); if (!ID.matches(id)) f.fail("\"id\" must be small latin letters, digits and _")
            if (!ids.add(id)) f.fail("there is another add-on \"$id\"")
            Waiting(a, f, id, f.list("needs").map { it as? String ?: f.fail("\"needs\" must have ids of add-ons") })
        } catch (e: AddonError) { results += AddonResult(a.folder, "", e.message); null }
    }.filterNotNull()
    val there = HashSet<String>()
    while (left.isNotEmpty()) {
        val ready = left.filter { it.needs.all(there::contains) }
        if (ready.isEmpty()) { for (w in left) results += AddonResult(w.source.folder, w.id, "needs ${(w.needs - there).joinToString()}"); break }
        for (w in ready) try {
            val trial = parts.copy()
            val name = AddonReader(trial, w.source, w.id, w.fields).read()
            parts = trial; there += w.id
            results += AddonResult(w.source.folder, name, null)
        } catch (e: AddonError) { results += AddonResult(w.source.folder, w.id, e.message) }
        left = left - ready.toSet()
    }
    return parts.content()
}
private class Waiting(val source: AddonSource, val fields: Fields, val id: String, val needs: List<String>)

/** The tables while they grow. */
private class Parts(val base: Content) {
    private val g = base.ui.graphics; private val d = base.data
    var texts = base.ui.texts.languages.map { ArrayList<String>() }
    var sheets = g.sheets.toList(); var sprites = g.sprites.toList(); var animations = g.animations.toList(); var pictures = emptyList<Int>()
    var types = base.types.types.toList(); var items = base.items; var recipes = base.recipes; var people = d.people; var wishes = d.wishes; var actions = d.actions
    var typeNames = emptyList<String>(); var itemNames = emptyList<String>(); var peopleNames = emptyList<String>()

    fun copy() = Parts(base).also { p ->
        p.texts = texts.map { ArrayList(it) }; p.sheets = sheets; p.sprites = sprites; p.animations = animations; p.pictures = pictures; p.types = types; p.items = items; p.recipes = recipes
        p.people = people; p.wishes = wishes; p.actions = actions; p.typeNames = typeNames; p.itemNames = itemNames; p.peopleNames = peopleNames
    }
    val firstText = base.ui.texts.size
    fun content(): Content {
        val ui = Ui(Graphics(sheets.toTypedArray(), sprites.toTypedArray(), animations.toTypedArray(), g.colors), base.ui.fonts, base.ui.texts.with(texts))
        val data = GameData(d.skills, d.careers, d.characters, wishes, d.needs, d.moods, d.traits, d.relationScales, d.relations, people, d.talkMoods, actions, d.events, d.favours)
        val all = base.types.with(types.toTypedArray(), pictures)
        fun named(count: Int, added: List<String>) = Named(count - added.size, added)
        return Content(ui, Forms(ui, base.forms.forms), data, base.wardrobe, all, base.styles, items, recipes, base.houses, base.places, base.streetTiles, base.wallTiles, base.sounds,
            Names(named(types.size, typeNames), named(items.size, itemNames), named(people.size, peopleNames), named(wishes.size, wishes.mapNotNull { it.id }), all), base.surfaces)
    }
}

/** Puts one add-on into [p]. References are numbers of the original, ids of the same add-on or "addon:id". */
private class AddonReader(private val p: Parts, private val source: AddonSource, private val addon: String, private val f: Fields) {
    private val languages = p.base.ui.texts.languages
    /** The fonts for texts; the others have a few signs of the minigames. */
    private val written = listOf(Ui.BOLD, Ui.PLAIN).map { p.base.ui.fonts[it] }
    private val sheets = HashMap<String, Int>()
    private val ids = HashSet<String>()

    fun read(): String {
        val names = f.any("name"); val name = names as? String ?: (names as? Map<*, *>)?.values?.firstOrNull() as? String ?: f.fail("no \"name\"")
        f.text("version", ""); f.text("author", ""); f.any("about")
        each("objects", ::addThing); each("items", ::addItem); each("recipes", ::addRecipe); each("people", ::addPerson); each("wishes", ::addWish)
        f.done()
        return name
    }
    private fun each(list: String, read: (Fields, String) -> Unit) = f.list(list).forEachIndexed { i, v ->
        val m = v as? Map<*, *> ?: f.fail("\"$list\" must have { ... }")
        val e = Fields(m, "$list, ${m["id"] ?: "number ${i + 1}"}")
        val id = e.text("id"); if (!ID.matches(id)) e.fail("\"id\" must be small latin letters, digits and _")
        if (!ids.add("$list $id")) e.fail("there is another one with this id")
        read(e, "$addon:$id"); e.done()
    }
    private fun find(e: Fields, field: String, v: Any?, base: Int, names: List<String>): Int = when (v) {
        is Int -> if (v in 0 until base) v else e.fail("\"$field\": the original has numbers from 0 to ${base - 1}")
        is String -> names.indexOf(if (':' in v) v else "$addon:$v").let { if (it == -1) e.fail("\"$field\": there is no \"$v\"") else base + it }
        null -> e.fail("no \"$field\"")
        else -> e.fail("\"$field\" must be a number or an id")
    }
    private fun type(e: Fields, field: String, v: Any? = e.any(field)) = find(e, field, v, p.types.size - p.typeNames.size, p.typeNames)
    private fun item(e: Fields, field: String, v: Any? = e.any(field)) = find(e, field, v, p.items.size - p.itemNames.size, p.itemNames)
    private fun human(e: Fields, field: String, v: Any? = e.any(field)) = find(e, field, v, p.people.size - p.peopleNames.size, p.peopleNames)

    /** A text for every language, or one for all. A language that is not there takes the first one. */
    private fun text(e: Fields, field: String): Int {
        val v = e.any(field) ?: e.fail("no \"$field\"")
        val all = if (v is Map<*, *>) v else mapOf(languages[0] to v)
        for (k in all.keys) if (k !in languages) e.fail("\"$field\": languages are ${languages.joinToString()}, not $k")
        val first = all.values.firstOrNull()
        for ((n, l) in languages.withIndex()) {
            val t = (all[l] ?: first) as? String ?: e.fail("\"$field\" must be a text")
            if (t.isBlank()) e.fail("\"$field\" is empty")
            t.firstOrNull { c -> c != ' ' && c != '|' && written.any { !it.has(c) } }?.let { e.fail("\"$field\": the fonts of the game have no letter '$it'") }
            p.texts[n] += t
        }
        return p.firstText + p.texts[0].size - 1
    }

    // pictures

    private fun sheet(e: Fields, file: String) = sheets.getOrPut(file) {
        if (!FILE.matches(file)) e.fail("\"$file\" is not a name of a picture")
        val bytes = source.read(file) ?: e.fail("there is no $file")
        val s = try { readSheet("$addon:$file", bytes) } catch (x: RuntimeException) { e.fail("$file: ${x.message ?: "damaged"}; the picture must be a PNG with a palette, without interlacing") }
        if (s.width > 1024 || s.height > 1024) e.fail("$file is larger than 1024")
        p.sheets += s; p.sheets.size - 1
    }
    /**
     * An animation out of { file, x, y, w, h, zero, mirrored, top, ms } or out of a list of them. [zero] is the point of the rectangle that comes to the place of the thing,
     * without it the middle of the lower edge ([middle]: of the whole).
     */
    private fun picture(e: Fields, field: String, v: Any?, middle: Boolean): Int {
        val frames = v as? List<*> ?: listOf(v)
        if (frames.isEmpty()) e.fail("\"$field\" is empty")
        val durations = IntArray(frames.size); val starts = IntArray(frames.size); val commands = ArrayList<Short>()
        for ((n, one) in frames.withIndex()) {
            val q = Fields(one as? Map<*, *> ?: e.fail("\"$field\" must be { \"file\": ... }"), "${if (frames.size > 1) "frame ${n + 1} of " else ""}\"$field\"")
            try {
                val at = sheet(q, q.text("file")); val s = p.sheets[at]
                val x = q.number("x", 0 until s.width, 0); val y = q.number("y", 0 until s.height, 0)
                val w = q.number("w", 1..s.width - x, s.width - x); val h = q.number("h", 1..s.height - y, s.height - y)
                val zero = if (q.has("zero")) q.numbers("zero", 2..2, -1024..1024) else listOf(w / 2, if (middle) h / 2 else h)
                val mirrored = q.any("mirrored") == true
                durations[n] = q.number("ms", 1..30000, 150); starts[n] = commands.size
                p.sprites += Sprite(at, x, y, w, h)
                fun command(vararg c: Int) { for (k in 0 until Animation.STRIDE) commands += (c.getOrNull(k) ?: 0).toShort() }
                command(if (mirrored) SPRITE_MIRRORED else SPRITE, -zero[0], -zero[1], p.sprites.size - 1)
                // over things the game shows signs and sums at this point
                if (!middle) command(POINT, 0, -q.number("top", 0..1024, 32))
                q.done()
            } catch (x: AddonError) { e.fail(x.message!!) }
        }
        p.animations += Animation(durations, starts, commands.toShortArray())
        if (p.animations.size >= Animation.MIRRORED || p.sprites.size > Short.MAX_VALUE) e.fail("too many pictures")
        return p.animations.size - 1
    }
    /** One picture for all directions or a list of four, null where it cannot be seen. Returns the number of the state. */
    private fun state(e: Fields, v: Any?): Int {
        val m = v as? Map<*, *> ?: e.fail("\"states\" must have { \"all\": picture } or { \"directions\": [4 pictures] }")
        val q = Fields(m, "\"states\"")
        val four = if (q.has("all")) picture(e, "all", q.any("all"), false).let { n -> List(4) { n } }
            else q.list("directions").also { if (it.size != 4) e.fail("\"directions\" must have 4 pictures") }.map { if (it == null) ObjectType.NO_ANIMATION else picture(e, "directions", it, false) }
        try { q.done() } catch (x: AddonError) { e.fail(x.message!!) }
        p.pictures += four
        return p.base.types.states + p.pictures.size / 4 - 1
    }

    // tables

    /** A thing that behaves like one of the original and looks in its own way. */
    private fun addThing(e: Fields, id: String) {
        val like = p.types[type(e, "like")]
        if (like.price == -1 || !like.has(ObjectType.FURNITURE)) e.fail("\"like\" must be something that is sold in the catalogue")
        val states = e.list("states"); val none = like.single
        if (states.size != if (none) 0 else like.states.size) e.fail(if (none) "\"like\" has no states, so there must be a \"picture\"" else "\"states\" must have ${like.states.size} as in \"like\"")
        val one = if (none) picture(e, "picture", e.any("picture"), false) else ObjectType.NO_ANIMATION
        val shop = e.choice("shop", SHOPS, like.flags and ObjectType.ANY_SHOP)
        val price = e.number("price", 0..30000, like.price)
        val made = IntArray(states.size) { state(e, states[it]) }
        // of the sides that the original did not have, those for which every state has a picture
        val sides = if (none) 0 else (0..3).filter { d -> like.sides and (1 shl d) != 0 && made.all { p.pictures[(it - p.base.types.states) * 4 + d] != ObjectType.NO_ANIMATION } }.sumOf { 1 shl it }
        val flags = like.flags and (ObjectType.ANY_SHOP or ObjectType.VISITED or ((like.sides and sides.inv()) * ObjectType.FACES)).inv() or shop
        p.types += ObjectType(like.kind, text(e, "name"), flags, price, e.number("resale", 0..price, price / 2), like.width, like.depth, one, made, like.spots, like.uses, like.actions + actions(e, id, like), like.icon, sides)
        p.typeNames += id
    }
    /** The actions of a new thing, after those it has like the original one. Returns their numbers. */
    private fun actions(thing: Fields, of: String, like: ObjectType): IntArray {
        val seen = HashSet<String>()
        return thing.list("actions").mapIndexed { i, v ->
            val m = v as? Map<*, *> ?: thing.fail("\"actions\" must have { ... }")
            val e = Fields(m, "action ${m["id"] ?: "number ${i + 1}"} of $of")
            val id = e.text("id"); if (!ID.matches(id)) e.fail("\"id\" must be small latin letters, digits and _")
            if (!seen.add(id)) e.fail("there is another one with this id")
            var flags = if (like.has(ObjectType.BREAKS)) NOT_BROKEN else 0
            val state = e.choice("when", WHEN, 0)
            if (state != 0 && like.single) e.fail("\"when\": \"like\" cannot be switched on")
            flags = flags or state
            val needs = e.any("needs")?.let { n ->
                val q = Fields(n as? Map<*, *> ?: e.fail("\"needs\" must be { \"fun\": 30 }"), "needs of action $id of $of")
                NEEDS.indices.filter { q.has(NEEDS[it]) }.map { Change(it, q.number(NEEDS[it], -100..100) shl 16) }.also { q.done() }
            }.orEmpty()
            val skill = e.choice("skill", SKILLS, -1)
            val does = AddedAction(e.number("seconds", 1..60, 5) * 1000, needs, e.number("price", 0..30000, 0), e.number("earn", 0..1000, 0), skill, e.flag("fast"))
            p.actions += Action(text(e, "name"), Ui.EMPTY, flags, e.choice("pose", POSES, POSES.getValue("work")), emptyList(), intArrayOf(Walker.WALK, FACE, Deeds.ACT), does)
            e.done()
            p.actions.size - 1
        }.toIntArray()
    }
    private fun addItem(e: Fields, id: String) {
        val like = p.items[item(e, "like")]
        if (like.flags and NOT_FOOD != 0) e.fail("\"like\" must be food or a recipe")
        val district = e.choice("shop", ITEM_SHOPS, like.flags and ANY_ITEM_SHOP)
        val icon = when (val v = e.any("icon")) { null -> like.icon; is Int -> p.items[item(e, "icon", v)].icon; else -> picture(e, "icon", v, true) }
        val price = e.number("price", 0..30000, like.price)
        p.items += Item(text(e, "name"), icon, like.flags and ANY_ITEM_SHOP.inv() or district, price, e.number("resale", 0..price, minOf(like.resale, price)), e.number("limit", 1..99, like.limit))
        p.itemNames += id
    }
    private fun addRecipe(e: Fields, id: String) {
        val dish = item(e, "dish")
        if (!p.items[dish].has(Item.INGREDIENT)) e.fail("\"dish\" must be an item made like a recipe, as 60")
        if (p.recipes.any { it.dish == dish }) e.fail("there is a recipe for this dish")
        val needs = e.list("needs").map { item(e, "needs", it) }
        if (needs.size !in 1..4 || needs.toSet().size != needs.size) e.fail("\"needs\" must have from 1 to 4 different items")
        if (needs.any { p.items[it].has(Item.INGREDIENT) }) e.fail("\"needs\" cannot have dishes")
        p.recipes += Recipe(dish, e.number("food", 1..200), needs.toIntArray())
    }
    private fun addPerson(e: Fields, id: String) {
        val d = p.base.data; val wardrobe = p.base.wardrobe
        val l = Fields(e.any("look") as? Map<*, *> ?: e.fail("no \"look\""), "${addon}, look of $id")
        fun color(name: String, choice: Int) = l.number(name, wardrobe.choices[choice].indices)
        val look = Look()
        look[Look.SEX] = l.choice("sex", mapOf("male" to Look.MALE, "female" to Look.FEMALE))
        look[Look.SKIN] = color("skin", Wardrobe.SKIN); look[Look.HAIR] = l.number("hair", 0 until p.base.ui.graphics[if (look.male) 781 else 779].frames); look[Look.HAIR_COLOR] = color("hair_color", Wardrobe.HAIR)
        look[Look.HAIR_SHADE] = color("hair_shade", Wardrobe.HAIR_SHADE); look[Look.SHIRT] = color("shirt", Wardrobe.SHIRT); look[Look.SLEEVES] = color("sleeves", Wardrobe.SLEEVES)
        look[Look.TROUSERS] = color("trousers", Wardrobe.TROUSERS); look[Look.LEGS] = color("legs", Wardrobe.LEGS); look[Look.SHOES] = color("shoes", Wardrobe.SHOES)
        l.done()
        val traits = e.numbers("traits", 1..5, d.traits.indices)
        if (traits.any { d.traits[it].opposite in traits } || traits.toSet().size != traits.size) e.fail("\"traits\" exclude each other")
        val home = e.number("home", -1..10, -1); if (home == 0) e.fail("the house 0 is that of the player")
        var flags = 0
        for (t in e.list("likes")) flags = flags or (LIKES[t] ?: e.fail("\"likes\" may have ${LIKES.keys.joinToString()}"))
        val career = e.number("career", -1 until d.careers.size, -1)
        val position = e.number("position", 0..if (career == -1) 0 else d.careers[career].positions.size - 1, 0)
        if (home == -1 && flags == 0) e.fail("without \"home\" and \"likes\" nobody would ever meet this person")
        p.people += Person(text(e, "name"), e.number("town_color", 0..3, 0), look, home, flags, -1, career, position, traits.toIntArray(), IntArray(0))
        p.peopleNames += id
    }
    private fun addWish(e: Fields, id: String) {
        val deed = e.choice("when", DEEDS)
        val what = when (deed) {
            Deed.BUY_OBJECT -> type(e, "what"); Deed.BUY_ITEM, Deed.SELL_ITEM -> item(e, "what"); Deed.BEFRIEND -> human(e, "what").also { if (it == 0) e.fail("0 is the player") }
            Deed.COOK -> { val dish = item(e, "what"); p.recipes.indexOfFirst { it.dish == dish }.also { if (it == -1) e.fail("\"what\" is a dish that has no recipe") } }
        }
        p.wishes += Wish(text(e, "name"), 1, id, Goal(deed, what, e.number("pay", 0..10000, 0)))
    }
    private companion object {
        const val ANY_ITEM_SHOP = 0x3E000; /** seeds and the can, things for work and what is made with them, the car */ const val NOT_FOOD = 0x1A28
        val SHOPS = mapOf("home" to 0, "art" to 0x8000000, "fashion" to 0x10000000, "festival" to 0x20000000, "sport" to 0x40000000)
        val ITEM_SHOPS = mapOf("food" to 0x2000, "art" to 0x4000, "fashion" to 0x8000, "festival" to 0x10000, "sport" to 0x20000)
        val LIKES = mapOf<Any?, Int>("art" to 8, "fashion" to 16, "music" to 32, "sport" to 64)
        /** The step that turns a person to the thing; flags of actions: only while it is on, off, not broken. */
        const val FACE = 2; val WHEN = mapOf("always" to 0, "on" to 32, "off" to 64); const val NOT_BROKEN = 512
        /** In the order of the needs and skills of the game. */
        val NEEDS = listOf("hunger", "sleep", "toilet", "hygiene", "company", "fun")
        val SKILLS = mapOf("painting" to 0, "music" to 1, "fashion" to 2, "sport" to 3)
        /** Numbers of poses of the body. */
        val POSES = mapOf("work" to 4, "cheer" to 28, "dance" to 54, "kneel" to 38, "kick" to 21, "knock" to 43, "point" to 32)
        val DEEDS = mapOf("buy_object" to Deed.BUY_OBJECT, "buy_item" to Deed.BUY_ITEM, "sell_item" to Deed.SELL_ITEM, "cook" to Deed.COOK, "befriend" to Deed.BEFRIEND)
    }
}
