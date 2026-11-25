package com.examplecn.service

import com.examplecn.bundle.GitRebaseBundle
import com.intellij.openapi.components.Service
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.GZIPOutputStream

/**
 * Holds the two variants of a generated hotfix script:
 * [full] includes existence + SHA-256 integrity checks (best for saving to a file),
 * [clipboard] omits the if/verification blocks so it pastes cleanly into a terminal.
 */
data class HotfixScripts(val full: String, val clipboard: String)

/**
 * Service for generating Arthas hotfix scripts from .class files.
 * The payload is gzip-compressed then Base64-encoded to reduce size,
 * and verified with SHA-256 on the target host.
 */
@Service(Service.Level.PROJECT)
class ArthasHotfixService {

    fun generateHotfixScript(classFile: File): HotfixScripts {
        if (!classFile.exists()) {
            throw IllegalArgumentException("Class file does not exist: ${classFile.absolutePath}")
        }
        if (!classFile.isFile || classFile.extension != "class") {
            throw IllegalArgumentException("Not a valid .class file: ${classFile.name}")
        }

        val className = classFile.nameWithoutExtension
        val timestamp = System.currentTimeMillis()

        val classBytes = classFile.readBytes()
        val sha256 = sha256Hex(classBytes)
        val gzipped = gzip(classBytes)
        val base64Content = Base64.getMimeEncoder(76, "\n".toByteArray()).encodeToString(gzipped)

        return HotfixScripts(
            full = buildScript(className, timestamp, base64Content, sha256, classBytes.size, gzipped.size, verify = true),
            clipboard = buildScript(className, timestamp, base64Content, sha256, classBytes.size, gzipped.size, verify = false)
        )
    }

    private fun gzip(data: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(data) }
        return bos.toByteArray()
    }

    private fun sha256Hex(data: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(data)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun buildScript(
        className: String,
        timestamp: Long,
        base64Content: String,
        sha256: String,
        rawSize: Int,
        gzipSize: Int,
        verify: Boolean
    ): String {
        val d = '$'
        val sb = StringBuilder()
        val instant = java.time.Instant.ofEpochMilli(timestamp)

        sb.appendLine("#!/bin/bash")
        sb.appendLine("# ${GitRebaseBundle.message("arthas.script.header", className)}")
        sb.appendLine("# ${GitRebaseBundle.message("arthas.script.generated", instant)}")
        sb.appendLine("# ${GitRebaseBundle.message("arthas.script.payload", rawSize, gzipSize)}")
        sb.appendLine("#")
        sb.appendLine("# ${GitRebaseBundle.message("arthas.script.usage")}")
        sb.appendLine("#   ${GitRebaseBundle.message("arthas.script.usage.step1")}")
        sb.appendLine("#   ${GitRebaseBundle.message("arthas.script.usage.step2", className, timestamp)}")
        sb.appendLine("#   ${GitRebaseBundle.message("arthas.script.usage.step3")}")
        sb.appendLine()
        sb.appendLine("set -e")
        sb.appendLine()
        sb.appendLine("TEMP_DIR=\"/tmp\"")
        sb.appendLine("CLASS_NAME=\"$className\"")
        sb.appendLine("TIMESTAMP=\"$timestamp\"")
        if (verify) {
            sb.appendLine("EXPECTED_SHA256=\"$sha256\"")
        }
        sb.appendLine("GZ_FILE=\"${d}{TEMP_DIR}/${d}{CLASS_NAME}_${d}{TIMESTAMP}.class.gz\"")
        sb.appendLine("CLASS_FILE=\"${d}{TEMP_DIR}/${d}{CLASS_NAME}_${d}{TIMESTAMP}.class\"")
        sb.appendLine()
        sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.echo.header", "${d}CLASS_NAME")}\"")
        sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.echo.decoding", "${d}CLASS_FILE")}\"")
        sb.appendLine()
        sb.appendLine("# ${GitRebaseBundle.message("arthas.script.comment.decode")}")
        sb.appendLine("base64 -d << 'EOF_B64' > \"${d}GZ_FILE\"")
        sb.appendLine(base64Content)
        sb.appendLine("EOF_B64")
        sb.appendLine()
        sb.appendLine("gunzip -c \"${d}GZ_FILE\" > \"${d}CLASS_FILE\"")
        sb.appendLine()
        if (verify) {
            sb.appendLine("if [ ! -f \"${d}CLASS_FILE\" ]; then")
            sb.appendLine("    echo \"${GitRebaseBundle.message("arthas.script.error.create.failed")}\"")
            sb.appendLine("    exit 1")
            sb.appendLine("fi")
            sb.appendLine()
            sb.appendLine("# ${GitRebaseBundle.message("arthas.script.comment.verify")}")
            sb.appendLine("if command -v sha256sum >/dev/null 2>&1; then")
            sb.appendLine("    ACTUAL_SHA256=${d}(sha256sum \"${d}CLASS_FILE\" | awk '{print ${d}1}')")
            sb.appendLine("elif command -v shasum >/dev/null 2>&1; then")
            sb.appendLine("    ACTUAL_SHA256=${d}(shasum -a 256 \"${d}CLASS_FILE\" | awk '{print ${d}1}')")
            sb.appendLine("else")
            sb.appendLine("    ACTUAL_SHA256=\"\"")
            sb.appendLine("    echo \"${GitRebaseBundle.message("arthas.script.warn.no.sha")}\"")
            sb.appendLine("fi")
            sb.appendLine()
            sb.appendLine("if [ -n \"${d}ACTUAL_SHA256\" ] && [ \"${d}ACTUAL_SHA256\" != \"${d}EXPECTED_SHA256\" ]; then")
            sb.appendLine("    echo \"${GitRebaseBundle.message("arthas.script.error.sha.mismatch")}\"")
            sb.appendLine("    echo \"${GitRebaseBundle.message("arthas.script.error.expected", "${d}EXPECTED_SHA256")}\"")
            sb.appendLine("    echo \"${GitRebaseBundle.message("arthas.script.error.actual", "${d}ACTUAL_SHA256")}\"")
            sb.appendLine("    exit 1")
            sb.appendLine("fi")
            sb.appendLine()
            sb.appendLine("CLASS_SIZE=${d}(stat -f%z \"${d}CLASS_FILE\" 2>/dev/null || stat -c%s \"${d}CLASS_FILE\" 2>/dev/null)")
            sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.ready.verified", "${d}CLASS_SIZE")}\"")
        } else {
            sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.ready.simple", "${d}CLASS_FILE")}\"")
        }
        sb.appendLine("echo \"\"")
        sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.next.steps")}\"")
        sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.next.step1")}\"")
        sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.next.step2", "${d}CLASS_FILE")}\"")
        sb.appendLine("echo \"\"")
        sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.retransform.header")}\"")
        sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.retransform.command", "${d}CLASS_FILE")}\"")
        sb.appendLine("echo \"\"")
        sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.cleanup.header")}\"")
        sb.appendLine("echo \"${GitRebaseBundle.message("arthas.script.cleanup.command", "${d}GZ_FILE", "${d}CLASS_FILE")}\"")
        return sb.toString()
    }
}