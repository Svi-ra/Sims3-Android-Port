package port.sims3.core

/** A screen described by data: pairs of an element and its value. Elements go one under another. */
class Form(val elements: IntArray)

/** Elements of a form. value of a text is a number of a phrase, see [Ui.phrase]. */
object Element {
    const val OUTLINE = 0; const val WINDOW = 1; const val WINDOW_PAGES = 2; const val WINDOW_ORNAMENT = 3; const val MESSAGE = 4
    const val BORDER = 5; const val PANEL = 6; const val BOX = 7
    /** The text does not take place: LINE after it does, so a left and a right text share a line. */
    const val LEFT = 9; const val RIGHT = 10; const val CENTER = 11; const val LEFT_BOLD = 12; const val RIGHT_BOLD = 13; const val CENTER_BOLD = 14
    const val LINE = 15
    /** The page of text; value is the least number of lines. PAGE_FILL takes the rest of the place. */
    const val PAGE = 16; const val PAGE_FILL = 17
    const val RULE = 18; const val FOOTER = 19; const val SWITCH = 20; const val TITLE = 21
    /** Empty place that shares the free height by its value. */
    const val STRETCH = 22
    const val PAD = 23; const val PAD_SIDES = 24; const val PAD_ENDS = 25; const val SPACE = 26
    /** Takes a share of the free height too. value tells what the list shows. */
    const val LIST = 27
    const val SCROLL_PAGE = 28; const val FORM = 29
    /** Stands at the right side and leaves the rest of the width to what follows. */
    const val ASIDE = 37
    /** From here on the game draws the element itself. */
    const val OWN = 30
}

class Box(var x: Int, var y: Int, var w: Int, var h: Int)

/** What the game puts into a form. */
interface FormContent {
    /** Inside of a list. */
    fun list(out: Frame, kind: Int, x: Int, y: Int, w: Int, h: Int, list: ListView) {}
    /** An element from [Element.OWN] on; returns its height. out is null when the form is only measured. */
    fun own(out: Frame?, element: Int, value: Int, box: Box): Int = 0
    companion object { val NONE = object : FormContent {} }
}

class Forms(private val ui: Ui, val forms: List<Form>) {
    val page = Page()
    val list = ListView()
    var content: FormContent = FormContent.NONE
    /** The list fills the window down to its lower edge. */
    var tallList = false
    /** The arrows of the scroll bar tell where the ends of the list are. */
    var exactScroll = true
    var switchArrows = true
    /** Where the innermost window or panel lies, for the content. */
    var windowY = 0; private set
    var windowHeight = 0; private set
    private var outerHeight = 0
    private val line get() = ui.lineHeight + 2
    private val textLine get() = ui.lineHeight + 1

    /** Fills the place from y to bottom, or stands in its middle when nothing in the form stretches. */
    fun draw(out: Frame, id: Int, y: Int = 0, bottom: Int = 295) = draw(out, forms[id], y, bottom)
    fun draw(out: Frame, form: Form, y: Int = 0, bottom: Int = 295) {
        val height = bottom - y
        val b = Box(0, y, 240, 0)
        lay(null, form, b)
        val own = b.h
        b.x = 0; b.w = 240
        if (weight(form) != 0) { b.y = y; b.h = height - own } else { b.y = y + (height - own shr 1); b.h = own }
        lay(out, form, b)
    }
    private fun weight(form: Form): Int { var w = 0; each(form) { e, v -> w += weight(e, v) }; return w }
    private fun weight(element: Int, value: Int) = when (element) { Element.STRETCH -> value; Element.LIST -> 1; Element.FORM -> weight(forms[value]); else -> 0 }
    private inline fun each(form: Form, body: (Int, Int) -> Unit) { for (i in form.elements.indices step 2) body(form.elements[i], form.elements[i + 1]) }

    /** On entry the height of the box is the free one, on return the taken one. */
    private fun lay(out: Frame?, form: Form, b: Box) {
        val x = b.x; val y = b.y; val w = b.w; val free = b.h
        var own = 0
        each(form) { e, v -> element(null, e, v, b); own += b.h }
        if (out == null) { b.h = own; return }
        val shares = weight(form); val whole = if (shares > 0) free + own else free
        b.x = x; b.y = y; b.w = w
        var used = 0
        each(form) { e, v ->
            val share = weight(e, v)
            b.h = if (share != 0) free * share / shares else whole - used
            element(out, e, v, b)
            used += b.h
        }
        b.h = free + own
    }

