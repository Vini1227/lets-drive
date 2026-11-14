package com.letsdrive.app.data.remote

/**
 * Logger multiplataforma simples para registrar falhas de rede, RPC ou geocodificação sem silenciar erros.
 */
object AppLogger {

    fun warn(tag: String, message: String, throwable: Throwable? = null) {
        val detail = throwable?.let { " | ${it::class.simpleName}: ${it.message.orEmpty()}" }.orEmpty()
        println("WARN [$tag] $message$detail")
    }

    fun error(tag: String, message: String, throwable: Throwable? = null) {
        val detail = throwable?.let { " | ${it::class.simpleName}: ${it.message.orEmpty()}" }.orEmpty()
        println("ERROR [$tag] $message$detail")
    }
}

