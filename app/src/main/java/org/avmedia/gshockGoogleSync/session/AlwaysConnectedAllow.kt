package org.avmedia.gshockGoogleSync.session

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Manages explicit user permission switches for always-connected watches (DW-H5600, GBX-H5600, etc.).
 * - Default state: OFF.
 * - When ON: BLE advertisements from the watch are allowed to connect.
 * - Upon disconnection: state automatically resets to OFF.
 */
object AlwaysConnectedAllow {
    private val _enabledAddresses = MutableStateFlow<Set<String>>(emptySet())
    val enabledAddresses: StateFlow<Set<String>> = _enabledAddresses.asStateFlow()

    // Fork policy: an always-connected watch is always allowed to connect (the phone-side alarm schedule needs the
    // link), so the switch is not shown and upstream's background read, which disconnects, never starts.
    fun isEnabled(address: String?): Boolean = !address.isNullOrBlank()

    fun setEnabled(address: String, enabled: Boolean) {
        val sanitized = address.uppercase()
        _enabledAddresses.update { current ->
            if (enabled) current + sanitized else current - sanitized
        }
    }

    fun turnOff(address: String? = null) {
        if (address == null) {
            _enabledAddresses.value = emptySet()
        } else {
            val sanitized = address.uppercase()
            _enabledAddresses.update { current -> current - sanitized }
        }
    }
}
