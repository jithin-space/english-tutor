package io.github.jithinspace.englishtutor.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The tutor's name as the server last said it (the learner's own, else the server default). Null until known. */
@Singleton
class TutorNameHolder
    @Inject
    constructor() {
        private val _name = MutableStateFlow<String?>(null)
        val name: StateFlow<String?> = _name.asStateFlow()

        /** Forgets the name, so the next person on this phone never sees the previous one. */
        fun clear() {
            _name.value = null
        }

        fun set(value: String) {
            if (value.isNotBlank()) _name.value = value.trim()
        }
    }
