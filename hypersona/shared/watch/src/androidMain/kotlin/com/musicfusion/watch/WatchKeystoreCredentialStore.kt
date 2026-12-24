package com.musicfusion.watch

import android.content.Context
import com.musicfusion.core.security.AndroidKeystoreCredentialStore
import com.musicfusion.core.security.CredentialId
import com.musicfusion.core.security.CredentialStore

/**
 * Watch-side credential adapter.
 *
 * It reuses the audited Android Keystore implementation, but runs inside the
 * Watch application's own sandbox and uses a Watch-specific CredentialId. It
 * never reads, proxies or synchronizes the phone's credential.
 */
class WatchKeystoreCredentialStore(context: Context) : CredentialStore by
    AndroidKeystoreCredentialStore(context.applicationContext) {
    val credentialId: CredentialId = CredentialId.KUGOU_WATCH_COOKIE
}
