// AM (SYNC_DRIVE) -->
package eu.kanade.tachiyomi.data.connection.syncmiru.service

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.api.client.auth.oauth2.TokenResponseException
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeFlow
import com.google.api.client.googleapis.auth.oauth2.GoogleAuthorizationCodeTokenRequest
import com.google.api.client.googleapis.auth.oauth2.GoogleClientSecrets
import com.google.api.client.googleapis.auth.oauth2.GoogleCredential
import com.google.api.client.googleapis.auth.oauth2.GoogleTokenResponse
import com.google.api.client.http.ByteArrayContent
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.JsonFactory
import com.google.api.client.json.jackson2.JacksonFactory
import com.google.api.services.drive.Drive
import com.google.api.services.drive.DriveScopes
import com.google.api.services.drive.model.File
import com.google.api.services.drive.model.FileList
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import eu.kanade.domain.connection.SyncPreferences
import eu.kanade.tachiyomi.data.backup.models.Backup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.Json
import kotlinx.serialization.protobuf.ProtoBuf
import logcat.LogPriority
import mihon.app.di.appGraph
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.lang.withIOContext
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

internal data class DriveSnapshot(val id: String, val version: Long)

internal fun findSyncFile(name: String, list: (String?) -> FileList): DriveSnapshot? {
    var snapshot: DriveSnapshot? = null
    var token: String? = null
    val visited = mutableSetOf<String?>()
    do {
        check(visited.add(token)) { "Repeated Drive page token" }
        val page = list(token)
        check(page.incompleteSearch != true) { "Incomplete Drive search" }
        for (file in checkNotNull(page.files)) {
            check(file.name == name && !file.id.isNullOrBlank()) { "Invalid Drive file identity" }
            check(file.mimeType in setOf("application/x-gzip", "application/octet-stream", "application/gzip")) {
                "Unknown Drive sync file format"
            }
            check(snapshot == null) { "Multiple Drive sync files found; no file was selected" }
            snapshot = DriveSnapshot(file.id, checkNotNull(file.version))
        }
        token = page.nextPageToken
    } while (token != null)
    return snapshot
}

class GoogleDriveSyncService(
    context: Context,
    json: Json,
    syncPreferences: SyncPreferences,
) : SyncService(
    context,
    json,
    syncPreferences,
) {
    constructor(context: Context) : this(
        context,
        Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        },
        context.appGraph.syncPreferences,
    )

    enum class DeleteSyncDataStatus {
        NOT_INITIALIZED,
        NO_FILES,
        SUCCESS,
        ERROR,
    }

    private val appName = context.stringResource(MR.strings.app_name)

    private val remoteFileName = "${appName}_sync.proto.gz"

    private val googleDriveService = context.appGraph.googleDriveService

    private val protoBuf: ProtoBuf = context.appGraph.protoBuf

    override suspend fun doSync(syncData: SyncData): Backup = withIOContext {
        googleDriveService.refreshToken()
        val drive = googleDriveService.driveService
            ?: throw Exception(context.stringResource(AMMR.strings.google_drive_not_signed_in))
        val snapshot = lookup(drive)
        val merged = if (snapshot == null) {
            syncData
        } else {
            val remote = drive.files().get(snapshot.id).executeMediaAsInputStream().use { input ->
                val bytes = GZIPInputStream(input).use { it.readBytes() }
                check(bytes.isNotEmpty()) { "Drive returned an empty backup" }
                protoBuf.decodeFromByteArray(Backup.serializer(), bytes)
            }
            // Device identity does not establish that a previous restore completed.
            mergeSyncData(syncData, SyncData(backup = remote))
        }
        val backup = checkNotNull(merged.backup)
        val bytes = protoBuf.encodeToByteArray(Backup.serializer(), backup)
        check(bytes.isNotEmpty()) { context.stringResource(MR.strings.empty_backup_error) }
        val compressed = ByteArrayOutputStream()
        GZIPOutputStream(compressed).use { it.write(bytes) }
        val content = ByteArrayContent("application/x-gzip", compressed.toByteArray())
        val metadata = File().apply {
            name = remoteFileName
            mimeType = content.type
            appProperties = mapOf("deviceId" to merged.deviceId)
        }

        // The second lookup can veto a write, never choose a different upload target.
        check(lookup(drive) == snapshot) { "Drive data changed. Sync again to merge the latest changes." }
        ensureActive()
        check(googleDriveService.driveService === drive) { "Drive account changed during sync" }
        if (snapshot == null) {
            metadata.parents = listOf("appDataFolder")
            val created = drive.files().create(metadata, content).setFields("id").execute()
            check(!created.id.isNullOrBlank()) { "Drive did not confirm creation" }
        } else {
            val updated = drive.files().update(snapshot.id, metadata, content).setFields("id").execute()
            check(updated.id == snapshot.id) { "Drive did not confirm update" }
        }
        backup
    }

    private fun lookup(drive: Drive) = findSyncFile(remoteFileName) { token ->
        drive.files().list()
            .setSpaces("appDataFolder")
            .setQ("trashed = false and name = '$remoteFileName'")
            .setFields("nextPageToken,incompleteSearch,files(id,name,mimeType,version)")
            .setPageToken(token)
            .execute()
    }

    suspend fun deleteSyncDataFromGoogleDrive(): DeleteSyncDataStatus {
        if (googleDriveService.driveService == null) return DeleteSyncDataStatus.NOT_INITIALIZED
        return withIOContext {
            try {
                googleDriveService.refreshToken()
                val drive = checkNotNull(googleDriveService.driveService)
                val file = lookup(drive) ?: return@withIOContext DeleteSyncDataStatus.NO_FILES
                ensureActive()
                drive.files().delete(file.id).execute()
                DeleteSyncDataStatus.SUCCESS
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                this@GoogleDriveSyncService.logcat(LogPriority.ERROR, throwable = e) {
                    "Error occurred while interacting with Google Drive"
                }
                DeleteSyncDataStatus.ERROR
            }
        }
    }
}

