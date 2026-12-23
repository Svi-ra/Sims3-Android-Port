package port.sims3.importer

import port.sims3.core.*

/** Everything the game needs. [open] gives the bytes of a file of the original by its name. */
fun readContent(open: (String) -> ByteArray): Content {
    val archive = Archive(open); val texts = readTexts(open)
    val ui = Ui(readGraphics(archive), readFonts(archive), texts); val world = readWorld(archive); val places = readPlaces(archive)
    return Content(ui, Forms(ui, readForms(archive)), readGameData(archive), readWardrobe(archive), world.types, world.styles, world.items, world.recipes, world.houses,
        places.associateBy { it.name }, places.first { it.name == "streetside" }.ground.tileset, readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png")), Sounds.NAMES.map { archive.read(it) })
}
