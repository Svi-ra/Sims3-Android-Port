package port.sims3.importer

import port.sims3.core.*

/** Floors, wallpapers, roofs, doors and windows: finish.tsv tells about the pictures, that go in rows of eight. */
fun readSurfaces(languages: List<String>, open: (String) -> ByteArray?): Surfaces {
    val rows = (open("finish.tsv") ?: return Surfaces.NONE).toString(Charsets.UTF_8).lines().filter { it.isNotBlank() }.map { it.split('\t') }
    fun of(kind: String, w: Int, tall: Int): List<Surface> {
        val mine = rows.filter { it[0] == kind }; if (mine.isEmpty()) return emptyList()
        val s = readSheet(kind, open("${kind}s.png") ?: return emptyList()); val h = if (tall > 0) tall else s.height / ((mine.size + 7) / 8)
        require(s.width >= w * 8 && s.height >= h * ((mine.size + 7) / 8)) { "$kind: the picture is too small" }
        return mine.mapIndexed { i, r -> Surface(r[1].toInt(), r[2].toInt(), languages.map { (if (it == "pl") r[5] else r[4]).uppercase().replace('Ё', 'Е') /* the fonts have no small letters */ }, w, h, IntArray(w * h) { s.color(i % 8 * w + it % w, i / 8 * h + it / w) }) }
    }
    return Surfaces(of("floor", Surfaces.FLOOR_WIDTH, Surfaces.FLOOR_HEIGHT), of("wall", Surfaces.WALL_WIDTH, 0), of("roof", Surfaces.ROOF_SIZE, Surfaces.ROOF_SIZE), of("door", Surfaces.FIT_WIDTH * 3, Surfaces.FIT_HEIGHT), of("window", Surfaces.FIT_WIDTH, Surfaces.FIT_HEIGHT))
}

/** Everything the game needs. [open] gives the bytes of a file of the original by its name. */
fun readContent(/** files of tools/finish.py; the game goes without them */ finish: (String) -> ByteArray? = { null }, open: (String) -> ByteArray): Content {
    val archive = Archive(open); val texts = readTexts(open)
    val world = readWorld(archive); val (graphics, types) = readSides(readGraphics(archive), world.types, finish)
    val ui = Ui(graphics, readFonts(archive), texts); val places = readPlaces(archive)
    return Content(ui, Forms(ui, readForms(archive)), readGameData(archive), readWardrobe(archive), types, world.styles, world.items, world.recipes, world.houses,
        places.associateBy { it.name }, places.first { it.name == "streetside" }.ground.tileset, readSheet("tileset_wall_styles", archive.read("tileset_wall_styles.png")), Sounds.NAMES.map { archive.read(it) }, surfaces = readSurfaces(texts.languages, finish))
}