@Inject
@SingleIn(AppScope::class)
class GoogleDriveService(
    private val context: Context,
    private val syncPreferences: SyncPreferences,
) {
    var driveService: Drive? = null
    companion object {
        const val REDIRECT_URI = "animiru.google.oauth:/oauth2redirect"
    }

    init {
        initGoogleDriveService()
    }

    /**
     * Initializes the Google Drive service by obtaining the access token and refresh token from the SyncPreferences
     * and setting up the service using the obtained tokens.
     */
    private fun initGoogleDriveService() {
        val accessToken = syncPreferences.googleDriveAccessToken.get()
        val refreshToken = syncPreferences.googleDriveRefreshToken.get()

        if (accessToken == "" || refreshToken == "") {
            driveService = null
            return
        }

        setupGoogleDriveService(accessToken, refreshToken)
    }

    /**
     * Launches an Intent to open the user's default browser for Google Drive sign-in.
     * The Intent carries the authorization URL, which prompts the user to sign in
     * and grant the application permission to access their Google Drive account.
     * @return An Intent configured to launch a browser for Google Drive OAuth sign-in.
     */
    fun getSignInIntent(): Intent {
        val authorizationUrl = generateAuthorizationUrl()

        return Intent(Intent.ACTION_VIEW).apply {
            data = Uri.parse(authorizationUrl)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    /**
     * Generates the authorization URL required for the user to grant the application
     * permission to access their Google Drive account.
     * Sets the approval prompt to "force" to ensure that the user is always prompted to grant access,
     * even if they have previously granted access.
     * @return The authorization URL.
     */
    private fun generateAuthorizationUrl(): String {
        val jsonFactory: JsonFactory = JacksonFactory.getDefaultInstance()
        val secrets = GoogleClientSecrets.load(
            jsonFactory,
            context.assets.open("client_secrets.json").reader(),
        )

        val flow = GoogleAuthorizationCodeFlow.Builder(
            NetHttpTransport(),
            jsonFactory,
            secrets,
            listOf(DriveScopes.DRIVE_FILE, DriveScopes.DRIVE_APPDATA),
        ).setAccessType("offline").build()

        return flow.newAuthorizationUrl()
            .setRedirectUri(REDIRECT_URI)
            .setApprovalPrompt("force")
            .build()
    }
    internal suspend fun refreshToken() = withIOContext {
        val refreshToken = syncPreferences.googleDriveRefreshToken.get()

        val jsonFactory: JsonFactory = JacksonFactory.getDefaultInstance()
        val secrets = GoogleClientSecrets.load(
            jsonFactory,
            context.assets.open("client_secrets.json").reader(),
        )

        val credential = GoogleCredential.Builder()
            .setJsonFactory(jsonFactory)
            .setTransport(NetHttpTransport())
            .setClientSecrets(secrets)
            .build()

        if (refreshToken == "") {
            throw Exception(context.stringResource(AMMR.strings.google_drive_not_signed_in))
        }

        credential.refreshToken = refreshToken

        try {
            credential.refreshToken()
            val newAccessToken = credential.accessToken
            // Save the new access token
            syncPreferences.googleDriveAccessToken.set(newAccessToken)
            setupGoogleDriveService(newAccessToken, credential.refreshToken)
        } catch (e: TokenResponseException) {
            if (e.details.error == "invalid_grant") {
                // The refresh token is invalid, prompt the user to sign in again
                this@GoogleDriveService.logcat(LogPriority.ERROR, throwable = e) {
                    "Refresh token is invalid, prompt user to sign in again"
                }
                throw e.message?.let { Exception(it, e) } ?: Exception("Unknown error", e)
            } else {
                // Token refresh failed; handle this situation
                this@GoogleDriveService.logcat(LogPriority.ERROR) { "Failed to refresh access token ${e.message}" }
                this@GoogleDriveService.logcat(LogPriority.ERROR) { "Google Drive sync will be disabled" }
                throw e.message?.let { Exception(it, e) } ?: Exception("Unknown error", e)
            }
        } catch (e: IOException) {
            // Token refresh failed; handle this situation
            this@GoogleDriveService.logcat(LogPriority.ERROR, throwable = e) { "Failed to refresh access token" }
            this@GoogleDriveService.logcat(LogPriority.ERROR) { "Google Drive sync will be disabled" }
            throw e.message?.let { Exception(it, e) } ?: Exception("Unknown error", e)
        }
    }

    /**
     * Sets up the Google Drive service using the provided access token and refresh token.
     * @param accessToken The access token obtained from the SyncPreferences.
     * @param refreshToken The refresh token obtained from the SyncPreferences.
     */
    private fun setupGoogleDriveService(accessToken: String, refreshToken: String) {
        val jsonFactory: JsonFactory = JacksonFactory.getDefaultInstance()
        val secrets = GoogleClientSecrets.load(
            jsonFactory,
            context.assets.open("client_secrets.json").reader(),
        )

        val credential = GoogleCredential.Builder()
            .setJsonFactory(jsonFactory)
            .setTransport(NetHttpTransport())
            .setClientSecrets(secrets)
            .build()

        credential.accessToken = accessToken
        credential.refreshToken = refreshToken

        driveService = Drive.Builder(
            NetHttpTransport(),
            jsonFactory,
            credential,
        ).setApplicationName(context.stringResource(MR.strings.app_name))
            .build()
    }

    /**
     * Handles the authorization code returned after the user has granted the application permission to access their Google Drive account.
     * It obtains the access token and refresh token using the authorization code, saves the tokens to the SyncPreferences,
     * sets up the Google Drive service using the obtained tokens, and initializes the service.
     * @param authorizationCode The authorization code obtained from the OAuthCallbackServer.
     * @param activity The current activity.
     * @param onSuccess A callback function to be called on successful authorization.
     * @param onFailure A callback function to be called on authorization failure.
     */
    fun handleAuthorizationCode(
        authorizationCode: String,
        activity: Activity,
        onSuccess: () -> Unit,
        onFailure: (String) -> Unit,
    ) {
        val jsonFactory: JsonFactory = JacksonFactory.getDefaultInstance()
        val secrets = GoogleClientSecrets.load(
            jsonFactory,
            context.assets.open("client_secrets.json").reader(),
        )

        val tokenResponse: GoogleTokenResponse = GoogleAuthorizationCodeTokenRequest(
            NetHttpTransport(),
            jsonFactory,
            secrets.installed.clientId,
            secrets.installed.clientSecret,
            authorizationCode,
            REDIRECT_URI,
        ).setGrantType("authorization_code").execute()

        try {
            // Save the access token and refresh token
            val accessToken = tokenResponse.accessToken
            val refreshToken = tokenResponse.refreshToken

            // Save the tokens to SyncPreferences
            syncPreferences.googleDriveAccessToken.set(accessToken)
            syncPreferences.googleDriveRefreshToken.set(refreshToken)

            setupGoogleDriveService(accessToken, refreshToken)
            initGoogleDriveService()

            activity.runOnUiThread {
                onSuccess()
            }
        } catch (e: Exception) {
            logcat(LogPriority.ERROR, throwable = e) { "Failed to handle authorization code" }
            activity.runOnUiThread {
                onFailure(e.localizedMessage ?: "Unknown error")
            }
        }
    }
}
// <-- AM (SYNC_DRIVE)
