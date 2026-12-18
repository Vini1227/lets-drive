package com.letsdrive.app.data.voice

expect object PlatformVoiceSpeaker {
    fun speak(text: String, flush: Boolean = false)
    fun stop()
}
