package com.pixnpunk.storage.index

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.security.MessageDigest

internal class GameFileIndexCache(
    private val dir: File
) {

    private companion object {
        const val VERSION = 1
    }

    private fun fileFor(key: String): File =
        File(
            dir,
            MessageDigest
                .getInstance("SHA-256")
                .digest(key.toByteArray())
                .joinToString("") { "%02x".format(it) } + ".idx"
        )

    fun read(key: String): Map<String, String>? =
        runCatching {
            DataInputStream(fileFor(key).inputStream().buffered()).use { input ->
                if (input.readInt() != VERSION || input.readUTF() != key) return null
                val count = input.readInt()
                buildMap(count) {
                    repeat(count) { put(input.readUTF(), input.readUTF()) }
                }
            }
        }.getOrNull()

    fun write(key: String, files: Map<String, String>) {
        val target = fileFor(key)
        val temp = File(dir, target.name + ".tmp")
        runCatching {
            dir.mkdirs()
            DataOutputStream(temp.outputStream().buffered()).use { output ->
                output.writeInt(VERSION)
                output.writeUTF(key)
                output.writeInt(files.size)
                files.forEach { (path, id) ->
                    output.writeUTF(path)
                    output.writeUTF(id)
                }
            }
            check(temp.renameTo(target))
        }.onFailure { temp.delete() }
    }

    fun delete(key: String) {
        fileFor(key).delete()
    }
}
