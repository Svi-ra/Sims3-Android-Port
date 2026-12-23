package port.sims3.importer

import port.sims3.core.*

/** The pages about the player, the guide of the town, the pictures to remember and what follows them, as a player gets to them. */
internal fun memories(content: Content, save: (String, Session) -> Unit): Boolean {
    var good = true
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} pages: $name"); good = good && ok }
    Player(content, 17).run {
        news = setOf("message") // the others are looked at here
        enter(); val play = session.play!!; val game = play.game; val texts = content.ui.texts
        fun full() { for (i in game.needs.indices) game.changeNeed(i, 100 shl 16) }
        fun free() { var i = 0; while (i++ < 300 && (play.shown != "" || play.hero.task.action !in 0..2)) { full(); messages(); if (play.shown == "Memory") { wait(2000); tap(Keys.OK, 200) } else if (play.shown !in listOf("", "message")) tap(Keys.BACK, 200) else wait(200) } }
        fun choose(line: Int, ms: Int = 300) { val at = play.lines.indexOf(line); check(at != -1) { "no line $line in ${play.lines}" }; repeat(at) { tap(Keys.DOWN, 50) }; tap(Keys.OK, ms) }
        /** Waits for a picture and lets the camera come. */
        fun picture(kind: Int): Boolean { var i = 0; while (i++ < 100 && play.picture != kind) { if (play.shown == "message") return false; wait(50) }; wait(3000); return play.picture == kind }

        // every page from the menu, back to its line, and round with the keys
        for (person in 1..4) game.relations[person] = maxOf(1, game.relations[person])
        game.carry(content.recipes[0].dish, 1); game.takeJob(1, 2)
        for (page in Pages.Page.entries.take(7)) {
            free(); tap(Keys.LEFT_SOFT, 200); choose(page.title); val opened = play.page; save("page${page.name.lowercase()}", session)
            tap(Keys.RIGHT, 100); val next = play.page; tap(Keys.LEFT, 100); val again = play.page; tap(Keys.BACK, 200); val menu = play.shown
            tap(Keys.OK, 200); val same = play.page
            check("$page: $opened, next $next, again $again, then $menu and $same", opened == page && next == Pages.Page.entries[(page.ordinal + 1) % 7] && again == page && menu == "menu" && same == page)
        }

        // from a recipe back to the same line of the bag
        free(); tap(Keys.LEFT_SOFT, 200); choose(800); tap(Keys.DOWN, 1000)
        val bag = session.frame.pixels.copyOf(); tap(Keys.OK, 1000); val recipe = play.page; tap(Keys.BACK, 1000)
        check("$recipe, then ${play.page} on the same line", recipe == Pages.Page.RECIPE && play.page == Pages.Page.BAG && bag contentEquals session.frame.pixels)

        // the wish that has come
        free(); var i = 0; while (play.shown != "WishCame" && i++ < 4000) { full(); if (play.shown == "message") messages(); if (play.shown !in listOf("", "WishCame")) tap(Keys.BACK, 200); wait(500) }
        val wish = game.wish; save("wishcame", session); val came = play.shown; tap(Keys.LEFT_SOFT, 200)
        check("a wish: $came, $wish kept in ${game.keptWishes.toList()}", came == "WishCame" && wish != -1 && wish in game.keptWishes)

        // pictures one after another, the pause, and that nothing is left behind
        free(); full(); game.goOn(); play.moment(Memory.KISS, 1, 624); play.moment(Memory.SKILL, 2, 855)
        val first = picture(Memory.KISS); val pause = game.pause > 0 || game.pause == 0 && first; save("memorykiss", session); tap(Keys.OK, 50)
        val second = picture(Memory.SKILL); save("memoryskill", session); tap(Keys.OK, 200)
        check("pictures $first, $second, then '${play.shown}'", first && second && pause && play.shown == "")
        play.married(2); val wedding = picture(Memory.WEDDING); save("memorywedding", session); tap(Keys.OK, 200); check("wedding $wedding", wedding && play.shown == "")

        // the top of a career: the work at home becomes the famous one, also on the map
        for (career in 0..3) {
            free(); full(); game.takeJob(career, content.data.careers[career].positions.size - 1)
            free(); full() // the news of the new work and its picture
            if (game.place != Game.Place.HOUSE || play.house != 0) { check("at home", false); break }
            val place = intArrayOf(37, 39, 38, 40)[career]
            val work = play.scene.objects.firstOrNull { it.type == place }
            if (work == null) { play.scene.put(place, play.hero.x, play.hero.y, 0, number = play.home.add(Furniture(place, 9, 9, 0))) }
            play.message(texts[496], 251, 4); wait(100); messages()
            val promoted = picture(Memory.PROMOTION); if (career == 0) save("memorypromotion", session); tap(Keys.OK, 50)
            val story = picture(Memory.WORK); if (career == 0) save("memorywork", session)
            // the text runs to its end, only then it can be closed with OK
            tap(Keys.OK, 50); val stays = play.picture == Memory.WORK
            if (career == 3) tap(Keys.BACK, 200) else { i = 0; while (play.picture == Memory.WORK && i++ < 300) tap(Keys.OK, 500) }
            val said = play.said; messages()
            val now = play.scene.objects.filter { !it.gone }.map { it.type }; val at = play.home.save().toList().chunked(5).map { it[1] }
            check("career $career: $promoted, $story, stays $stays, on the map ${Memory.TROPHIES[career] in now}, at home ${Memory.TROPHIES[career] in at}",
                promoted && story && stays && Memory.TROPHIES[career] in now && place !in now && Memory.TROPHIES[career] in at && place !in at && said == texts[if (career == 3) 1057 else 1058])
        }

        // all wishes: the window, the summary and the money; news come only when the pause after the last ones is over
        free(); game.goOn(); game.allReached = true; game.rewarded = false; wait(100); val told = play.shown; val money = game.money; messages()
        val summary = picture(Memory.SUMMARY); save("memorysummary", session); i = 0; while (play.picture == Memory.SUMMARY && i++ < 20) tap(Keys.OK, 200)
        check("reward: $told, $summary, $i pages, money ${game.money - money}", told == "message" && summary && i == 5 && game.money - money == 2000 && game.rewarded && !game.allReached)

        // a thing gathered
        free(); game.goOn(); play.gathered(5, 2); i = 0; while (play.shown != "Gathered" && i++ < 40) wait(50)
        val gathered = play.shown; save("gathered", session); tap(Keys.OK, 200); check("$gathered", gathered == "Gathered" && play.shown == "")

        // the guide of the town
        free(); full(); tap(Keys.LEFT_SOFT, 200); choose(50 + if (52 in play.lines) 2 else 0, 3500); free()
        for (t in intArrayOf(111, 112, 113)) game.visit(t)
        tap(Keys.LEFT_SOFT, 200); choose(802); val opened = play.shown; val places = HashSet<Int>()
        repeat(12) { play.guided?.let { places += it }; tap(Keys.RIGHT, 700) }; save("guide", session)
        val seen = play.shown; val target = play.guided; tap(Keys.LEFT_SOFT, 300); val asked = play.shown; tap(Keys.OK, 100)
        i = 0; while (game.place == Game.Place.TOWN && i++ < 300) { full(); wait(200); if (play.shown == "message") messages() }
        check("guide: $opened, then $seen over $places, at ${target} $asked, came to ${game.place} ${game.map}", opened == "guide" && seen == "guide" && places.containsAll(listOf(111, 112, 113)) && asked == "menu" && game.place != Game.Place.TOWN)

        // too much of a good thing
        free(); var nights = 0
        while (session.play === play && nights++ < 30 && play.picture != Memory.END) { full(); play.moment(Memory.NIGHT, 1, 626); picture(Memory.NIGHT); if (nights == 1) save("memorynight", session); tap(Keys.OK, 100); wait(200) }
        picture(Memory.END); save("memoryend", session); val died = play.died; tap(Keys.OK, 300)
        check("nights $nights, died $died, over ${play.over}", nights in 9..12 && died && session.play == null)
    }
    return good
}
