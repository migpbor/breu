package dev.migpbor.breu.architecture

/**
 * The string literals in [code] that may be language, so they belong in strings.xml. Only code that uses Compose is
 * read. Any literal with a letter counts, wherever it goes, because text also reaches the screen through variables and
 * Breu's own composables. The exceptions are literals whose name or function says that they are not language.
 */
internal fun hardCodedText(code: String): List<String> =
    if ("androidx.compose" in code) TextScanner(code).scan() else emptyList()

/** Ids and keys (`id`, `pageId`, `PAGE_ID`, `key`, `SETTINGS_KEY`), test tags and font features. */
private val NAMES_WITHOUT_LANGUAGE = Regex("""id|key|\w+(Id|Key|_ID|_KEY)|testTag|fontFeatureSettings""")

/** Test tags, code for machines, annotations, and messages for developers. */
private val CALLS_WITHOUT_LANGUAGE =
    Regex("""@.*|(.*\.)?(testTag|Regex|FontVariation\.Setting|Log\.(v|d|i|w|e|wtf)|\w*(Exception|Error))""")

/** Their message comes in a lambda. */
private val CHECKS = setOf("require", "requireNotNull", "check", "checkNotNull")

/** `name =`, also with a type or a getter in between. */
private val ASSIGNED_NAME = Regex("""(?:^|\s)(\w+)\s*(?::[^:=()]*)?$""")
private val CALLED_NAME = Regex("""@?[\w.:]+$""")

/** Reads Kotlin just well enough to know, for each literal, the calls and the assignments around it. */
private class TextScanner(private val code: String) {
    /** An open bracket. [name] is what the code being read is assigned to, as an argument or as a variable. */
    private class Block(val opening: Char, val call: String) {
        var start = 0
        var name = ""
    }

    private val found = mutableListOf<String>()
    private val blocks = ArrayDeque(listOf(Block('{', call = "")))
    private var position = 0

    /** The call that the last `)` closed, which owns a lambda right after it. */
    private var closedCall = ""

    fun scan(): List<String> {
        readCode()
        return found
    }

    /** Stops at the end of the code, or after the bracket that closes the block it started in. */
    private fun readCode() {
        val depth = blocks.size
        while (position < code.length && blocks.size >= depth) {
            when {
                code.startsWith("//", position) -> skipPast("\n", keepEnd = true)

                code.startsWith("/*", position) -> skipPast("*/")

                code[position] == '"' -> readLiteral()

                code[position] == '\'' -> skipCharacter()

                else -> {
                    readSymbol(code[position])
                    position++
                }
            }
        }
    }

    private fun readSymbol(symbol: Char) {
        val block = blocks.last()
        when (symbol) {
            '(', '[', '{' -> open(symbol)

            ')', ']', '}' -> if (blocks.size > 1) {
                closedCall = if (symbol == ')') block.call else ""
                blocks.removeLast()
            }

            ',', ';' -> startStatement(block)

            // Brackets hold one expression over many lines, and so does an assignment that has not got its value yet.
            '\n' -> if (block.opening == '{' && !code.endsWithOperator(position)) startStatement(block)

            '=' -> if (isAssignment()) {
                val before = code.substring(block.start, position).removeSuffix("get() ").trimEnd()
                block.name = ASSIGNED_NAME.find(before)?.groupValues?.get(1).orEmpty()
            }
        }
    }

    private fun open(symbol: Char) {
        val before = code.substring(blocks.last().start, position)
        val call = when (symbol) {
            '(' -> CALLED_NAME.find(before)?.value.orEmpty()
            '{' -> closedCall.takeIf { it in CHECKS && before.trimEnd().endsWith(')') }.orEmpty()
            else -> ""
        }
        blocks.addLast(Block(symbol, call).apply { start = position + 1 })
    }

    private fun startStatement(block: Block) {
        block.start = position + 1
        block.name = ""
    }

    private fun isAssignment(): Boolean =
        code.getOrNull(position + 1) != '=' && code.getOrNull(position - 1) !in "=!<>+-*/%".toList()

    private fun readLiteral() {
        val quotes = if (code.startsWith(RAW_QUOTES, position)) RAW_QUOTES else "\""
        val start = position
        val index = found.size
        var hasLetter = false
        position += quotes.length
        while (position < code.length && !code.startsWith(quotes, position)) {
            val template = TEMPLATE_NAME.matchAt(code, position)
            when {
                quotes != RAW_QUOTES && code[position] == '\\' -> hasLetter = readEscape() || hasLetter

                template != null -> position += template.value.length

                code.startsWith("\${", position) -> {
                    blocks.addLast(Block('{', call = "").apply { this.start = position + 2 })
                    position += 2
                    readCode()
                }

                else -> hasLetter = code[position++].isLetter() || hasLetter
            }
        }
        position = minOf(position + quotes.length, code.length)
        // A raw string can end in more quotes than it needs.
        while (quotes == RAW_QUOTES && code.getOrNull(position) == '"') position++
        // Before the literals inside its templates.
        if (hasLetter && !isMarkedAsNotLanguage()) found.add(index, code.substring(start, position))
    }

    /** Whether the escape is a letter: `\u00c1` is, `\n` is not. */
    private fun readEscape(): Boolean {
        val unicode = UNICODE_ESCAPE.matchAt(code, position)
        position += unicode?.value?.length ?: 2
        return unicode != null && unicode.groupValues[1].toInt(radix = 16).toChar().isLetter()
    }

    private fun isMarkedAsNotLanguage(): Boolean = blocks.any {
        it.call in CHECKS ||
            CALLS_WITHOUT_LANGUAGE.matches(it.call) ||
            NAMES_WITHOUT_LANGUAGE.matches(it.name)
    }

    private fun skipCharacter() {
        position += if (code.getOrNull(position + 1) == '\\') 3 else 2
        skipPast("'")
    }

    private fun skipPast(end: String, keepEnd: Boolean = false) {
        val index = code.indexOf(end, position)
        position = if (index < 0) code.length else index + if (keepEnd) 0 else end.length
    }

    private companion object {
        const val RAW_QUOTES = "\"\"\""
        val TEMPLATE_NAME = Regex("""\$[A-Za-z_]\w*""")
        val UNICODE_ESCAPE = Regex("""\\u([0-9a-fA-F]{4})""")
    }
}

private fun String.endsWithOperator(end: Int): Boolean =
    substring(0, end).trimEnd().lastOrNull().let { it == '=' || it == '+' }
