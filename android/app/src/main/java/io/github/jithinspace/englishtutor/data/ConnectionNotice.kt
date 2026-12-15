package io.github.jithinspace.englishtutor.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** A one-line "Connected to host" message that Settings leaves for Home to show once. */
@Singleton
class ConnectionNotice
    @Inject
    constructor() {
        private val _host = MutableStateFlow<String?>(null)
        val host: StateFlow<String?> = _host.asStateFlow()

        fun post(host: String) {
            _host.value = host
        }

        fun clear() {
            _host.value = null
        }
    }
