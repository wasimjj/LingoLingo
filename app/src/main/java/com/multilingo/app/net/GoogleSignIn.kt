package com.multilingo.app.net

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.multilingo.app.BuildConfig
import com.multilingo.app.R
import com.multilingo.app.i18n.UiText

/** Google's own account chooser. The app gets a signed proof of who chose, never a password; our server checks it. */
object GoogleSignIn {
    val available = BuildConfig.GOOGLE_CLIENT_ID.isNotBlank()

    /** The proof, or null when the learner closed the chooser. */
    suspend fun idToken(activity: Context): ApiResult<String?> = try {
        val ask = GetCredentialRequest(listOf(GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_CLIENT_ID).build()))
        val got = CredentialManager.create(activity).getCredential(activity, ask).credential
        if (got is CustomCredential && got.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL)
            ApiResult.Ok(GoogleIdTokenCredential.createFrom(got.data).idToken)
        else failed()
    } catch (_: GetCredentialCancellationException) {
        ApiResult.Ok(null)
    } catch (_: GetCredentialException) {
        failed()
    }

    private fun failed() = ApiResult.Failure(0, UiText.res(R.string.account_google_failed))
}
