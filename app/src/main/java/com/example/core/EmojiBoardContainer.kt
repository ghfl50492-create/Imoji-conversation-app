package com.example.core

import android.content.Context

object EmojiBoardContainer {
    @Volatile
    private var keyStorage: ApiKeyStorage? = null

    @Volatile
    private var geminiClient: GeminiEmojiClient? = null

    fun getKeyStorage(context: Context): ApiKeyStorage {
        return keyStorage ?: synchronized(this) {
            keyStorage ?: KeystoreApiKeyStorage(context.applicationContext).also {
                keyStorage = it
            }
        }
    }

    fun getGeminiClient(context: Context): GeminiEmojiClient {
        return geminiClient ?: synchronized(this) {
            geminiClient ?: GeminiEmojiClient(
                context = context.applicationContext,
                keyStorage = getKeyStorage(context),
            ).also { geminiClient = it }
        }
    }
}
