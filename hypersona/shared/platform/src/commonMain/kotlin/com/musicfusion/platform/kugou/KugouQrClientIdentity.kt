package com.musicfusion.platform.kugou

/**
 * Fixed client identity used by the Kugou QR login endpoints.
 *
 * Provenance / 来源（逐项核对，AGPL-3.0）:
 * - md3Music commit 64dfea776d238ca6e4970c9a97078213977bea7d,
 *   `kugou_api_server/rust/src/modules/login.rs`:
 *   `handle_qr_key` → `/v2/qrcode` with appid 1014 (type=web) / 1001,
 *   type=1, plat=4, srcappid=2919, qrcode_txt=`...loginQRCode...?appid=3116&`;
 *   `handle_qr_check` → `/v2/get_userinfo_qrcode` with plat=4, appid=3116,
 *   srcappid=2919, qrcode=<key>.
 * - `request.rs` `create_request`: every request additionally carries the
 *   defaults dfid / mid / uuid="-"/ appid / clientver / clienttime, plus a
 *   `signature` computed by `helper::signature_web_params` for `encrypt_type=web`.
 *
 * These values are third-party evidence [THIRD_PARTY], not an official
 * developer contract. Device-specific values (`dfid`, `mid`) default to "-",
 * exactly like the reference does when it has no cookie, and can be injected
 * once this client has its own registered device identity.
 */
class KugouQrClientIdentity(
    val appId: Int = DEFAULT_APP_ID,
    val pollAppId: Int = DEFAULT_POLL_APP_ID,
    val srcAppId: Int = DEFAULT_SRC_APP_ID,
    val plat: Int = DEFAULT_PLAT,
    val clientVer: Int = DEFAULT_CLIENT_VER,
    val deviceId: String = DEFAULT_DEVICE_ID,
    val machineId: String = DEFAULT_MACHINE_ID
) {
    init {
        require(appId > 0) { "invalid appid" }
        require(pollAppId > 0) { "invalid poll appid" }
        require(srcAppId > 0) { "invalid srcappid" }
        require(plat > 0) { "invalid plat" }
        require(clientVer > 0) { "invalid clientver" }
        require(SAFE_IDENTITY_VALUE.matches(deviceId)) { "invalid dfid" }
        require(SAFE_IDENTITY_VALUE.matches(machineId)) { "invalid mid" }
    }

    fun safeString(): String =
        "KugouQrClientIdentity(appId=$appId,pollAppId=$pollAppId,srcAppId=$srcAppId," +
            "plat=$plat,clientVer=$clientVer,hasCustomDevice=${deviceId != DEFAULT_DEVICE_ID}," +
            "hasCustomMachine=${machineId != DEFAULT_MACHINE_ID},source=THIRD_PARTY)"

    override fun toString(): String = safeString()

    companion object {
        const val DEFAULT_APP_ID = 1001
        const val WEB_APP_ID = 1014
        const val DEFAULT_POLL_APP_ID = 3116
        const val DEFAULT_SRC_APP_ID = 2919
        const val DEFAULT_PLAT = 4
        const val DEFAULT_CLIENT_VER = 11440
        const val DEFAULT_DEVICE_ID = "-"
        const val DEFAULT_MACHINE_ID = "-"

        private val SAFE_IDENTITY_VALUE = Regex("[A-Za-z0-9._~-]{1,128}")

        val DOCUMENTED = KugouQrClientIdentity()
    }
}