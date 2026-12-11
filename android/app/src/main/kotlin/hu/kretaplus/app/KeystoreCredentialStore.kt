package hu.kretaplus.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import hu.kretaplus.kit.CredentialStore
import hu.kretaplus.kit.Credentials
import hu.kretaplus.kit.KretaJson
import hu.kretaplus.kit.TokenSet
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Credentials and tokens encrypted with an AES-GCM key that never leaves the Android Keystore
 * (hardware-backed where the phone has it). Files live in the app's private storage and are
 * excluded from backups (see AndroidManifest / data_extraction_rules).
 */
class KeystoreCredentialStore(context: Context) : CredentialStore {
    private val dir = File(context.noBackupFilesDir, "secure").apply { mkdirs() }
    private val alias = "kretaplus.credentials.v1"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    @Synchronized private fun write(name: String, plain: String) {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val out = c.iv + c.doFinal(plain.toByteArray(Charsets.UTF_8))
        val f = File(dir, name)
        val tmp = File(dir, "$name.tmp")
        tmp.writeBytes(out)
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    @Synchronized private fun read(name: String): String? {
        val f = File(dir, name)
        if (!f.exists()) return null
        return runCatching {
            val all = f.readBytes()
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, all.copyOfRange(0, 12)))
            String(c.doFinal(all, 12, all.size - 12), Charsets.UTF_8)
        }.getOrNull()
    }

    private fun safe(account: String) = account.filter { it.isLetterOrDigit() || it == '-' }

    override fun loadCredentials(account: String): Credentials? =
        read("${safe(account)}.creds")?.let { runCatching { KretaJson.decodeFromString(Credentials.serializer(), it) }.getOrNull() }

    override fun saveCredentials(c: Credentials, account: String) = write("${safe(account)}.creds", KretaJson.encodeToString(Credentials.serializer(), c))

    override fun loadTokens(account: String): TokenSet? =
        read("${safe(account)}.tokens")?.let { runCatching { KretaJson.decodeFromString(TokenSet.serializer(), it) }.getOrNull() }

    override fun saveTokens(t: TokenSet, account: String) = write("${safe(account)}.tokens", KretaJson.encodeToString(TokenSet.serializer(), t))

    override fun deleteTokens(account: String) { File(dir, "${safe(account)}.tokens").delete() }

    override fun deleteAll(account: String) {
        File(dir, "${safe(account)}.tokens").delete()
        File(dir, "${safe(account)}.creds").delete()
    }
}
