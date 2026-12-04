package app.sagasu.namepack

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.security.auth.x500.X500Principal

/**
 * The key that signs the "Sagasu names" helper app. It is made on the phone, in the Android
 * keystore, and never leaves it. Android only installs an update signed with the same key, so
 * the key is kept for as long as Sagasu is installed.
 */
internal object NamePackKey {
    private const val ALIAS = "sagasu-names-signing"

    @Synchronized
    fun get(): Pair<PrivateKey, X509Certificate> {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!store.containsAlias(ALIAS)) {
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore").apply {
                initialize(
                    KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                        .setKeySize(2048)
                        .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                        .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                        .setCertificateSubject(X500Principal("CN=Sagasu names"))
                        .setCertificateSerialNumber(BigInteger.ONE)
                        .build(),
                )
            }.generateKeyPair()
        }
        val key = store.getKey(ALIAS, null) as PrivateKey
        val certificate = store.getCertificate(ALIAS) as X509Certificate
        return key to certificate
    }
}
