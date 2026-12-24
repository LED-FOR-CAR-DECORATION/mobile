package com.carled.app.core.common

sealed class Resource<out T> {
    data class Success<out T>(val data: T) : Resource<T>()
    /** [message] is ready to show; [code] is the server's error code, for logic. */
    data class Error(val message: String, val cause: Throwable? = null, val code: String? = null) : Resource<Nothing>()
    object Loading : Resource<Nothing>()
}
