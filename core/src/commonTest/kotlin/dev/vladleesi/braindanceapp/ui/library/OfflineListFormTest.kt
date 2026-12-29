// SPDX-License-Identifier: LicenseRef-All-Rights-Reserved

package dev.vladleesi.braindanceapp.ui.library

import dev.vladleesi.braindanceapp.data.library.FakeLibraryRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class OfflineListFormTest {
    private val library = FakeLibraryRepository()
    private val listId = library.createList("Co-op", "Notes")
    private val form = OfflineListForm(listId, library)

    private fun shown() =
        checkNotNull(library.memory.value.summary).lists.single { it.id == listId }.let {
            Triple(it.name, it.description, it.isPublic)
        }

    @Test
    fun aSavedFormIsShownAtOnceWithItsTextCleaned() {
        assertNull(form.save("  Renamed ", " ", isPublic = true))

        assertEquals(Triple("Renamed", null, true), shown())
    }

    @Test
    fun aChoiceThatWasNotTouchedStaysAsItIs() {
        form.save("Co-op", "Notes", isPublic = true)

        assertNull(form.save("Renamed", "Notes"))

        assertEquals(Triple("Renamed", "Notes", true), shown())
        assertEquals(1, library.calls.count { it.startsWith("setListPublic") })
    }

    @Test
    fun aBadValueSavesNothingAndTheNameIsToldFirst() {
        val tooLongName = "x".repeat(61)
        val tooLongText = "x".repeat(10_000)

        assertEquals(ListFormProblem.Name, form.save(tooLongName, tooLongText, isPublic = true))
        assertEquals(ListFormProblem.Description, form.save("Renamed", tooLongText, isPublic = true))

        assertEquals(Triple("Co-op", "Notes", false), shown())
    }

    @Test
    fun aListThatIsGoneIsToldBeforeAnythingElse() {
        library.deleteList(listId)

        assertEquals(ListFormProblem.NotAvailable, form.save("x".repeat(61), "", isPublic = true))
        assertEquals(emptyList(), library.calls.filter { it.startsWith("editList") || it.startsWith("setListPublic") })
    }
}
