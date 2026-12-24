package com.musicfusion.platform.kugou

/**
 * Account identity is what the provider says about the account principal.
 * It is not the same thing as a valid login session.
 */
enum class KugouIdentityState {
    UNKNOWN,
    VERIFIED,
    REJECTED
}

/**
 * Login state is the provider's view of whether the credential still creates
 * an authenticated session. A verified identity can still have an unknown or
 * expired login state.
 */
enum class KugouLoginState {
    UNKNOWN,
    ACTIVE,
    EXPIRED,
    REJECTED
}

/**
 * Playback authorization is deliberately separate from both identity and
 * login state. It must only become AUTHORIZED/DENIED when the provider
 * explicitly answered a playback-authorization check.
 */
enum class KugouPlaybackAuthorization {
    NOT_CHECKED,
    AUTHORIZED,
    DENIED,
    UNKNOWN
}
