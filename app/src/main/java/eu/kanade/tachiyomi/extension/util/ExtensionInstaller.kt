package eu.kanade.tachiyomi.extension.util

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dev.zacsweers.metro.Inject
import eu.kanade.domain.base.BasePreferences
import eu.kanade.tachiyomi.extension.installer.Installer
import eu.kanade.tachiyomi.extension.model.Extension
import eu.kanade.tachiyomi.extension.model.InstallStep
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.util.storage.getUriCompat
import eu.kanade.tachiyomi.util.system.isPackageInstalled
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.launch
import logcat.LogPriority
import okhttp3.Call
import okhttp3.OkHttpClient
import okhttp3.Request
import tachiyomi.core.common.util.system.logcat
import java.io.File
import java.util.concurrent.atomic.AtomicLong

/**
 * The installer which installs, updates and uninstalls the extensions.
 *
 * @param context The application context.
 */
@Inject
class ExtensionInstaller(
    private val context: Context,
    basePreferences: BasePreferences,
    networkHelper: NetworkHelper,
) {

    private val scope = CoroutineScope(Dispatchers.IO)

    private class Operation {
        val id = nextId.incrementAndGet()
        val step = MutableStateFlow(InstallStep.Pending)
        lateinit var job: Job
        var call: Call? = null
        var cancelRequested = false
    }

    private val active = mutableMapOf<String, Operation>()
    private val extensionInstaller = basePreferences.extensionInstaller

    private val httpClient: OkHttpClient = networkHelper.client

    /**
     * Adds the given extension to the downloads queue and returns an observable containing its
     * step in the installation process.
     *
     * @param url The url of the apk.
     * @param extension The extension to install.
     * @param isUpdateForPrivatelyInstalled If this is an update for a privately installed extension
     */
    @Synchronized
    fun downloadAndInstall(
        url: String,
        extension: Extension,
        isUpdateForPrivatelyInstalled: Boolean = false,
    ): Flow<InstallStep> {
        val pkg = extension.pkgName
        active[pkg]?.takeIf { it.step.value == InstallStep.Installing }?.let { return it.step.asStateFlow() }
        cancelInstall(pkg)
        val operation = Operation()
        active[pkg] = operation
        operation.job = scope.launch(start = CoroutineStart.LAZY) {
            val tmpFile = File(context.cacheDir, "extension_${operation.id}.apk")
            var handedOff = false
            try {
                val request = Request.Builder().url(url).build()
                val call = httpClient.newCall(request)
                synchronized(this@ExtensionInstaller) {
                    ensureActive()
                    operation.call = call
                    operation.step.value = InstallStep.Downloading
                }
                call.awaitSuccess().use { response ->
                    tmpFile.outputStream().use { response.body.byteStream().copyTo(it) }
                }

                // Cancellation and handoff must agree on which side owns the file.
                synchronized(this@ExtensionInstaller) {
                    ensureActive()
                    if (active[pkg] !== operation) return@launch
                    operation.call = null
                    operation.step.value = InstallStep.Installing
                }
                installApk(operation.id, tmpFile, isUpdateForPrivatelyInstalled)
                handedOff = true
            } catch (e: Exception) {
                ensureActive()
                logcat(LogPriority.ERROR, e)
                updateInstallStep(operation.id, InstallStep.Error)
            } finally {
                if (!handedOff) tmpFile.delete()
            }
        }
        operation.job.start()

        return operation.step.asStateFlow()
            .onCompletion {
                synchronized(this@ExtensionInstaller) {
                    if (active[pkg] === operation && operation.step.value != InstallStep.Installing) {
                        cancelInstall(pkg)
                    }
                }
            }
    }

    /**
     * Starts an intent to install the extension at the given uri.
     *
     * @param tempFile The file of the extension to install. Delete after use.
     * @param isUpdateForPrivatelyInstalled If this install is an update for a privately installed extension
     */
    private fun installApk(downloadId: Long, tempFile: File, isUpdateForPrivatelyInstalled: Boolean = false) {
        if (isUpdateForPrivatelyInstalled) {
            installApkPrivately(downloadId, tempFile)
            return
        }

        when (val installer = extensionInstaller.get()) {
            BasePreferences.ExtensionInstaller.LEGACY -> {
                val intent = Intent(context, ExtensionInstallActivity::class.java)
                    .setDataAndType(tempFile.getUriCompat(context), APK_MIME)
                    .putExtra(EXTRA_DOWNLOAD_ID, downloadId)
                    .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)

                context.startActivity(intent)
            }

            BasePreferences.ExtensionInstaller.PRIVATE -> {
                installApkPrivately(downloadId, tempFile)
            }

            else -> {
                val intent = ExtensionInstallService.getIntent(
                    context,
                    downloadId,
                    tempFile.getUriCompat(context),
                    installer,
                )
                ContextCompat.startForegroundService(context, intent)
            }
        }
    }

    private fun installApkPrivately(downloadId: Long, tempFile: File) {
        try {
            if (ExtensionLoader.installPrivateExtensionFile(context, tempFile)) {
                updateInstallStep(downloadId, InstallStep.Installed)
            } else {
                updateInstallStep(downloadId, InstallStep.Error)
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, e) { "Failed to read downloaded extension file." }
            updateInstallStep(downloadId, InstallStep.Error)
        }

        tempFile.delete()
    }

    /**
     * Cancels extension install and remove from download manager and installer.
     */
    @Synchronized
    fun cancelInstall(pkgName: String) {
        val operation = active[pkgName] ?: return
        if (operation.step.value == InstallStep.Installing) {
            operation.cancelRequested = true
            Installer.cancelInstallQueue(context, operation.id)
        } else if (!operation.step.value.isCompleted()) {
            active.remove(pkgName)
            operation.job.cancel()
            operation.call?.cancel()
            operation.step.value = InstallStep.Idle
        }
    }

    @Synchronized
    fun canEnqueue(downloadId: Long): Boolean {
        return active.values.any {
            it.id == downloadId && !it.cancelRequested && it.step.value == InstallStep.Installing
        }
    }

    /**
     * Starts an intent to uninstall the extension by the given package name.
     *
     * @param pkgName The package name of the extension to uninstall
     */
    fun uninstallApk(pkgName: String) {
        if (context.isPackageInstalled(pkgName)) {
            @Suppress("DEPRECATION")
            val intent = Intent(Intent.ACTION_UNINSTALL_PACKAGE, "package:$pkgName".toUri())
                .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        } else {
            ExtensionLoader.uninstallPrivateExtension(context, pkgName)
            ExtensionInstallReceiver.notifyRemoved(context, pkgName)
        }
    }

    /**
     * Sets the step of the installation of an extension.
     *
     * @param downloadId The id of the download.
     * @param step New install step.
     */
    @Synchronized
    fun updateInstallStep(downloadId: Long, step: InstallStep) {
        val (pkg, operation) = active.entries.firstOrNull { it.value.id == downloadId } ?: return
        if (step.isCompleted()) active.remove(pkg)
        operation.step.value = step
    }

    companion object {
        private val nextId = AtomicLong(System.currentTimeMillis())
        const val APK_MIME = "application/vnd.android.package-archive"
        const val EXTRA_DOWNLOAD_ID = "ExtensionInstaller.extra.DOWNLOAD_ID"
    }
}
