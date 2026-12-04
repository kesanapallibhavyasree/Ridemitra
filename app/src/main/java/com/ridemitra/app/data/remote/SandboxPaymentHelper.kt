package com.ridemitra.app.data.remote

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Computes HMAC-SHA256 signatures for the RideMitra backend's credential-free
 * SANDBOX payment gateway during development/testing. Never initiates real payments.
 */
object SandboxPaymentHelper {

    private const val DEV_SANDBOX_HMAC_KEY = "ridemitra-sandbox-hmac-dev-key"

    fun computePaymentSignature(gatewayOrderId: String, gatewayPaymentId: String): String {
        val payload = "$gatewayOrderId|$gatewayPaymentId"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(DEV_SANDBOX_HMAC_KEY.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val bytes = mac.doFinal(payload.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
