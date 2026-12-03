package com.aihub.app

import java.io.File
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object Crypto {
    private fun key(pass: CharArray, salt: ByteArray) = SecretKeySpec(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pass, salt, 120_000, 256)).encoded, "AES")

    fun encrypt(text: String, pass: CharArray): ByteArray {
        val rnd = SecureRandom()
        val salt = ByteArray(16).also { rnd.nextBytes(it) }
        val iv = ByteArray(12).also { rnd.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
        return salt + iv + c.doFinal(text.toByteArray())
    }

    fun decrypt(data: ByteArray, pass: CharArray): String {
        val salt = data.copyOfRange(0, 16)
        val iv = data.copyOfRange(16, 28)
        val ct = data.copyOfRange(28, data.size)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key(pass, salt), GCMParameterSpec(128, iv))
        return String(c.doFinal(ct))
    }
}

/** تعديل آمن: يبدّل نصًا واحدًا فقط بعد أخذ نسخة احتياطية */
object SafeEdit {
    fun replace(file: File, old: String, new: String): Result<File> = runCatching {
        val src = file.readText()
        val i = src.indexOf(old)
        require(i >= 0) { "النص القديم غير موجود" }
        require(src.indexOf(old, i + 1) < 0) { "النص القديم مكرر، أضف سياقًا أكثر" }
        val dir = File(file.parentFile, ".aihub_backups").apply { mkdirs() }
        val b = File(dir, "${file.name}.${System.currentTimeMillis()}.bak")
        file.copyTo(b)
        file.writeText(src.replaceRange(i, i + old.length, new))
        b
    }
    fun restore(backup: File, target: File) { backup.copyTo(target, overwrite = true) }
}
