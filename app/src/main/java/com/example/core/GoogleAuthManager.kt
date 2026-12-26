
package com.example.core

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.CustomCredential
import androidx.credentials.ClearCredentialStateRequest
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.example.R
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

object GoogleAuthManager {

    private val auth: FirebaseAuth
        get() = FirebaseAuth.getInstance()

    val currentUser: FirebaseUser?
        get() = auth.currentUser

    val isSignedIn: Boolean
        get() = currentUser != null

    suspend fun signIn(context: Context): FirebaseUser {
        val credentialManager =
            CredentialManager.create(context)

        val googleIdOption = GetGoogleIdOption.Builder()
            .setServerClientId(
                context.getString(R.string.default_web_client_id)
            )
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        val result = credentialManager.getCredential(
            context = context,
            request = request
        )

        val credential = result.credential

        require(
            credential is CustomCredential &&
                credential.type ==
                GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            "Invalid Google credential"
        }

        val googleCredential =
            GoogleIdTokenCredential.createFrom(credential.data)

        val firebaseCredential =
            GoogleAuthProvider.getCredential(
                googleCredential.idToken,
                null
            )

        return suspendCancellableCoroutine { continuation ->
            auth.signInWithCredential(firebaseCredential)
                .addOnCompleteListener { task ->
                    if (continuation.isActive) {
                        
val user = if (task.isSuccessful) task.result?.user else null


                        if (user != null) {
                            continuation.resume(user)
                        } else {
                            continuation.resumeWithException(
                                task.exception
                                    ?: IllegalStateException(
                                        "Google sign-in failed"
                                    )
                            )
                        }
                    }
                }
        }
    }

    suspend fun signOut(context: Context) {
        auth.signOut()

        CredentialManager.create(context)
            .clearCredentialState(
                ClearCredentialStateRequest()
            )
    }
}