    private fun element(out: Frame?, element: Int, value: Int, b: Box) {
        var x = b.x; var y = b.y; var w = b.w; val h = b.h
        var taken = 0
        fun pad(by: Int, top: Int) { x += by; w -= by shl 1; y += top }
        when (element) {
            Element.OUTLINE -> if (out != null) { out.color(ui.graphics.colors[0]); out.drawRect(x, y, w, h) }
            Element.WINDOW, Element.WINDOW_PAGES, Element.WINDOW_ORNAMENT, Element.MESSAGE -> {
                if (element == Element.MESSAGE) { w = 216; x = 240 - w shr 1 }
                if (out != null) { outerHeight = h; ui.window(out, x, y, w, h, ui.phrase(value), element) }
                pad(4, 21); taken = 25
                if (out != null) if (element == Element.WINDOW_ORNAMENT) { windowY = 0; windowHeight = ui.graphics.area(754, 0)[3] } else { windowY = y; windowHeight = h }
            }
            Element.BORDER -> if (out != null) {
                out.noClip()
                ui.fill(out, 48, x, y, w, 6); ui.fill(out, 48, x, y + h - 6, w, 6); ui.fill(out, 48, x, y + 6, 6, h - 12); ui.fill(out, 48, x + w - 6, y + 6, 6, h - 12)
            }
            Element.PANEL -> { if (out != null) { windowY = y; windowHeight = h; ui.panel(out, x, y, w, h) }; pad(8, 8); taken = 16 }
            Element.BOX -> { if (out != null) ui.box(out, x, y, w, h); pad(4, 4); taken = 8 }
            in Element.LEFT..Element.CENTER_BOLD -> if (out != null) {
                val bold = element >= Element.LEFT_BOLD
                val right = element == Element.RIGHT || element == Element.RIGHT_BOLD; val center = element == Element.CENTER || element == Element.CENTER_BOLD
                ui.text(out, ui.phrase(value), if (bold) Ui.BOLD else Ui.PLAIN, if (right) x + w else if (center) x + (w shr 1) else x, if (bold) y - 2 else y + 1,
                    if (right) Align.RIGHT else if (center) Align.CENTER else 0)
            }
            Element.LINE -> { taken = line; y += taken }
            Element.PAGE, Element.PAGE_FILL -> {
                // a page of 18 lines is the one that scrolls, as in the original
                taken = maxOf(value, page.size) * textLine - if (page.size == LONG) 30 else 0
                if (out != null) {
                    if (element == Element.PAGE_FILL) taken = h
                    if (page.size == LONG) scrollPage(out, b, 35)
                    else {
                        val top = y + (taken shr 1) - (ui.font.lineHeight * page.size shr 1)
                        ui.use(Ui.PLAIN).drawLines(out, page.text, page.lines, x + (w shr 1), top, Align.CENTER, gap = 1)
                    }
                }
                y += taken
            }
            Element.SCROLL_PAGE -> {
                taken = if (out == null) pageHeight() else h
                if (out != null) scrollPage(out, b, 0)
                y += taken
            }
            Element.FOOTER -> {
                val rest = 292 - (y + 3)
                taken = h
                if (out != null) { ui.fill(out, 48, 0, y, 240, 3); ui.fill(out, 47, 0, y + 3, 240, rest); taken = h - rest }
                y += 3; x = 0; w = 240
            }
            Element.SWITCH -> if (out != null) {
                val tall = line + 2
                ui.fill(out, 48, 0, y - 1, 240, 1); ui.fill(out, 48, 0, y + tall - 2, 240, 1); ui.fill(out, 1, 0, y, 240, tall - 2)
                val middle = y - 1 + (tall shr 1) - 1
                if (switchArrows) { ui.graphics.draw(out, 748, 0, x + w - 22, middle); ui.graphics.draw(out, 747, 0, x + w + 3, middle) }
            }
            Element.TITLE -> {
                taken = line + 8
                if (out != null) {
                    val wide = (w shl 2) / 5; val left = x + (w - wide shr 1)
                    ui.panel(out, left, y, wide, taken)
                    ui.text(out, ui.phrase(value), Ui.BOLD, left + (wide shr 1), y + (taken shr 1) + 2, Align.CENTER or Align.MIDDLE)
                }
                y += taken
            }
            Element.RULE -> { taken = 1; if (out != null) ui.fill(out, value, x + 1, y, w - 3, 1); y++ }
            Element.STRETCH -> if (out != null) { taken = h; y += h }
            Element.PAD -> { pad(value, value); taken = value shl 1 }
            Element.PAD_SIDES -> pad(value, 0)
            Element.PAD_ENDS -> { y += value; taken = value shl 1 }
            Element.SPACE -> { y += value; taken = value }
            Element.LIST -> if (out != null) { list(out, value, x, y, w, h); taken = h; y += h }
            Element.FORM -> { lay(out, forms[value], b); taken = b.h; y += taken }
            // takes all the height but does not move what follows down; when measured it counts as high as the element before it, as in the original
            Element.ASIDE -> { content.own(out, element, value, b); w = b.w; taken = h }
            else -> if (element in Element.OWN..38) { taken = content.own(out, element, value, b); y += taken }
        }
        b.x = x; b.y = y; b.w = w; b.h = taken
    }

