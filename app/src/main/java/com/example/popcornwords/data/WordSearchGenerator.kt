package com.example.popcornwords.data

import kotlin.math.abs
import kotlin.math.max
import kotlin.random.Random

/** A straight-line direction on the grid, as a row/column step. */
enum class WordDirection(val dRow: Int, val dCol: Int) {
    RIGHT(0, 1),
    DOWN(1, 0),
    DOWN_RIGHT(1, 1),
    DOWN_LEFT(1, -1)
}

/** One difficulty level: more words, a bigger grid, more directions and harder grades as it goes up. */
enum class WordSearchLevel(
    val number: Int,
    val wordCount: Int,
    val gridSize: Int,
    val directions: List<WordDirection>,
    val preferredGrades: List<String>
) {
    ONE(
        1, wordCount = 5, gridSize = 6,
        directions = listOf(WordDirection.RIGHT, WordDirection.DOWN),
        preferredGrades = listOf("Pre-Primer", "Primer")
    ),
    TWO(
        2, wordCount = 10, gridSize = 8,
        directions = listOf(WordDirection.RIGHT, WordDirection.DOWN, WordDirection.DOWN_RIGHT),
        preferredGrades = listOf("Pre-Primer", "Primer", "First Grade", "Second Grade")
    ),
    THREE(
        3, wordCount = 20, gridSize = 10,
        directions = WordDirection.entries,
        preferredGrades = listOf("Pre-Primer", "Primer", "First Grade", "Second Grade", "Third Grade")
    )
}

data class GridCell(val row: Int, val col: Int)

/** A hidden word: [word] is lowercase letters only, laid out from [start] in [direction]. */
data class PlacedWord(val word: String, val start: GridCell, val direction: WordDirection) {
    val cells: List<GridCell>
        get() = word.indices.map { GridCell(start.row + it * direction.dRow, start.col + it * direction.dCol) }
    val end: GridCell get() = cells.last()
}

data class WordSearchPuzzle(
    val level: WordSearchLevel,
    /** grid[row][col], lowercase letters */
    val grid: List<String>,
    val words: List<PlacedWord>
) {
    val size: Int get() = grid.size
    fun letterAt(cell: GridCell): Char = grid[cell.row][cell.col]

    /**
     * The cells on the straight line from [from] to [to] (across, down or a 45° diagonal, either way),
     * or null when the two cells aren't on such a line.
     */
    fun lineBetween(from: GridCell, to: GridCell): List<GridCell>? {
        val dr = to.row - from.row
        val dc = to.col - from.col
        if (dr != 0 && dc != 0 && abs(dr) != abs(dc)) return null
        val steps = max(abs(dr), abs(dc))
        val stepR = Integer.signum(dr)
        val stepC = Integer.signum(dc)
        return (0..steps).map { GridCell(from.row + it * stepR, from.col + it * stepC) }
    }

    /**
     * The hidden word a drag from [from] to [to] spells, read forwards or backwards, if it's one of
     * [candidates]. Any straight line spelling the word counts, even if it isn't where the word was placed.
     */
    fun wordAlong(from: GridCell, to: GridCell, candidates: Collection<String>): String? {
        val line = lineBetween(from, to) ?: return null
        if (line.size < 2) return null
        val spelled = line.map { letterAt(it) }.joinToString("")
        return candidates.firstOrNull { it == spelled || it == spelled.reversed() }
    }
}

object WordSearchGenerator {

    /**
     * Builds a puzzle for [level] from the parent's active words. Words come from the level's grades first,
     * then from any other active word. A word that won't fit is skipped, so a puzzle can hold fewer words
     * than [WordSearchLevel.wordCount] (and none at all if no usable words are active).
     */
    fun generate(level: WordSearchLevel, activeWords: List<WordEntity>, random: Random = Random.Default): WordSearchPuzzle {
        val size = level.gridSize
        val candidates = chooseCandidates(level, activeWords, random)

        val grid = Array(size) { CharArray(size) { EMPTY } }
        val placed = mutableListOf<PlacedWord>()
        for (word in candidates) {
            if (placed.size == level.wordCount) break
            tryPlace(word, grid, level.directions, random)?.let { placed += it }
        }

        for (r in 0 until size) for (c in 0 until size) {
            if (grid[r][c] == EMPTY) grid[r][c] = ('a' + random.nextInt(26))
        }
        return WordSearchPuzzle(level, grid.map { String(it) }, placed)
    }

    private const val EMPTY = ' '

    /** Usable words (letters only, 2+ letters, fits the grid), level grades first, longest first within each tier. */
    internal fun chooseCandidates(level: WordSearchLevel, activeWords: List<WordEntity>, random: Random): List<String> {
        fun usable(e: WordEntity): String? {
            val w = e.word.trim().lowercase()
            return w.takeIf { it.length in 2..level.gridSize && it.all { ch -> ch in 'a'..'z' } }
        }
        val preferred = activeWords.filter { it.listName in level.preferredGrades }.mapNotNull(::usable)
        val others = activeWords.filter { it.listName !in level.preferredGrades }.mapNotNull(::usable)
        // Shuffle, then place long words first within a tier: they're the hardest to fit.
        // The first wordCount * 2 of each shuffled tier are tried long-first; the rest stay as backups.
        fun tier(words: List<String>): List<String> {
            val shuffled = words.distinct().shuffled(random)
            val firstPick = shuffled.take(level.wordCount * 2)
            return firstPick.sortedByDescending { it.length } + shuffled.drop(firstPick.size)
        }
        return (tier(preferred) + tier(others)).distinct()
    }

    private fun tryPlace(word: String, grid: Array<CharArray>, directions: List<WordDirection>, random: Random): PlacedWord? {
        val size = grid.size
        fun fits(candidate: PlacedWord) = candidate.cells.withIndex().all { (i, cell) ->
            cell.row in 0 until size && cell.col in 0 until size &&
                (grid[cell.row][cell.col] == EMPTY || grid[cell.row][cell.col] == word[i]) // may cross on a shared letter
        }
        fun place(candidate: PlacedWord): PlacedWord {
            candidate.cells.forEachIndexed { i, cell -> grid[cell.row][cell.col] = word[i] }
            return candidate
        }

        // Quick random tries first, so placements vary...
        repeat(100) {
            val candidate = PlacedWord(
                word,
                GridCell(random.nextInt(size), random.nextInt(size)),
                directions[random.nextInt(directions.size)]
            )
            if (fits(candidate)) return place(candidate)
        }
        // ...then every spot and direction in random order, so a word that fits somewhere is never skipped.
        val everySpot = (0 until size).flatMap { r -> (0 until size).flatMap { c -> directions.map { PlacedWord(word, GridCell(r, c), it) } } }
        return everySpot.shuffled(random).firstOrNull(::fits)?.let(::place)
    }
}
