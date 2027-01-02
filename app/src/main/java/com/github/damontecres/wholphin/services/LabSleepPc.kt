package com.github.damontecres.wholphin.services

import com.github.damontecres.wholphin.services.hilt.AuthOkHttpClient
import com.github.damontecres.wholphin.util.WholphinDispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sahra: asks the PC that runs the server to go to sleep, through the small
 * "Sahra PC" plugin on the server and the TV user's normal sign-in. Only the
 * confirmed "Sleep PC" button calls it.
 */
@Singleton
class LabSleepPc
    @Inject
    constructor(
        @param:AuthOkHttpClient private val okHttpClient: OkHttpClient,
    ) {
        enum class Result { GOING_TO_SLEEP, NOT_SET_UP, FAILED }

        suspend fun sleep(serverUrl: String): Result =
            withContext(WholphinDispatchers.IO) {
                try {
                    val request =
                        Request
                            .Builder()
                            .url("${serverUrl.trimEnd('/')}/Sahra/Sleep")
                            .post(ByteArray(0).toRequestBody())
                            .build()
                    okHttpClient.newCall(request).execute().use {
                        when {
                            it.isSuccessful -> {
                                Result.GOING_TO_SLEEP
                            }

                            it.code == 404 || it.code == 405 -> {
                                Result.NOT_SET_UP
                            }

                            else -> {
                                Timber.w("Sleep request refused: %s", it.code)
                                Result.FAILED
                            }
                        }
                    }
                } catch (ex: Exception) {
                    Timber.w(ex, "Sleep request failed")
                    Result.FAILED
                }
            }
    }
