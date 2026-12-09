/*
 * Based on the MediaSender module by Hehee (CC BY-NC-SA 4.0), included in StarLight with the author's permission.
 */

package dev.mooner.starlight.media.media

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

/** Turns sources into files that can be shared: downloads, decodes, copies or reuses cached files. */
class MediaPreparer(
    private val cache: MediaCache,
    private val downloader: Downloader,
    private val clock: () -> Long = System::currentTimeMillis,
) {

    data class Options(
        val useCache: Boolean,
        val timeoutMillis: Int,
        val maxBytes: Long,
        val headers: Map<String, String> = emptyMap(),
    )

    /** A file to share. Files in a send's [WorkDir] are deleted after it; others (cached, local) are kept. */
    data class Prepared(val file: File, val mime: String)

    class PrepareException(message: String) : IOException(message)

    /** The directory of one send, which hands out names that don't collide. */
    class WorkDir(val dir: File) {

        private val taken: MutableSet<String> = hashSetOf()

        @Synchronized
        fun reserve(name: String): File {
            dir.mkdirs()
            val ext = name.substringAfterLast('.', "")
            val base = if (ext.isEmpty()) name else name.dropLast(ext.length + 1)
            var candidate = name
            var n = 1
            while (!taken.add(candidate.lowercase()) || dir.resolve(candidate).exists()) {
                candidate = if (ext.isEmpty()) "$base ($n)" else "$base ($n).$ext"
                n++
            }
            return dir.resolve(candidate)
        }

        fun newTempFile(): File {
            dir.mkdirs()
            return File.createTempFile("download-", ".part", dir)
        }
    }

    /**
     * @param name the name to send the file under (an extension is added), or null to keep the source's own.
     * @param ordinal numbers files of one send in generated names.
     */
    fun prepare(source: MediaSource, name: String?, work: WorkDir, options: Options, ordinal: Int): Prepared =
        when (source) {
            is MediaSource.Local  -> prepareLocal(source.file, name, work)
            is MediaSource.Remote -> prepareRemote(source.url, name, work, options, ordinal)
            is MediaSource.Bytes  -> prepareBytes(source.bytes, source.mimeHint, name, work, options, ordinal)
            is MediaSource.Image  -> prepareBytes(compress(source.bitmap), "image/png", name, work, options, ordinal)
        }

    private fun prepareLocal(file: File, name: String?, work: WorkDir): Prepared {
        if (!file.isFile)
            throw PrepareException(if (file.isDirectory) "Not a file: ${file.path}" else "File not found: ${file.path}")
        if (!file.canRead())
            throw PrepareException("File is not readable (storage permission?): ${file.path}")
        val header = FileTypes.readHeader(file)
        val ext = FileTypes.resolveExtension(FileTypes.sniff(header), listOf(FileTypes.extensionOfName(file.name)), header)
        val mime = FileTypes.mimeOf(ext)
        // Shared in place; the sender copies it if StarLight's FileProvider can't serve its directory.
        if (name == null)
            return Prepared(file, mime)
        // Keep an extension this plugin doesn't know (such as .apk) rather than the guessed one.
        val ownExt = file.extension.lowercase().takeIf { it.isNotEmpty() && it.length <= 10 && it !in FileTypes.MIME_BY_EXT }
        val target = work.reserve(replaceExtension(name, ownExt ?: ext))
        linkOrCopy(file, target)
        return Prepared(target, mime)
    }

    private fun prepareRemote(url: String, name: String?, work: WorkDir, options: Options, ordinal: Int): Prepared {
        if (options.useCache) {
            val key = MediaCache.keyForUrl(url)
            val hit = cache.lookup(key) ?: run {
                val temp = cache.newTempFile()
                val (_, ext) = download(url, temp, options)
                cache.store(key, temp, ext, FileTypes.mimeOf(ext), source = url)
            }
            return fromCache(hit, name, work)
        }

        val temp = work.newTempFile()
        val (result, ext) = download(url, temp, options)
        val fileName = name
            ?: FileTypes.fileNameOfContentDisposition(result.contentDisposition)
            ?: FileTypes.fileNameOfUrl(result.url)
            ?: FileTypes.fileNameOfUrl(url)
            ?: generatedName(ordinal)
        val target = work.reserve(replaceExtension(fileName, ext))
        moveTo(temp, target)
        return Prepared(target, FileTypes.mimeOf(ext))
    }

    private fun prepareBytes(bytes: ByteArray, mimeHint: String?, name: String?, work: WorkDir, options: Options, ordinal: Int): Prepared {
        if (bytes.isEmpty())
            throw PrepareException("No data to send (0 bytes)")
        if (bytes.size > options.maxBytes)
            throw PrepareException("Data is larger than the limit (${bytes.size} bytes, limit ${options.maxBytes})")
        val header = bytes.copyOf(minOf(bytes.size, FileTypes.HEADER_BYTES))
        val ext = FileTypes.resolveExtension(FileTypes.sniff(header), listOf(FileTypes.extensionOfMime(mimeHint)), header)
        if (options.useCache) {
            val key = MediaCache.keyForBytes(bytes)
            val hit = cache.lookup(key) ?: run {
                val temp = cache.newTempFile()
                try {
                    temp.writeBytes(bytes)
                } catch (e: Throwable) {
                    temp.delete()
                    throw e
                }
                cache.store(key, temp, ext, FileTypes.mimeOf(ext))
            }
            return fromCache(hit, name, work)
        }
        val target = work.reserve(replaceExtension(name ?: generatedName(ordinal), ext))
        target.writeBytes(bytes)
        return Prepared(target, FileTypes.mimeOf(ext))
    }

    /** The cached file itself, or a copy under [name]. */
    private fun fromCache(hit: MediaCache.Hit, name: String?, work: WorkDir): Prepared {
        if (name == null)
            return Prepared(hit.file, hit.entry.mime)
        val target = work.reserve(replaceExtension(name, hit.entry.ext))
        linkOrCopy(hit.file, target)
        return Prepared(target, hit.entry.mime)
    }

    /**
     * Downloads [url] into [temp] and picks its extension. [temp] is deleted if either fails, also when the download is
     * refused as not the file [url] names, so nothing refused is kept or cached.
     */
    private fun download(url: String, temp: File, options: Options): Pair<Downloader.Result, String> =
        try {
            val result = downloader.download(url, temp, options.timeoutMillis, options.headers, options.maxBytes)
            result to remoteExtension(url, result)
        } catch (e: Throwable) {
            temp.delete()
            throw e
        }

    /**
     * The extension of a download: what its data is, narrowed by what the URL, the server's file name and its type say.
     *
     * Servers answer some requests for a file with something else and status 200: an error, login or hotlink
     * protection page, or nothing at all. Sent under the URL's extension, that would be reported as sent. So data no
     * signature recognizes is refused when it is empty, a web page (unless the URL or the server's file name names a
     * text file such as `.html` or `.txt`), or text named as an image, a video or a sound.
     */
    private fun remoteExtension(url: String, result: Downloader.Result): String {
        val header = FileTypes.readHeader(result.file)
        if (header.isEmpty())
            throw PrepareException("Got no data (0 bytes): ${result.url}")
        val ofUrl = FileTypes.extensionOfUrl(url)
        val ofServerName = FileTypes.extensionOfName(FileTypes.fileNameOfContentDisposition(result.contentDisposition))
        // What the file is named as, also where a redirect led; the server's type of what it sent comes last.
        val named = listOf(ofUrl, FileTypes.extensionOfUrl(result.url), ofServerName)
        val match = FileTypes.sniff(header)
        if (match == null)
            refuseOtherContent(header, named.filterNotNull(), listOfNotNull(ofUrl, ofServerName), result)
        return FileTypes.resolveExtension(match, named + FileTypes.extensionOfMime(result.contentType), header)
    }

    /**
     * Refuses data with no known signature that can't be the file it is [named] as; see [remoteExtension]. [requested]
     * leaves out where a redirect led, which for a login or error page is often a `.html` page.
     */
    private fun refuseOtherContent(header: ByteArray, named: List<String>, requested: List<String>, result: Downloader.Result) {
        val type = result.contentType?.let { " ($it)" }.orEmpty()
        // A text file asked for as one, as .html or .txt, may hold markup.
        if (FileTypes.looksLikeHtml(header, result.contentType) && requested.none { FileTypes.mimeOf(it).startsWith("text/") })
            throw PrepareException(
                "Got a web page$type instead of a file, such as an error, login or hotlink protection page " +
                    "(the headers option can send a Referer or cookies): ${result.url}"
            )
        // The extension it would be sent under.
        val claimed = named.firstOrNull()
        if (claimed != null && FileTypes.namesMedia(claimed) && FileTypes.looksLikeText(header))
            throw PrepareException("Got text$type instead of a $claimed file: ${result.url}")
    }

    private fun generatedName(ordinal: Int): String =
        "${clock()}_$ordinal"

    private fun compress(bitmap: Bitmap): ByteArray {
        if (bitmap.isRecycled)
            throw PrepareException("Bitmap is recycled")
        val out = ByteArrayOutputStream()
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out))
            throw PrepareException("Failed to encode the bitmap")
        return out.toByteArray()
    }

    companion object {

        /** [name] with the extension [ext]: a known extension it has is replaced, so `a.jpg` becomes `a.png`. */
        fun replaceExtension(name: String, ext: String): String {
            val own = FileTypes.extensionOfName(name)
            val base = if (own != null && own != ext.lowercase()) name.dropLast(own.length + 1) else name
            return FileTypes.withExtension(base, ext)
        }

        /** A hard link where the file system allows it (no copy), a copy otherwise. */
        fun linkOrCopy(src: File, dst: File) {
            dst.delete()
            try {
                android.system.Os.link(src.path, dst.path)
            } catch (_: Throwable) {
            }
            if (!dst.isFile || dst.length() != src.length())
                src.copyTo(dst, overwrite = true)
        }

        fun moveTo(src: File, dst: File) {
            dst.delete()
            if (!src.renameTo(dst)) {
                src.copyTo(dst, overwrite = true)
                src.delete()
            }
        }
    }
}
