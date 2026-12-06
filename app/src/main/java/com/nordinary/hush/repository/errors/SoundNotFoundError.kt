package com.nordinary.hush.repository.errors

/**
 * Thrown by get operation in sound repository when the sound with the requested id doesn't exist.
 */
object SoundNotFoundError : Exception()
