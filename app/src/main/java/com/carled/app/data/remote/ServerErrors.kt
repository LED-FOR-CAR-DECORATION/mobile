package com.carled.app.data.remote

import com.carled.app.core.common.ErrorMessageLocalizer
import com.carled.app.core.common.Resource
import com.carled.app.core.common.userError
import com.carled.app.data.remote.dto.ApiErrorResponse
import com.google.gson.Gson
import retrofit2.Response

/** Reads the error body once and turns it into text for the user, keeping the server's code for logic. */
internal fun Response<*>.toResourceError(gson: Gson, friendly: String, technical: String = friendly): Resource.Error {
    val error = runCatching { gson.fromJson(errorBody()?.string(), ApiErrorResponse::class.java) }.getOrNull()
    return Resource.Error(serverErrorMessage(error, code(), friendly, technical), code = error?.code)
}

/** Wording comes from [ErrorMessageLocalizer]; the technical switch brings back the server's own message. */
internal fun serverErrorMessage(
    error: ApiErrorResponse?,
    status: Int,
    friendly: String,
    technical: String = friendly
): String = userError(
    ErrorMessageLocalizer.localizeApiError(error, status, "${friendly.trim().trimEnd('.')}. Vui lòng thử lại sau."),
    error?.resolvedMessage() ?: technical
)
