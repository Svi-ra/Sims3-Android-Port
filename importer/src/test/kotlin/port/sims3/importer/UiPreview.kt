package port.sims3.importer

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import port.sims3.core.*

/** Draws samples of menus and forms with the new core. args: directory with the resources of the original, directory for the pictures. */
fun main(args: Array<String>) {
    val archive = Archive { File(args[0], it).readBytes() }
    val texts = readTexts { File(args[0], it).readBytes() }.apply { language = 1 }
    val ui = Ui(readGraphics(archive), readFonts(archive), texts); val forms = Forms(ui, readForms(archive))
    val out = File(args[1]).apply { mkdirs() }
    fun save(name: String, down: Int, up: Int, draw: (Frame) -> Unit) {
        val f = Frame(240, 320); ui.fill(f, 48, 0, 0, 240, 320)
        draw(f)
        SoftKeys().apply { show(down, up); advance(400, false) }.draw(ui, f)
        ImageIO.write(BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, 240, 320, f.pixels, 0, 240) }, "png", File(out, "$name.png"))
    }
    val options = Menu(622, intArrayOf(847, 938, 937, 142, 780)).apply { switches += mapOf(847 to true, 938 to true, 937 to false, 142 to true, 780 to false); selected = 1 }
    save("ui_options", 624, 1) { options.draw(ui, it, Menu.FRAMED, 202) }
    ui.slots[0] = 625; forms.page.set(ui, texts[349] + "|" + texts[777], 172)
    save("ui_message", 624, -1) { forms.draw(it, 1) }
    listOf(805, 363, 634, 366, 367, 368, 145).forEachIndexed { i, id -> ui.slots[i + 1] = id }
    save("ui_goal", 624, 1) { forms.draw(it, 7) }
    val editor = Editor(ui, readWardrobe(archive), Random(5))
    println((205..217).associateWith { texts[it] })
    fun press(key: Int) { editor.keys(Keys(key, 0)); editor.advance(1000); editor.advance(1000) }
    save("ui_editor1", 624, 1) { press(Keys.LEFT); editor.draw(it) }
    save("ui_editor2", 624, 1) { press(Keys.RIGHT); repeat(6) { press(Keys.DOWN) }; editor.draw(it) }
    // the longest job and a lot of money
    val data = readGameData(archive); val wardrobe = readWardrobe(archive)
    for (l in 0..1) {
        texts.language = l
        val room = data.characters.maxOf { ui.width(texts[it.name], Ui.PLAIN) }
        println("${texts.languages[l]}: dream $room + money ${ui.width(texts.money(9999999), Ui.PLAIN)} of 159")
        val slot = Slot().apply { used = true; name = "ZOE"; character = data.characters.indices.maxBy { ui.width(texts[data.characters[it].name], Ui.PLAIN) }; career = data.careers.indices.maxBy { ui.width(texts[data.careers[it].name], Ui.PLAIN) }; money = 9999999; traits.indices.forEach { traits[it] = it } }
        val menu = MainMenu(ui, forms, data, wardrobe, Random(1), listOf(slot, Slot(), Slot()), Settings().apply { language = l }, "1")
        menu.open(MainMenu.GAMES); menu.loaded()
        val f = Frame(240, 320)
        repeat(8) { menu.step(Keys(0, 0), 100); menu.draw(f) }
        ImageIO.write(BufferedImage(240, 320, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, 240, 320, f.pixels, 0, 240) }, "png", File(out, "ui_games$l.png"))
    }
}
