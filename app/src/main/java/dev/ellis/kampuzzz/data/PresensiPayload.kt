package dev.ellis.kampuzzz.data

/**
 * The presensi QR contains KODE::KODE. The web client applies this rule before it sends a token
 * request. The payload must have at least two parts. Neither part can be blank. Extra parts are
 * ignored.
 */
object PresensiPayload {
    fun isValid(payload: String): Boolean {
        val parts = payload.split("::")
        return parts.size >= 2 && parts[0].isNotBlank() && parts[1].isNotBlank()
    }
}
