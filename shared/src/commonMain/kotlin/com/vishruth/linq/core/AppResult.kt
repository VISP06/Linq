package com.vishruth.linq.core

/** Outcome of an operation that can fail, without using exceptions for control flow. */
sealed interface AppResult<out T> {
    data class Success<T>(val value: T) : AppResult<T>

    data class Failure(val error: AppError) : AppResult<Nothing>
}

/** A failure description that is safe to log and show to the user. It never carries secrets. */
data class AppError(val message: String, val cause: Throwable? = null)

inline fun <T, R> AppResult<T>.map(transform: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Success -> AppResult.Success(transform(value))
    is AppResult.Failure -> this
}

fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.value

/** Runs [block] and converts any non-cancellation exception into an [AppResult.Failure]. */
inline fun <T> appResultOf(block: () -> T): AppResult<T> = try {
    AppResult.Success(block())
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (e: Exception) {
    AppResult.Failure(AppError(e.message ?: e::class.simpleName.orEmpty(), e))
}
