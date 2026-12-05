package com.vishruth.linq.core

enum class LogLevel { DEBUG, INFO, WARN, ERROR }

/**
 * Minimal logger. Callers must log only IDs, types, sizes and states.
 * Never pass tokens, PINs or clipboard contents.
 */
interface Logger {
    fun log(level: LogLevel, tag: String, message: String, throwable: Throwable? = null)
}

fun Logger.debug(tag: String, message: String) = log(LogLevel.DEBUG, tag, message)

fun Logger.info(tag: String, message: String) = log(LogLevel.INFO, tag, message)

fun Logger.warn(tag: String, message: String, throwable: Throwable? = null) =
    log(LogLevel.WARN, tag, message, throwable)

fun Logger.error(tag: String, message: String, throwable: Throwable? = null) =
    log(LogLevel.ERROR, tag, message, throwable)

object ConsoleLogger : Logger {
    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        println("${level.name.first()}/$tag: $message")
        throwable?.let { println("${it::class.simpleName}: ${it.message}") }
    }
}
