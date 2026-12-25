package com.dadplayer.ui

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressFormTest {
    private var added = mutableListOf<String>()
    private var response = CompletableDeferred<String?>()

    private val form = AddressForm(
        add = {
            added += it
            response.await()
        },
        scope = CoroutineScope(Dispatchers.Unconfined),
    )

    @Test fun closesWhenThePodcastIsAdded() {
        form.open("a.es/feed")
        form.submit()
        assertTrue(form.isAdding && form.isOpen)
        response.complete(null)
        assertFalse(form.isAdding || form.isOpen)
        assertTrue(form.hasSucceeded)
        form.consumeSuccess()
        assertFalse(form.hasSucceeded)
        assertEquals(listOf("a.es/feed"), added)
    }

    @Test fun showsTheProblemUntilTheUserTypes() {
        form.open("a.es")
        form.submit()
        response.complete("not a podcast")
        assertTrue(form.isOpen)
        assertEquals("not a podcast", form.problem)
        assertEquals("a.es", form.address)
        form.type("a.es/feed")
        assertNull(form.problem)
    }

    @Test fun closingCancels() {
        form.open("a.es/feed")
        form.submit()
        form.close()
        response.complete(null)
        assertFalse(form.hasSucceeded || form.isAdding || form.isOpen)
    }

    @Test fun submitsOnceAndNeverBlank() {
        form.open()
        form.submit()
        form.type("a.es/feed")
        form.submit()
        form.submit()
        assertEquals(1, added.size)
    }
}
