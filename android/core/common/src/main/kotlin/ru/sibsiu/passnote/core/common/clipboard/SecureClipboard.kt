package ru.sibsiu.passnote.core.common.clipboard

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.PersistableBundle
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

interface SecureClipboard {
    fun copy(text: String)
}

/**
 * Копирование секретов в буфер обмена.
 *
 * - Содержимое помечается как чувствительное: Android 13+ не показывает его
 *   в предпросмотре буфера и на экране недавних приложений.
 * - Через [CLEAR_DELAY_MILLIS] буфер очищается. Каждое новое копирование перезапускает таймер.
 *
 * Ограничения: очищается весь буфер, даже если пользователь успел скопировать что-то ещё;
 * если система за это время завершит процесс приложения, очистка не произойдёт.
 */
@Singleton
class SystemSecureClipboard
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : SecureClipboard {
        private val clipboardManager = context.getSystemService(ClipboardManager::class.java)
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private var clearJob: Job? = null

        override fun copy(text: String) {
            val clip = ClipData.newPlainText(CLIP_LABEL, text)
            clip.description.extras = PersistableBundle().apply { putBoolean(EXTRA_IS_SENSITIVE, true) }
            clipboardManager.setPrimaryClip(clip)

            clearJob?.cancel()
            clearJob =
                scope.launch {
                    delay(CLEAR_DELAY_MILLIS)
                    clipboardManager.clearPrimaryClip()
                }
        }

        companion object {
            const val CLEAR_DELAY_MILLIS = 30_000L
            private const val CLIP_LABEL = "PassNote"
            private const val EXTRA_IS_SENSITIVE = "android.content.extra.IS_SENSITIVE"
        }
    }

@Module
@InstallIn(SingletonComponent::class)
abstract class ClipboardModule {
    @Binds
    abstract fun bindSecureClipboard(clipboard: SystemSecureClipboard): SecureClipboard
}
