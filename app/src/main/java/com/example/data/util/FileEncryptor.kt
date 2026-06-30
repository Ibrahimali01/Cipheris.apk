package com.example.data.util

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object FileEncryptor {

    private const val DEFAULT_KEY = "CipherisSecureFiles_2026"

    /**
     * Reads a file from a Uri, encrypts its content using XOR with a security key,
     * and saves it to the secure private directory.
     * Returns the absolute path to the encrypted file.
     */
    fun encryptFile(context: Context, uriStr: String, customKey: String? = null): String? {
        val key = customKey?.ifEmpty { DEFAULT_KEY } ?: DEFAULT_KEY
        return try {
            val uri = Uri.parse(uriStr)
            val contentResolver = context.contentResolver
            
            // Get original file name
            var fileName = "file_${System.currentTimeMillis()}"
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1) {
                        fileName = cursor.getString(nameIndex)
                    }
                }
            }

            // Read original bytes
            val inputStream = contentResolver.openInputStream(uri) ?: return null
            val originalBytes = inputStream.readBytes()
            inputStream.close()

            // Encrypt using XOR
            val keyBytes = key.toByteArray(Charsets.UTF_8)
            val encryptedBytes = ByteArray(originalBytes.size)
            for (i in originalBytes.indices) {
                encryptedBytes[i] = (originalBytes[i].toInt() xor keyBytes[i % keyBytes.size].toInt()).toByte()
            }

            // Write to private storage
            val secureDir = File(context.filesDir, "cipheris_secure_files")
            if (!secureDir.exists()) {
                secureDir.mkdirs()
            }

            // Prevent naming collisions
            val uniqueFileName = "secured_${System.currentTimeMillis()}_$fileName"
            val encryptedFile = File(secureDir, uniqueFileName)
            
            val outputStream = FileOutputStream(encryptedFile)
            outputStream.write(encryptedBytes)
            outputStream.close()

            encryptedFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Reads an encrypted file, decrypts it, and saves it to a temp cache file.
     * Returns the absolute path to the decrypted temp file.
     */
    fun decryptFileToTemp(context: Context, encryptedPath: String, customKey: String? = null): String? {
        val key = customKey?.ifEmpty { DEFAULT_KEY } ?: DEFAULT_KEY
        return try {
            val encryptedFile = File(encryptedPath)
            if (!encryptedFile.exists()) return null

            // Read encrypted bytes
            val inputStream = FileInputStream(encryptedFile)
            val encryptedBytes = inputStream.readBytes()
            inputStream.close()

            // Decrypt using XOR
            val keyBytes = key.toByteArray(Charsets.UTF_8)
            val decryptedBytes = ByteArray(encryptedBytes.size)
            for (i in encryptedBytes.indices) {
                decryptedBytes[i] = (encryptedBytes[i].toInt() xor keyBytes[i % keyBytes.size].toInt()).toByte()
            }

            // Get original name component
            val originalName = encryptedFile.name.substringAfter("secured_", "temp_file")

            // Write to cache storage
            val cacheDir = context.cacheDir
            val tempFile = File(cacheDir, "decrypted_$originalName")
            
            val outputStream = FileOutputStream(tempFile)
            outputStream.write(decryptedBytes)
            outputStream.close()

            // Auto-delete temp file on VM exit
            tempFile.deleteOnExit()

            tempFile.absolutePath
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Tries to find an encrypted file in the secure directory that matches the given mediaName,
     * decrypts it, and returns the absolute path to the temp decrypted file.
     */
    fun findAndDecryptFileToTemp(context: Context, mediaName: String, customKey: String? = null): String? {
        val key = customKey?.ifEmpty { DEFAULT_KEY } ?: DEFAULT_KEY
        return try {
            val secureDir = File(context.filesDir, "cipheris_secure_files")
            if (!secureDir.exists()) return null

            // Find file that contains mediaName
            val matchedFile = secureDir.listFiles()?.find { file ->
                file.name.contains(mediaName) || file.name.substringAfter("secured_", "").contains(mediaName)
            } ?: return null

            decryptFileToTemp(context, matchedFile.absolutePath, key)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
