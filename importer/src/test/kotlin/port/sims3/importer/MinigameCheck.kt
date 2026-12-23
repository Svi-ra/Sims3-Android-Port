package port.sims3.importer

import port.sims3.core.*
import java.io.File

/** The minigames under the keys and touches that the original got, and what they change in the life of the player, see MinigameDump.java. */
internal fun compareMinigames(dir: File, g: Graphics, archive: Archive, texts: Texts, fonts: Array<Font>, places: Map<String, Place>, world: World, frame: Frame, listener: () -> ToldOfDeeds, print: (Game) -> String) = compare(dir, "minigames") { expected ->
    val streetTiles = readSheet("tileset_streetside", archive.read("tileset_streetside.png")); val wallTiles = readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png"))
    val data = readGameData(archive); val random = Random(0); texts.language = 0
    val formList = readForms(archive); val ui = Ui(g, fonts, texts); val forms = Forms(ui, formList)
    lateinit var game: Game; lateinit var scene: Scene; lateinit var desk: Desk; lateinit var play: Minigame; lateinit var told: ToldOfDeeds; lateinit var deeds: Deeds; lateinit var list: FurnitureList
    var friend: Walker? = null; var number = 0; var two = false; var steps = 0
    val shots = System.getenv("SHOTS").orEmpty().split(',').mapNotNull { it.toIntOrNull() }
    var broken = false; var lost = false // the rest of a game that went another way says nothing; a life that did, neither
    expected.map { line ->
        val p = line.substringBefore(" = ").split(' ')
        fun n(i: Int) = p[i].toInt()
        if (p[0] == "life") { lost = false; broken = false }
        if (p[0] == "step") steps++
        if (lost || broken) return@map line
        try {
            when (p[0]) {
                "life" -> {
                    told = listener(); random.restore(p[1].toLong()); game = Game(data, world.types, world.items, texts, random, told); game.playerName = "Zed"; game.character = n(2); game.begin()
                    list = FurnitureList(world.houses[0].furniture)
                }
                "place" -> {
                    random.restore(p[3].toLong())
                    val home = p[1] == "house0"
                    game.place = if (home) Game.Place.HOUSE else Game.Place.BUILDING; game.map = n(2)
                    val builder = SceneBuilder(g, world.types, world.styles, random); val keeper = KeptThings(game, 0, object : News {})
                    scene = if (home) builder.house(world.houses[0], streetTiles, wallTiles, list, keeper, true) { game.bought(it) } else builder.district(places.getValue(p[1]), keeper)
                    game.arrive()
                    deeds = Deeds(game, scene, 0, list, world.items, world.recipes, texts, random, told, told); deeds.company.ownWill = false // who waits for the end does not think
                }
                "person" -> { val who = scene.putPerson(n(1), data.people[n(1)].look, minOf(n(1), 1), n(2), n(3), n(4)); if (n(1) == 0) { deeds.enter(who); who.life = deeds } else friend = who.also { it.life = deeds } }
                "skill" -> game.skills[n(1)] = n(2)
                "carry" -> game.carry(n(1), n(2))
                "idea" -> game.inspired = p[1].toBoolean()
                "wishes" -> for (i in 0..3) game.keptWishes[i] = n(i + 1)
                "mood" -> game.moods[0] = n(1)
                "random" -> random.restore(p[1].toLong())
                "enter" -> {
                    ui.zones.clear(); told.lines.clear(); desk = Desk(ui, forms, game, world.types)
                    number = n(1); two = p[2].toBoolean(); game.pause(); if (two) friend!!.beBusy(4, 1000000)
                    play = Minigame.of(number, desk, game.level(deeds.skillOf(number)), random, told)
                    play.behind = { deeds.advanceBehind(it, if (two) friend else null) }
                    told.lesson(3 + number, intArrayOf(898, 914, 928, 935)[number], intArrayOf(899, 915, 929, 936)[number])
                    frame.noClip(); frame.pixels.fill(0xFF405060.toInt())
                    return@map "enter ${p[1]} ${p[2]} = ${random.state}".also { broken = it != line }
                }
                "step" -> {
                    val touch = if (p[4] == "-") "-" else { val t = if (p[4] == "press") desk.press(n(5), n(6)) {} else desk.release(); "${p[4]} ${p[5]} ${p[6]} ${t.held} ${t.once}" }
                    play.step(Keys(n(2), n(3)), n(1))
                    val start = "step ${p[1]} ${p[2]} ${p[3]} $touch = "
                    if (!play.closed) {
                        play.draw(frame) {}
                        if (steps in shots) java.awt.image.BufferedImage(240, 320, 1).let { it.setRGB(0, 0, 240, 320, frame.pixels, 0, 240); javax.imageio.ImageIO.write(it, "png", File(dir, "minigame$steps.core.png")) }
                        return@map "$start${play.left} ${frame.pixels.contentHashCode()} ${random.state}".also { broken = it != line }
                    }
                    val result = play.result!!; val with = if (two) friend else null
                    deeds.played(number, with, result)
                    val stays = result != Minigame.Result.LEFT
                    val b = StringBuilder("${start}closed [${told.lines.joinToString("") { "$it;" }}] ${game.gamesWon} ${game.gamesInRow} $stays,${if (stays) number else -1},${result == Minigame.Result.WON} ${if (deeds.playedHour) 60 else 0} ${random.state}")
                    b.append(if (with == null) " 0 0 0 0" else " ${with.activity} ${with.item} ${with.left} ${with.sign}")
                    b.append(" |${print(game)}")
                    // the original shows the bare \\0 where the core puts the name of the friend
                    var got = b.toString()
                    if (with != null) for (t in intArrayOf(977, 980)) got = got.replace(Texts.fill(texts[t], texts[data.people[with.id].name]), texts[t])
                    return@map got.also { lost = it != line }
                }
                else -> error(line)
            }
            line
        } catch (e: RuntimeException) { lost = true; "$line, but $e ${e.stackTrace.first { "port" in it.className }}" }
    }
}
