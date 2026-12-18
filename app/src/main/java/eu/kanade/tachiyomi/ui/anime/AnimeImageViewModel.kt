package eu.kanade.tachiyomi.ui.anime

import android.content.Context
import android.net.Uri
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.SnackbarHostState
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import coil3.asDrawable
import coil3.imageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Size
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedFactory
import dev.zacsweers.metro.AssistedInject
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactory
import dev.zacsweers.metrox.viewmodel.ManualViewModelAssistedFactoryKey
import eu.kanade.domain.anime.interactor.UpdateAnime
import eu.kanade.tachiyomi.data.cache.BackgroundCache
import eu.kanade.tachiyomi.data.cache.CoverCache
import eu.kanade.tachiyomi.data.coil.useBackground
import eu.kanade.tachiyomi.data.saver.Image
import eu.kanade.tachiyomi.data.saver.ImageSaver
import eu.kanade.tachiyomi.data.saver.Location
import eu.kanade.tachiyomi.util.editBackground
import eu.kanade.tachiyomi.util.editCover
import eu.kanade.tachiyomi.util.system.getBitmapOrNull
import eu.kanade.tachiyomi.util.system.toShareIntent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.WhileSubscribed
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.launchIO
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.lang.withUIContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.anime.interactor.GetAnime
import tachiyomi.domain.anime.model.Anime
import tachiyomi.i18n.MR
import tachiyomi.i18n.aniyomi.AYMR
import tachiyomi.source.local.image.LocalBackgroundManager
import tachiyomi.source.local.image.LocalCoverManager
import tachiyomi.source.local.isLocal
import kotlin.time.Duration.Companion.seconds

@AssistedInject
class AnimeImageViewModel(
    @Assisted private val animeId: Long,
    private val getAnime: GetAnime,
    private val imageSaver: ImageSaver,
    private val coverCache: CoverCache,
    // AY -->
    private val backgroundCache: BackgroundCache,
    private val backgroundManager: LocalBackgroundManager,
    // <-- AY
    private val updateAnime: UpdateAnime,
    private val coverManager: LocalCoverManager,

    val snackbarHostState: SnackbarHostState = SnackbarHostState(),
    // AY -->
    val pagerState: PagerState = PagerState(pageCount = { 2 }),
    // <-- AY
) : ViewModel() {

    @AssistedFactory
    @ManualViewModelAssistedFactoryKey
    @ContributesIntoMap(AppScope::class)
    interface Factory : ManualViewModelAssistedFactory {
        fun create(animeId: Long): AnimeImageViewModel
    }

    // AY -->
    private val isCover: Boolean
        get() = pagerState.currentPage != 1
    // <-- AY

    val state: StateFlow<Anime?> = getAnime.subscribe(animeId)
        .flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5.seconds), null)

    fun saveImage(context: Context) {
        val cover = isCover
        val savedStringResource = if (cover) {
            MR.strings.cover_saved
        } else {
            AYMR.strings.background_saved
        }
        val errorSavingStringResource = if (cover) {
            MR.strings.error_saving_cover
        } else {
            AYMR.strings.error_saving_background
        }
        viewModelScope.launch {
            try {
                saveImageInternal(context, cover, temp = false)
                snackbarHostState.showSnackbar(
                    context.stringResource(savedStringResource),
                    withDismissAction = true,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                snackbarHostState.showSnackbar(
                    context.stringResource(errorSavingStringResource),
                    withDismissAction = true,
                )
            }
        }
    }

    fun shareImage(context: Context) {
        val cover = isCover
        val errorSharingStringResource = if (cover) {
            MR.strings.error_sharing_cover
        } else {
            AYMR.strings.error_sharing_background
        }
        viewModelScope.launch {
            try {
                val uri = saveImageInternal(context, cover, temp = true)
                withUIContext {
                    context.startActivity(uri.toShareIntent(context))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.ERROR, e)
                snackbarHostState.showSnackbar(
                    context.stringResource(errorSharingStringResource),
                    withDismissAction = true,
                )
            }
        }
    }

    /**
     * Save anime image Bitmap to picture or temporary share directory.
     *
     * @param context The context for building and executing the ImageRequest
     * @return the uri to saved file
     */
    private suspend fun saveImageInternal(context: Context, cover: Boolean, temp: Boolean): Uri {
        val anime = checkNotNull(state.value)
        val req = ImageRequest.Builder(context)
            .data(anime)
            .useBackground(!cover)
            .memoryCachePolicy(CachePolicy.DISABLED)
            .size(Size.ORIGINAL)
            .build()

        return withIOContext {
            val result = context.imageLoader.execute(req)
            check(result is SuccessResult) { "Could not load artwork" }

            // TODO: Handle animated image
            val bitmap = checkNotNull(result.image.asDrawable(context.resources).getBitmapOrNull())
            imageSaver.save(
                Image.Cover(
                    bitmap = bitmap,
                    name = if (cover) "${anime.title}-cover" else "${anime.title}-background",
                    location = if (temp) Location.Cache else Location.Pictures.create(),
                ),
            )
        }
    }

    /**
     * Update image with local file.
     *
     * @param context Context.
     * @param data uri of the image resource.
     */
    fun editImage(context: Context, data: Uri, cover: Boolean) {
        viewModelScope.launchIO {
            try {
                val anime = checkNotNull(getAnime.await(animeId))
                check(anime.isLocal() || anime.favorite)
                checkNotNull(context.contentResolver.openInputStream(data)).use {
                    if (cover) {
                        anime.editCover(coverManager, it, updateAnime, coverCache)
                    } else {
                        anime.editBackground(backgroundManager, it, updateAnime, backgroundCache)
                    }
                }
                notifyImageUpdated(context, cover)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notifyFailedImageUpdate(context, cover, e)
            }
        }
    }

    fun deleteCustomImage(context: Context) {
        val cover = isCover
        viewModelScope.launchIO {
            try {
                if (cover) {
                    check(coverCache.deleteCustomCover(animeId))
                    check(updateAnime.awaitUpdateCoverLastModified(animeId))
                } else {
                    check(backgroundCache.deleteCustomBackground(animeId))
                    check(updateAnime.awaitUpdateBackgroundLastModified(animeId))
                }
                notifyImageUpdated(context, cover)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                notifyFailedImageUpdate(context, cover, e)
            }
        }
    }

    private fun notifyImageUpdated(context: Context, cover: Boolean) {
        val updatedStringResource = if (cover) {
            MR.strings.cover_updated
        } else {
            AYMR.strings.background_updated
        }
        viewModelScope.launch {
            snackbarHostState.showSnackbar(
                context.stringResource(updatedStringResource),
                withDismissAction = true,
            )
        }
    }

    private fun notifyFailedImageUpdate(context: Context, cover: Boolean, e: Throwable) {
        val updateFailedStringResource = if (cover) {
            MR.strings.notification_cover_update_failed
        } else {
            AYMR.strings.notification_background_update_failed
        }
        logcat(LogPriority.ERROR) { "Cannot update artwork: ${e.javaClass.simpleName}" }
        viewModelScope.launch {
            snackbarHostState.showSnackbar(
                context.stringResource(updateFailedStringResource),
                withDismissAction = true,
            )
        }
    }
}
