package com.musicfusion.platform.kugou

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpUrl
import com.musicfusion.network.NetworkClient
import com.musicfusion.network.NetworkResult
import com.musicfusion.network.createPlatformHttpTransport
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test

/**
 * Env-gated live probe. It is skipped during a normal test run and only runs
 * while someone is actively scanning: it prints status codes only, never the
 * token, the user id or the session key.
 *
 *   $env:KUGOU_QR_PROBE="1"; gradlew :shared:platform:desktopTest --tests "*KugouQrLiveProbeTest*"
 */
class KugouQrLiveProbeTest {

    @Test
    fun liveQrProbe() {
        if (System.getenv("KUGOU_QR_PROBE") != "1") return

        val root = generateSequence(File(System.getProperty("user.dir"))) { it.parentFile }
            .first { File(it, "settings.gradle.kts").isFile }
        val outDir = File(root, "artifacts/qr-probe").apply { mkdirs() }

        val client = NetworkClient(createPlatformHttpTransport())
        val identity = KugouQrClientIdentity()

        fun fetch(path: String, params: List<Pair<String, String>>): String? {
            val result = client.execute(HttpRequest.get(HttpUrl.https(KugouQrWire.HOST, path, params)))
            return when (result) {
                is NetworkResult.Success -> result.value.bodyBytes().decodeToString()
                is NetworkResult.Failure -> {
                    println("PROBE net_failure kind=${result.kind} http=${result.httpStatus}")
                    null
                }
            }
        }

        val createBody = fetch(
            KugouQrWire.CREATE_PATH,
            KugouQrRequests.create(identity, System.currentTimeMillis() / 1000L)
        ) ?: return

        val created = KugouQrResponseParser.parseCreate(createBody) as? KugouQrCreateResponse.Created
        if (created == null) {
            println("PROBE create_failed kind=${createBody.take(0)}")
            return
        }
        println("PROBE key_ok=1 ttlSeconds=${created.expiresInSeconds ?: -1}")

        val content = KugouQrRequests.qrContent(created.sessionKey)
        val size = 520
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints)
        val image = BufferedImage(size, size, BufferedImage.TYPE_INT_RGB)
        for (x in 0 until size) {
            for (y in 0 until size) {
                image.setRGB(x, y, if (matrix[x, y]) 0x000000 else 0xFFFFFF)
            }
        }
        val png = File(outDir, "kugou-qr.png")
        ImageIO.write(image, "png", png)
        println("PROBE png=${png.absolutePath}")

        val deadline = System.currentTimeMillis() + 240_000L
        var lastReported = -1
        while (System.currentTimeMillis() < deadline) {
            val body = fetch(
                KugouQrWire.POLL_PATH,
                KugouQrRequests.poll(identity, created.sessionKey, System.currentTimeMillis() / 1000L)
            ) ?: run { Thread.sleep(2_000L); null } ?: continue
            when (val parsed = KugouQrResponseParser.parsePoll(body)) {
                KugouQrPollResponse.WaitingScan ->
                    if (lastReported != 1) { println("PROBE status=1 waiting_for_scan"); lastReported = 1 }
                KugouQrPollResponse.ScannedWaitingConfirmation ->
                    if (lastReported != 2) { println("PROBE status=2 scanned_waiting_confirmation"); lastReported = 2 }
                is KugouQrPollResponse.Confirmed -> {
                    println(
                        "PROBE status=4 confirmed tokenLength=${parsed.token.length} " +
                            "userIdLength=${parsed.userId.length} " +
                            "hasVipToken=${!parsed.vipToken.isNullOrBlank()} vipType=${parsed.vipType ?: 0}"
                    )
                    return
                }
                KugouQrPollResponse.Expired -> { println("PROBE status=0 expired"); return }
                is KugouQrPollResponse.Rejected -> { println("PROBE rejected status=${parsed.statusCode}"); return }
                is KugouQrPollResponse.Malformed -> { println("PROBE malformed reason=${parsed.reason}"); return }
            }
            Thread.sleep(2_000L)
        }
        println("PROBE timeout_no_scan")
    }
}
