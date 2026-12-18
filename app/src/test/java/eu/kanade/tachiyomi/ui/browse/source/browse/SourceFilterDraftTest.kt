package eu.kanade.tachiyomi.ui.browse.source.browse

import eu.kanade.tachiyomi.animesource.model.AnimeFilter
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SourceFilterDraftTest {
    private class Term(value: String) : AnimeFilter.Text("Term", value)
    private class Genre(checked: Boolean) : AnimeFilter.CheckBox("Genre", checked)
    private class Genres(genre: Genre) : AnimeFilter.Group<Genre>("Genres", listOf(genre))
    private class Nested(genres: Genres) : AnimeFilter.Group<Genres>("Nested", listOf(genres))

    @Test
    fun `editing or discarding a draft cannot mutate active paging filters`() {
        val term = Term("applied")
        val genre = Genre(true)
        val active = AnimeFilterList(term, Nested(Genres(genre)))

        val draft = active.copyForEditing()
        (draft[0] as Term).state = "draft"
        val draftGenre = (draft[1] as Nested).state.single().state.single()
        assertNotSame(genre, draftGenre)
        draftGenre.state = false
        assertEquals("applied", term.state)
        assertTrue(genre.state)

        val applied = draft.copyForEditing()
        draftGenre.state = true
        assertEquals("draft", (applied[0] as Term).state)
        assertFalse((applied[1] as Nested).state.single().state.single().state)
    }
}
