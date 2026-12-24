package port.sims3.importer
import java.io.File
import port.sims3.core.*
fun main(args: Array<String>) {
    val content = readContent(::finishFile) { File(args[0], it).readBytes() }; val plan = content.houses[0]
    for (r in plan.rooms) println("room ${r.x},${r.y} ${r.w}x${r.h} floor ${r.floor} wall ${r.wall}")
    for (d in plan.doorways) println("doorway ${d.x},${d.y} ${d.length}")
    val marks = HashMap<Int, Int>()
    for ((i, f) in plan.furniture.withIndex()) { val t = content.types[f.type]
        if (f.type in 10..15) { marks.merge(f.type, 1, Int::plus); continue }
        println("$i type ${f.type} '${if (t.nameText > 0) content.ui.texts[t.nameText] else ""}' ${f.x},${f.y} d${f.direction} size ${t.width}x${t.depth} kind ${t.kind} flags ${Integer.toHexString(t.flags)} spots ${t.spots.toList()} price ${t.price}") }
    println(marks); for (k in 10..46) content.types[k].let { println("T$k ${it.width}x${it.depth} kind ${it.kind} ${Integer.toHexString(it.flags)} spots ${it.spots.toList()}") }
}
