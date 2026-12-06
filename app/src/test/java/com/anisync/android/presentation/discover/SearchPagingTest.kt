package com.anisync.android.presentation.discover

import com.anisync.android.domain.ResultCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchPagingTest {

    private val everyCategory = ResultCategory.entries - ResultCategory.ALL

    @Test
    fun `every category starts on its first page`() {
        val paging = SearchPaging()

        for (category in ResultCategory.entries) {
            assertEquals("$category", 1, paging.pageFor(category))
        }
    }

    @Test
    fun `a page moves its own category and no other`() {
        for (category in everyCategory) {
            val paging = SearchPaging().loaded(category, page = 2, hasNext = true)

            assertEquals("$category", 2, paging.pageFor(category))
            assertTrue("$category", paging.hasNextFor(category))
            for (other in everyCategory - category) {
                assertEquals("$other after $category", 1, paging.pageFor(other))
                assertFalse("$other after $category", paging.hasNextFor(other))
            }
        }
    }

    @Test
    fun `paging staff keeps the characters where they were`() {
        val paging = SearchPaging(charactersHasNext = true, staffHasNext = true)
            .loaded(ResultCategory.CHARACTERS, page = 3, hasNext = true)
            .loaded(ResultCategory.STAFF, page = 2, hasNext = false)

        assertEquals(3, paging.pageFor(ResultCategory.CHARACTERS))
        assertTrue(paging.hasNextFor(ResultCategory.CHARACTERS))
        assertEquals(2, paging.pageFor(ResultCategory.STAFF))
        assertFalse(paging.hasNextFor(ResultCategory.STAFF))
    }

    @Test
    fun `the last page clears the flag that offered it`() {
        val paging = SearchPaging(usersHasNext = true).loaded(ResultCategory.USERS, page = 2, hasNext = false)

        assertFalse(paging.hasNextFor(ResultCategory.USERS))
    }

    @Test
    fun `all keeps no pages`() {
        val paging = SearchPaging().loaded(ResultCategory.ALL, page = 5, hasNext = true)

        assertEquals(SearchPaging(), paging)
        assertEquals(1, paging.pageFor(ResultCategory.ALL))
        assertFalse(paging.hasNextFor(ResultCategory.ALL))
    }
}
