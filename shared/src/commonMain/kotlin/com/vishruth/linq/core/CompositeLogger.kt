package com.vishruth.linq.core

/** Sends every line to each of [loggers] (the desktop logs to the console and to its log file). */
class CompositeLogger(private vararg val loggers: Logger) : Logger {
    override fun log(level: LogLevel, tag: String, message: String, throwable: Throwable?) {
        loggers.forEach { it.log(level, tag, message, throwable) }
    }
}