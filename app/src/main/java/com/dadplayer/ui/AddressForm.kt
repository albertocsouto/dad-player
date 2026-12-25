package com.dadplayer.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The form to add a podcast by its address.
 *
 * @param add follows the podcast at an address, and returns why it failed, or null.
 */
class AddressForm(private val add: suspend (String) -> String?, private val scope: CoroutineScope) {
    var isOpen by mutableStateOf(false)
        private set
    var address by mutableStateOf("")
        private set
    var problem by mutableStateOf<String?>(null)
        private set
    var isAdding by mutableStateOf(false)
        private set

    /** Whether a podcast has just been added, until [consumeSuccess] is called. */
    var hasSucceeded by mutableStateOf(false)
        private set

    private var adding: Job? = null

    val canSubmit get() = address.isNotBlank() && !isAdding

    fun open(address: String = "") {
        this.address = address
        problem = null
        isOpen = true
    }

    fun type(text: String) {
        address = text
        problem = null
    }

    fun submit() {
        if (!canSubmit) return
        isAdding = true
        adding = scope.launch {
            problem = add(address)
            isAdding = false
            if (problem == null) {
                hasSucceeded = true
                isOpen = false
            }
        }
    }

    /** Also cancels the podcast being added. */
    fun close() {
        adding?.cancel()
        isAdding = false
        isOpen = false
    }

    fun consumeSuccess() {
        hasSucceeded = false
    }
}