    private fun pageHeight() = textLine * maxOf(5, minOf(page.size, Page.lines(ui))) + 16
    private fun scrollPage(out: Frame, b: Box, more: Int) {
        val fits = Page.lines(ui); val h = pageHeight(); val w = b.w - ui.scrollBarWidth
        ui.panel(out, b.x, b.y, w, h + more)
        ui.use(Ui.PLAIN).drawLines(out, page.text, page.lines, b.x + 8, b.y + 8 + if (more != 0) 5 else 0, 0, page.top, minOf(page.size - page.top, fits), 1)
        ui.scrollBar(out, b.x + w, b.y, h + more, page.top, fits, page.size, framed = true, exact = true)
    }
    private fun list(out: Frame, kind: Int, x: Int, y: Int, w: Int, given: Int) {
        val wide = w - ui.scrollBarWidth
        var h = given; var row = list.row
        if (tallList) { row = (ui.lineHeight shl 2) + (ui.lineHeight shr 1); h = outerHeight - windowY - (ui.lineHeight + 2 shl 1) - 3 }
        ui.panel(out, x, y, wide, h)
        list.visible = (h - 3) / row
        list.keepSelected()
        ui.scrollBar(out, x + wide, y, h, list.first, list.visible, list.count, framed = true, exact = exactScroll)
        out.inside(x + 2, y + 2, wide - 3, h - 3) { content.list(out, kind, x + 2, y + 2, wide - 3, h - 3, list) }
    }
    /** The ground of a line; the ends of the list have round corners. */
    fun highlight(out: Frame, x: Int, top: Int, w: Int, row: Int, bottom: Int, color: Int, first: Boolean) {
        val tall = if (!first && top + row >= bottom) bottom - top else row
        when {
            first -> { ui.fill(out, color, x + 1, top, w - 2, 1); ui.fill(out, color, x, top + 1, w, tall - 1) }
            top + row >= bottom -> { ui.fill(out, color, x, top + 1, w, tall - 2); ui.fill(out, color, x + 1, top + tall - 1, w - 2, 1) }
            else -> ui.fill(out, color, x, top + 1, w, tall - 1)
        }
    }
    /** Lines of 32 pixels; chosen(i) is the one in use, the selected one is under the cursor. */
    fun rows(out: Frame, x: Int, y: Int, w: Int, h: Int, text: (Int) -> CharSequence?, chosen: (Int) -> Boolean) {
        var top = y; val bottom = y + h
        for (i in list.first until list.count) {
            if (top >= bottom) break
            val color = if (i == list.selected) SELECTED else if (chosen(i)) 46 else -1
            if (color != -1) highlight(out, x, top, w, ROW, bottom, color, i == list.first)
            ui.text(out, text(i), if (chosen(i)) Ui.BOLD else Ui.PLAIN, x + (w shr 1), top + 17, Align.CENTER or Align.MIDDLE)
            ui.zones[Zones.ROWS + i, x, top, w] = ROW
            top += ROW
            ui.fill(out, 46, x, top, w, 1)
        }
    }
    companion object { const val LONG = 18; const val ROW = 32; const val SELECTED = 53 }
}
