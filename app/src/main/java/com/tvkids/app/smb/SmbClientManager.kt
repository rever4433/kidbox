package com.tvkids.app.smb

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2Dialect
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.protocol.commons.EnumWithValue
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.tvkids.app.data.db.MediaSourceEntity
import java.io.Closeable
import java.io.File
import java.io.FileOutputStream
import java.util.EnumSet
import java.util.concurrent.TimeUnit

data class SmbEntry(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val size: Long
)

class SmbFileHandle(
    private val client: SMBClient,
    private val connection: Connection,
    private val session: Session,
    private val share: DiskShare,
    val file: com.hierynomus.smbj.share.File,
    val fileSize: Long
) : Closeable {
    override fun close() {
        runCatching { file.close() }
        runCatching { share.close() }
        runCatching { session.close() }
        runCatching { connection.close() }
        runCatching { client.close() }
    }
}

object SmbClientManager {

    private fun buildConfig(isGuest: Boolean): SmbConfig {
        val builder = SmbConfig.builder()
            .withTimeout(15, TimeUnit.SECONDS)
            .withSoTimeout(20, TimeUnit.SECONDS)
            .withBufferSize(1024 * 1024)
            .withReadBufferSize(1024 * 1024)
            .withDfsEnabled(false)
            .withSigningRequired(false)
        if (isGuest) {
            // smbj 0.13.0 throws NPE in deriveKeys() on SMB 3.x when Guest sessionBaseKey is null.
            builder.withDialects(SMB2Dialect.SMB_2_1, SMB2Dialect.SMB_2_0_2)
        }
        return builder.build()
    }

    private fun authenticate(connection: Connection, source: MediaSourceEntity): Session {
        if (source.smbUsername.isNotBlank()) {
            return connection.authenticate(
                AuthenticationContext(
                    source.smbUsername,
                    source.smbPassword.toCharArray(),
                    source.smbDomain.ifBlank { null }
                )
            )
        }
        return try {
            connection.authenticate(AuthenticationContext.guest())
        } catch (guestErr: Exception) {
            try {
                connection.authenticate(AuthenticationContext.anonymous())
            } catch (_: Exception) {
                throw guestErr
            }
        }
    }

    fun normalizeSmbPath(path: String): String {
        return path.replace('/', '\\').trim('\\')
    }

    fun joinSmbPath(parent: String, child: String): String {
        val p = normalizeSmbPath(parent)
        val c = normalizeSmbPath(child)
        return when {
            p.isEmpty() -> c
            c.isEmpty() -> p
            else -> "$p\\$c"
        }
    }

    fun testConnection(source: MediaSourceEntity): Result<Int> {
        return runCatching {
            val client = SMBClient(buildConfig(source.smbUsername.isBlank()))
            client.use { c ->
                c.connect(source.smbHost.trim(), source.smbPort).use { conn ->
                    authenticate(conn, source).use { session ->
                        (session.connectShare(source.smbShare.trim()) as DiskShare).use { share ->
                            val target = normalizeSmbPath(source.smbPath)
                            val list = share.list(target)
                            list.count { it.fileName != "." && it.fileName != ".." }
                        }
                    }
                }
            }
        }
    }

    fun listEntries(source: MediaSourceEntity, relativePath: String): List<SmbEntry> {
        val client = SMBClient(buildConfig(source.smbUsername.isBlank()))
        client.use { c ->
            c.connect(source.smbHost.trim(), source.smbPort).use { conn ->
                authenticate(conn, source).use { session ->
                    (session.connectShare(source.smbShare.trim()) as DiskShare).use { share ->
                        val normalized = normalizeSmbPath(relativePath)
                        if (normalized.isNotEmpty() && !share.folderExists(normalized)) {
                            return emptyList()
                        }
                        return share.list(normalized)
                            .filter { it.fileName != "." && it.fileName != ".." && !it.fileName.startsWith(".") }
                            .map { info ->
                                val isDir = EnumWithValue.EnumUtils.isSet(
                                    info.fileAttributes,
                                    FileAttributes.FILE_ATTRIBUTE_DIRECTORY
                                )
                                SmbEntry(
                                    name = info.fileName,
                                    relativePath = joinSmbPath(normalized, info.fileName),
                                    isDirectory = isDir,
                                    size = info.endOfFile
                                )
                            }
                    }
                }
            }
        }
    }

    fun downloadSmallFile(source: MediaSourceEntity, relativePath: String, targetFile: File): Boolean {
        return runCatching {
            val client = SMBClient(buildConfig(source.smbUsername.isBlank()))
            client.use { c ->
                c.connect(source.smbHost.trim(), source.smbPort).use { conn ->
                    authenticate(conn, source).use { session ->
                        (session.connectShare(source.smbShare.trim()) as DiskShare).use { share ->
                            val normalized = normalizeSmbPath(relativePath)
                            share.openFile(
                                normalized,
                                EnumSet.of(AccessMask.GENERIC_READ),
                                null,
                                SMB2ShareAccess.ALL,
                                SMB2CreateDisposition.FILE_OPEN,
                                null
                            ).use { remoteFile ->
                                targetFile.parentFile?.mkdirs()
                                remoteFile.inputStream.use { input ->
                                    FileOutputStream(targetFile).use { output ->
                                        input.copyTo(output)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            targetFile.exists() && targetFile.length() > 0L
        }.getOrDefault(false)
    }

    fun openFileForRead(source: MediaSourceEntity, relativePath: String): SmbFileHandle {
        val client = SMBClient(buildConfig(source.smbUsername.isBlank()))
        try {
            val connection = client.connect(source.smbHost.trim(), source.smbPort)
            val session = authenticate(connection, source)
            val share = session.connectShare(source.smbShare.trim()) as DiskShare
            val normalized = normalizeSmbPath(relativePath)
            val file = share.openFile(
                normalized,
                EnumSet.of(AccessMask.GENERIC_READ),
                null,
                SMB2ShareAccess.ALL,
                SMB2CreateDisposition.FILE_OPEN,
                null
            )
            val size = file.fileInformation.standardInformation.endOfFile
            return SmbFileHandle(client, connection, session, share, file, size)
        } catch (t: Throwable) {
            runCatching { client.close() }
            throw t
        }
    }
}
