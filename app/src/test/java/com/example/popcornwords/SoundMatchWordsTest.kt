package com.example.popcornwords

import com.example.popcornwords.data.DolchWordsData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SoundMatchWordsTest {

    private val allDolchWords = DolchWordsData.getAllInitialWords().map { it.word }

    @Test
    fun boardNeverHoldsTwoSoundAlikeWords() {
        repeat(2000) {
            val board = pickSoundMatchWords(allDolchWords).map { it.lowercase() }
            SOUND_ALIKE_GROUPS.forEach { group ->
                assertTrue("Board $board has more than one of $group", board.count { it in group } <= 1)
            }
        }
    }

    @Test
    fun boardHasFiveDistinctWords() {
        repeat(200) {
            val board = pickSoundMatchWords(allDolchWords)
            assertEquals(5, board.size)
            assertEquals(5, board.map { it.lowercase() }.toSet().size)
        }
    }

    @Test
    fun smallPoolShrinksBoardAndSkipsSoundAlikes() {
        // Only one word of a sound-alike group can be used, so this pool gives a 1-word board
        assertEquals(1,pickSoundMatchWords(listOf("two", "to", "too")).size)
        assertEquals(3, pickSoundMatchWords(listOf("cat", "dog", "Dog", "sun")).size)
        assertEquals(0, pickSoundMatchWords(emptyList()).size)
    }

    @Test
    fun everySoundAlikeWordIsInTheDolchList() {
        val dolch = allDolchWords.map { it.lowercase() }.toSet()
        SOUND_ALIKE_GROUPS.flatten().forEach { assertTrue("$it missing from Dolch list", it in dolch) }
    }
}
