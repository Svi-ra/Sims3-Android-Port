package port.sims3.importer

import port.sims3.core.*

/** Furniture from its four sides: pictures, places people use it from, walls behind it, and people in it. */
internal fun sides(content: Content, save: (String, Session) -> Unit): Boolean {
    var good = true
    fun check(name: String, ok: Boolean) { println("${if (ok) "PASS" else "FAIL"} sides: $name"); good = good && ok }
    val types = content.types; val g = content.ui.graphics
    if (types.types.none { it.sides != 0 }) { println("     sides: no art/finish/sides.tsv, run tools/sides.py"); return true }
    fun there(a: Int) = a and Animation.MIRRORED.inv() != ObjectType.NO_ANIMATION
    fun size(of: ObjectType, d: Int) = if (d and 1 == 1) of.depth to of.width else of.width to of.depth
    val furniture = types.types.indices.filter { types[it].has(ObjectType.FURNITURE) && types[it].price != -1 || it in 33..36 }
    // those that look the same from everywhere keep their one side
    val round = setOf(59, 63, 69, 71, 77, 91, 93, 96, 97)
    check("four sides for ${furniture.count { t -> (0..3).all { types[t].has(ObjectType.FACES shl it) } }} of ${furniture.size} things, the others are round: ${furniture.filter { t -> !(0..3).all { types[t].has(ObjectType.FACES shl it) } }}",
        furniture.all { t -> t in round || (0..3).all { types[t].has(ObjectType.FACES shl it) } })
    val holes = furniture.flatMap { t -> val of = types[t]; (0..3).filter { of.has(ObjectType.FACES shl it) }.flatMap { d -> of.states.toList().filter { it != of.cover || !of.has(ObjectType.COVER) }.filter { !there(types.picture(it, d)) }.map { "$t $d" } } }
    check("a picture for every state from every side $holes", holes.isEmpty())
    val uneven = furniture.filter { types[it].sides != 0 }.filter { t -> types[t].states.any { s -> (0..3).map { types.picture(s, it) }.filter(::there).map { g[it].durations.sum() }.distinct().size > 1 } }
    check("they last equally long $uneven", uneven.isEmpty())
    // the new side is the old one turned round the middle: spots are at the same distance from the middle
    val wrong = furniture.filter { types[it].sides != 0 }.filter { t -> val of = types[t]
        (0..3).filter { of.sides and (1 shl it) != 0 && of.sides and (1 shl (it xor 2)) == 0 }.any { d -> val (w, h) = size(of, d)
            (0 until of.spotCount).any { s -> of.spotX(s, d) + of.spotX(s, d xor 2) != 1 - maxOf(w, 1) || of.spotY(s, d) + of.spotY(s, d xor 2) != 1 - maxOf(h, 1) } } }
    check("spots are on the opposite side $wrong", wrong.isEmpty())

    // an empty room of a new house: every thing at every wall
    fun scene() = SceneBuilder(g, types, content.styles, Random(1), content.surfaces).let { b -> val list = FurnitureList(emptyList()); val plan = SmallHouse.of(content.houses[0]); val s = b.house(plan, content.streetTiles, content.wallTiles, FurnitureList(plan.furniture), home = true) { if (it in setOf(17, 21, 25, 29)) -1 else it }
        for (o in s.objects.toList()) if (o.has(ObjectType.FURNITURE) || o.has(ObjectType.PLACEMARK)) o.remove(); s to list }
    val (scene, list) = scene(); val f = Furnishing(scene, list); val shape = scene.view!!.shape
    val cells = shape.kind.indices.filter { shape.kind[it] == HouseShape.ROOM }
    val nowhere = ArrayList<String>(); val loose = ArrayList<String>()
    for (t in furniture) { val of = types[t]; if (of.has(ObjectType.SMALL)) continue
        val can = IntArray(4) { d -> cells.count { f.directions(t, HouseShape.x(it), HouseShape.y(it)) and (1 shl d) != 0 } }
        for (d in 0..3) if (of.has(ObjectType.FACES shl d) && can[d] == 0) nowhere += "$t $d"
        if (of.has(ObjectType.AT_WALL)) for (i in cells) for (d in 0..3) if (f.directions(t, HouseShape.x(i), HouseShape.y(i)) and (1 shl d) != 0) {
            val x = HouseShape.x(i); val y = HouseShape.y(i); val (w, h) = size(of, d)
            val behind = when (d) { 0 -> (0 until h).map { x - w to y - it }; 1 -> (0 until w).map { x - it to y - h }; 2 -> (0 until h).map { x + 1 to y - it }; else -> (0 until w).map { x - it to y + 1 } }
            if (!behind.all { (a, b) -> scene.grid[a, b] and Grid.SOLID != 0 }) loose += "$t $d"
        } }
    check("there is a place for every side $nowhere", nowhere.isEmpty()); check("a wall is behind them ${loose.distinct()}", loose.isEmpty())

    // people come, sit, lie and leave again, and are seen all the time
    val steps = mapOf(3 to intArrayOf(1, 3, 34, 29), 4 to intArrayOf(1, 3, 34, 29), 8 to intArrayOf(1, 3, 35, 29), 20 to intArrayOf(1, 3, 33, 29), 6 to intArrayOf(1, 2, 32, 29))
    val bad = ArrayList<String>(); var used = 0
    for (t in furniture) { val task = steps[types[t].kind] ?: continue
        for (d in 0..3) for (figure in 0..1) {
            val (s, l) = scene(); val at = cells.firstOrNull { Furnishing(s, l).directions(t, HouseShape.x(it), HouseShape.y(it)) and (1 shl d) != 0 && (0 until types[t].spotCount).all { n -> s.grid.free(HouseShape.x(it) + types[t].spotX(n, d), HouseShape.y(it) + types[t].spotY(n, d)) } } ?: cells.first { Furnishing(s, l).directions(t, HouseShape.x(it), HouseShape.y(it)) and (1 shl d) != 0 }
            val o = s.putInCell(t, HouseShape.x(at), HouseShape.y(at), d)!!
            // from two steps away
            val free = (0 until types[t].spotCount).flatMap { n -> val x = Grid.cell(o.spotX(n)); val y = Grid.cell(o.spotY(n)); if (!s.grid.free(x, y)) emptyList() else listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).map { (i, j) -> HouseShape.at(x + i, y + j) } }.first { it in cells && s.grid.free(HouseShape.x(it), HouseShape.y(it)) }
            val who = s.putPerson(1, content.data.people.first { it.look.male == (figure == 0) }.look, figure, Grid.middle(HouseShape.x(free)), Grid.middle(HouseShape.y(free)), 0)
            val dressed = Figure(g, content.wardrobe); dressed.dress(who.look); who.sheets = dressed.sheets
            who.begin(Task(149, task, 0, o)); var n = 0; var goals = 0; var least = Int.MAX_VALUE
            while (who.task.action == 149 && n++ < 600) { s.advance(50)
                if (n % 5 == 0) { val part = Frame(160, 160); for (q in listOf(o, who).sortedBy { s.order.indexOf(it) }) q.draw(part, q.screenX - o.screenX + 80, q.screenY - o.screenY + 110)
                    val bare = Frame(160, 160); o.dismiss(who); o.draw(bare, 80, 110); if (who.seat === o) o.receive(who)
                    if (who.step != 1) least = minOf(least, part.pixels.indices.count { part.pixels[it] != bare.pixels[it] }) }
                if (who.posture != Walker.STANDING) goals = goals or 1 }
            used++
            if (goals == 0 || n >= 600 || who.posture != Walker.STANDING || least < 60) bad += "$t side $d figure $figure: used $goals, $n steps, posture ${who.posture}, $least points"
        } }
    check("$used times somebody used it $bad", bad.isEmpty())

    // in the game: a sofa is bought, turned four times and the life is read again
    val rich = Player(content, 41).run { enter(); messages(); session.store().replace(Regex("(?m)^money=.*"), "money=50000") }
    Player(content, 41, rich).run {
        enter(); messages(); wait(1000); messages()
        val play = session.play!!; val house = play.scene; val put = Furnishing(house, play.furniture); val seen = HashSet<Int>(); session.settings.view = HouseView.WALLS
        val o = house.objects.first { it.type == 67 || it.of.kind == 4 }
        repeat(4) { seen += o.direction; val before = o.direction; if (put.canTurn(o)) put.turn(o); if (o.direction != before) { wait(300); save("sides_bed${o.direction}", session) } }
        val now = house.objects.filter { it.number >= 0 }.map { listOf(it.type, it.x, it.y, it.direction) }
        val again = Player(content, 41, session.store()).run { enter(); messages(); session.play!!.scene.objects.filter { it.number >= 0 }.map { listOf(it.type, it.x, it.y, it.direction) } }
        check("the bed of the small house was turned to ${seen.sorted()}, the same after reading", now.toSet() == again.toSet())
    }
    return good
}
