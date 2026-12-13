package com.coachingcenter.app.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey

/** HMAC-SHA256 with a key that never leaves the Android Keystore. Used to detect edited license data. */
class SecureSigner(private val alias: String = "cc_license_hmac") {

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN).build())
        return gen.generateKey()
    }

    fun sign(data: String): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(key())
        return Crypto.hex(mac.doFinal(data.toByteArray(Charsets.UTF_8)))
    }
}
