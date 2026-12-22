package com.example.popcornwords

import com.example.popcornwords.data.DolchWordsData
import com.example.popcornwords.data.GridCell
import com.example.popcornwords.data.WordEntity
import com.example.popcornwords.data.WordSearchGenerator
import com.example.popcornwords.data.WordSearchLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class WordSearchGeneratorTest {

    private val allWords: List<WordEntity> = DolchWordsData.getAllInitialWords()

    @Test
    fun everyPlacedWordIsSpelledInTheGrid() {
        WordSearchLevel.entries.forEach { level ->
            repeat(300) { seed ->
                val puzzle = WordSearchGenerator.generate(level, allWords, Random(seed))
                assertEquals(level.gridSize, puzzle.grid.size)
                puzzle.grid.forEach { row ->
                    assertEquals(level.gridSize, row.length)
                    assertTrue("non-letter in $row", row.all { it in 'a'..'z' })
                }
                puzzle.words.forEach { placed ->
                    val spelled = placed.cells.map { puzzle.letterAt(it) }.joinToString("")
                    assertEquals("level ${level.number} seed $seed", placed.word, spelled)
                }
            }
        }
    }

    @Test
    fun levelsUseOnlyTheirDirectionsAndWordCounts() {
        WordSearchLevel.entries.forEach { level ->
            repeat(300) { seed ->
                val puzzle = WordSearchGenerator.generate(level, allWords, Random(seed))
                assertTrue(puzzle.words.all { it.direction in level.directions })
                assertTrue(puzzle.words.size <= level.wordCount)
                assertEquals(puzzle.words.size, puzzle.words.map { it.word }.toSet().size)
            }
        }
    }

    @Test
    fun fullWordListFillsEveryLevel() {
        // With all 220 words turned on there are plenty of candidates, so each level should be full.
        WordSearchLevel.entries.forEach { level ->
            repeat(100) { seed ->
                val puzzle = WordSearchGenerator.generate(level, allWords, Random(seed))
                assertEquals("level ${level.number} seed $seed", level.wordCount, puzzle.words.size)
            }
        }
    }

    @Test
    fun levelOneUsesOnlyEarlyGradesWhenTheyAreAvailable() {
        val early = allWords.filter { it.listName == "Pre-Primer" || it.listName == "Primer" }
            .map { it.word.lowercase() }.toSet()
        repeat(100) { seed ->
            val puzzle = WordSearchGenerator.generate(WordSearchLevel.ONE, allWords, Random(seed))
            assertTrue(puzzle.words.all { it.word in early })
        }
    }

    @Test
    fun skipsSingleLettersAndApostrophes() {
        val words = listOf("a", "I", "don't", "go", "see").map { WordEntity(word = it, listName = "Pre-Primer") }
        val puzzle = WordSearchGenerator.generate(WordSearchLevel.ONE, words, Random(1))
        assertEquals(setOf("go", "see"), puzzle.words.map { it.word }.toSet())
    }

    @Test
    fun noActiveWordsGivesAnEmptyPuzzle() {
        assertEquals(0, WordSearchGenerator.generate(WordSearchLevel.TWO, emptyList(), Random(1)).words.size)
    }

    @Test
    fun dragsMatchForwardsAndBackwardsButNotCrookedLines() {
        val puzzle = WordSearchGenerator.generate(WordSearchLevel.THREE, allWords, Random(7))
        val words = puzzle.words.map { it.word }
        puzzle.words.forEach { placed ->
            assertEquals(placed.word, puzzle.wordAlong(placed.start, placed.end, words))
            assertEquals(placed.word, puzzle.wordAlong(placed.end, placed.start, words))
        }
        assertNull(puzzle.lineBetween(GridCell(0, 0), GridCell(1, 2)))
        assertNull(puzzle.wordAlong(GridCell(0, 0), GridCell(0, 0), words))
    }
}
