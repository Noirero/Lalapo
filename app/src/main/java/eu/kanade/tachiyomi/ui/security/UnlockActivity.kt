package eu.kanade.tachiyomi.ui.security

import android.content.res.ColorStateList
import android.os.Bundle
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.biometric.BiometricPrompt
import androidx.compose.ui.graphics.toArgb
import androidx.fragment.app.FragmentActivity
import eu.kanade.tachiyomi.ui.base.activity.BaseActivity
import eu.kanade.tachiyomi.ui.base.delegate.SecureActivityDelegate
import eu.kanade.tachiyomi.ui.base.delegate.currentComponentScheme
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.isAuthenticationSupported
import eu.kanade.tachiyomi.util.system.AuthenticatorUtil.startAuthentication
import logcat.LogPriority
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.core.common.util.system.logcat
import tachiyomi.i18n.MR
import tachiyomi.i18n.animiru.AMMR

/**
 * Blank activity with a BiometricPrompt.
 */
class UnlockActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestUnlock()
    }

    private fun requestUnlock() {
        if (!isAuthenticationSupported()) {
            AlertDialog.Builder(this)
                .setTitle(stringResource(MR.strings.unlock_app_title, stringResource(MR.strings.app_name)))
                .setMessage(stringResource(AMMR.strings.unlock_auth_unavailable))
                .setPositiveButton(stringResource(MR.strings.action_retry)) { _, _ -> requestUnlock() }
                .setNegativeButton(stringResource(MR.strings.action_cancel)) { _, _ -> finishAffinity() }
                .setOnCancelListener { finishAffinity() }
                .show()
                .also { dialog ->
                    currentComponentScheme()?.let { colors ->
                        dialog.window?.decorView?.backgroundTintList =
                            ColorStateList.valueOf(colors.surfaceContainerHigh.toArgb())
                        dialog.findViewById<TextView>(android.R.id.message)?.setTextColor(colors.onSurface.toArgb())
                        dialog.findViewById<TextView>(
                            androidx.appcompat.R.id.alertTitle,
                        )?.setTextColor(colors.onSurface.toArgb())
                        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(colors.primary.toArgb())
                        dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(colors.primary.toArgb())
                    }
                }
            return
        }
        startAuthentication(
            stringResource(MR.strings.unlock_app_title, stringResource(MR.strings.app_name)),
            confirmationRequired = false,
            callback = object : AuthenticatorUtil.AuthenticationCallback() {
                override fun onAuthenticationError(
                    activity: FragmentActivity?,
                    errorCode: Int,
                    errString: CharSequence,
                ) {
                    super.onAuthenticationError(activity, errorCode, errString)
                    logcat(LogPriority.ERROR) { errString.toString() }
                    finishAffinity()
                }

                override fun onAuthenticationSucceeded(
                    activity: FragmentActivity?,
                    result: BiometricPrompt.AuthenticationResult,
                ) {
                    super.onAuthenticationSucceeded(activity, result)
                    SecureActivityDelegate.unlock()
                    finish()
                }
            },
        )
    }
}
