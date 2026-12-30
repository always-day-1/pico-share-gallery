package com.yky.pico.gallery.media

import java.io.InputStream
import java.nio.charset.StandardCharsets
import java.util.Locale

data class SpatialDetectionResult(
    val spatialFormat: SpatialFormat = SpatialFormat.NONE,
    val isHdr: Boolean = false,
    val isScreenRecord: Boolean = false,
    val isScreenshot: Boolean = false,
    val diagnosticTags: List<String> = emptyList()
)

/**
 * Pure Kotlin header-only spatial media detector (reads <= 64 KB, O(1) memory, zero OOM).
 *
 * Inspects ISOBMFF boxes (`ftyp`, `meta`, `iref`, `iprp`, `ipco`, `stvi`, `moov`, `trak`,
 * `mdia`, `minf`, `stbl`, `stsd`, `lhvC`, `vexu`, `st3d`, `sv3d`, `colr`), embedded XMP
 * `GPano` tags, and PICO OS 6 path/filename conventions.
 */
object SpatialMediaDetector {

    const val MAX_HEADER_BYTES: Int = 64 * 1024

    private val CONTAINER_BOXES = setOf(
        "moov", "trak", "mdia", "minf", "stbl", "edts", "dinf",
        "udta", "iprp", "ipco", "strk", "tref", "mvex"
    )

    private val FULL_BOX_CONTAINERS = setOf("meta")

    private val SAMPLE_ENTRY_BOXES = setOf(
        "hvc1", "hev1", "avc1", "avc3", "av01", "mp4v", "dvh1", "dvhe"
    )

    fun detect(
        inputStream: InputStream?,
        displayName: String,
        relativePath: String,
        mimeType: String,
        mediaType: MediaType
    ): SpatialDetectionResult {
        val header = inputStream?.use { readHeaderBytes(it, MAX_HEADER_BYTES) } ?: ByteArray(0)
        return detectFromBytes(
            header = header,
            displayName = displayName,
            relativePath = relativePath,
            mimeType = mimeType,
            mediaType = mediaType
        )
    }

    fun detectFromBytes(
        header: ByteArray,
        displayName: String,
        relativePath: String,
        mimeType: String,
        mediaType: MediaType
    ): SpatialDetectionResult {
        val tags = LinkedHashSet<String>()
        val boxScan = if (header.size >= 8) scanIsoBmff(header) else IsoBmffScan()
        tags.addAll(boxScan.foundBoxes)

        val asciiText = if (header.isNotEmpty()) {
            String(header, StandardCharsets.ISO_8859_1)
        } else {
            ""
        }

        val hasGpanoXmp = asciiText.contains("GPano:UsePanoramaViewer", ignoreCase = true) ||
            asciiText.contains("GPano:ProjectionType", ignoreCase = true) ||
            asciiText.contains("http://ns.google.com/photos/1.0/panorama/", ignoreCase = true)
        if (hasGpanoXmp) {
            tags.add("XMP:GPano")
        }

        val hasSphericalXml = asciiText.contains("GSpherical:Spherical", ignoreCase = true) ||
            asciiText.contains("GSpherical:StereoMode", ignoreCase = true)
        if (hasSphericalXml) {
            tags.add("XMP:GSpherical")
        }

        val lowerName = displayName.lowercase(Locale.US)
        val lowerPath = relativePath.lowercase(Locale.US)
        val combinedPath = "$lowerPath/$lowerName"

        val isScreenRecord = mediaType == MediaType.VIDEO && (
            combinedPath.contains("screenrecord") ||
                combinedPath.contains("screen_record") ||
                combinedPath.contains("screen-record") ||
                combinedPath.contains("/recordings") ||
                combinedPath.contains("pico/video/record") ||
                lowerName.startsWith("record_") ||
                lowerName.startsWith("screenrecord") ||
                lowerName.startsWith("pico_rec")
            )
        if (isScreenRecord) tags.add("Path:ScreenRecord")

        val isScreenshot = mediaType == MediaType.PHOTO && (
            combinedPath.contains("screenshot") ||
                combinedPath.contains("screen_shot") ||
                lowerName.startsWith("screenshot") ||
                lowerName.startsWith("pico_shot")
            )
        if (isScreenshot) tags.add("Path:Screenshot")

        val isHeifBrand = boxScan.brands.any {
            it in setOf("heic", "heix", "hevc", "mif1", "msf1", "heim", "heis")
        } || mimeType.contains("heic", ignoreCase = true) ||
            mimeType.contains("heif", ignoreCase = true) ||
            lowerName.endsWith(".heic") ||
            lowerName.endsWith(".heif")

        val hasHeicSpatialSignal = isHeifBrand && (
            boxScan.hasStvi ||
                (boxScan.hasIref && (boxScan.hasStereoIref || boxScan.hasStereoTag)) ||
                boxScan.hasVexu
            )

        val hasMvHevcSignal = boxScan.hasLhvc || boxScan.hasVexu || boxScan.hasSt3d
        val hasPanoramaBox = boxScan.hasSv3d || hasGpanoXmp || hasSphericalXml

        val hasSpatialNameHint = lowerName.contains("spatial") ||
            lowerName.contains("_3d") ||
            lowerName.contains("-3d") ||
            lowerName.contains("mvhevc") ||
            lowerName.contains("_sbs") ||
            lowerPath.contains("spatial")

        val hasPanoNameHint = lowerName.contains("360") ||
            lowerName.contains("pano") ||
            lowerName.contains("vr360") ||
            lowerPath.contains("panorama") ||
            lowerPath.contains("360")

        val spatialFormat = when {
            mediaType == MediaType.PHOTO && (hasHeicSpatialSignal || hasSpatialNameHint) -> {
                if (hasSpatialNameHint && !hasHeicSpatialSignal) tags.add("Hint:SpatialPhoto")
                SpatialFormat.SPATIAL_PHOTO
            }
            mediaType == MediaType.VIDEO && (hasMvHevcSignal || hasSpatialNameHint) -> {
                if (hasSpatialNameHint && !hasMvHevcSignal) tags.add("Hint:SpatialVideo")
                SpatialFormat.SPATIAL_VIDEO
            }
            hasPanoramaBox || hasPanoNameHint -> {
                if (hasPanoNameHint && !hasPanoramaBox) tags.add("Hint:Panorama360")
                SpatialFormat.PANORAMA_360
            }
            else -> SpatialFormat.NONE
        }

        val isHdr = boxScan.isHdr ||
            lowerName.contains("_hdr") ||
            lowerName.contains("hdr10") ||
            lowerName.contains("hlg")
        if (isHdr && !boxScan.isHdr) tags.add("Hint:HDR")

        return SpatialDetectionResult(
            spatialFormat = spatialFormat,
            isHdr = isHdr,
            isScreenRecord = isScreenRecord,
            isScreenshot = isScreenshot,
            diagnosticTags = tags.toList()
        )
    }

    private fun readHeaderBytes(input: InputStream, maxBytes: Int): ByteArray {
        val buffer = ByteArray(maxBytes)
        var total = 0
        while (total < maxBytes) {
            val read = input.read(buffer, total, maxBytes - total)
            if (read <= 0) break
            total += read
        }
        return if (total == maxBytes) buffer else buffer.copyOf(total)
    }

    private data class IsoBmffScan(
        val brands: MutableSet<String> = LinkedHashSet(),
        val foundBoxes: MutableSet<String> = LinkedHashSet(),
        var hasStvi: Boolean = false,
        var hasIref: Boolean = false,
        var hasStereoIref: Boolean = false,
        var hasStereoTag: Boolean = false,
        var hasLhvc: Boolean = false,
        var hasVexu: Boolean = false,
        var hasSt3d: Boolean = false,
        var hasSv3d: Boolean = false,
        var isHdr: Boolean = false
    )

    private fun scanIsoBmff(data: ByteArray): IsoBmffScan {
        val scan = IsoBmffScan()
        walkBoxes(data, 0, data.size, 0, scan)
        // Secondary raw-signature fallback for truncated container boxes past 64KB
        val raw = String(data, StandardCharsets.ISO_8859_1)
        if (!scan.hasLhvc && raw.contains("lhvC")) {
            scan.hasLhvc = true
            scan.foundBoxes.add("ISOBMFF:lhvC")
        }
        if (!scan.hasVexu && raw.contains("vexu")) {
            scan.hasVexu = true
            scan.foundBoxes.add("ISOBMFF:vexu")
        }
        if (!scan.hasStvi && raw.contains("stvi")) {
            scan.hasStvi = true
            scan.foundBoxes.add("ISOBMFF:stvi")
        }
        if (!scan.hasSt3d && raw.contains("st3d")) {
            scan.hasSt3d = true
            scan.foundBoxes.add("ISOBMFF:st3d")
        }
        if (!scan.hasSv3d && raw.contains("sv3d")) {
            scan.hasSv3d = true
            scan.foundBoxes.add("ISOBMFF:sv3d")
        }
        if (raw.contains("stri") && raw.contains("hero")) {
            scan.hasStereoTag = true
            scan.foundBoxes.add("ISOBMFF:stri+hero")
        }
        return scan
    }

    private fun walkBoxes(
        data: ByteArray,
        start: Int,
        end: Int,
        depth: Int,
        scan: IsoBmffScan
    ) {
        if (depth > 10 || start >= end) return
        var offset = start
        while (offset + 8 <= end) {
            val size32 = readUInt32(data, offset)
            val type = readFourCc(data, offset + 4)
            if (!isPrintableFourCc(type)) break

            var headerLen = 8
            val boxSize: Long = when (size32) {
                0L -> (end - offset).toLong()
                1L -> {
                    if (offset + 16 > end) return
                    headerLen = 16
                    readUInt64(data, offset + 8)
                }
                else -> size32
            }
            if (boxSize < headerLen) break

            val boxEnd = minOf(end.toLong(), offset.toLong() + boxSize).toInt()
            val payloadStart = offset + headerLen

            when (type) {
                "ftyp" -> parseFtyp(data, payloadStart, boxEnd, scan)
                "stvi" -> {
                    scan.hasStvi = true
                    scan.foundBoxes.add("ISOBMFF:stvi")
                }
                "iref" -> {
                    scan.hasIref = true
                    scan.foundBoxes.add("ISOBMFF:iref")
                    // FullBox: 4 bytes version+flags, then child reference boxes (cdsc, dimg, auxl, ster)
                    if (payloadStart + 4 < boxEnd) {
                        inspectIrefPayload(data, payloadStart + 4, boxEnd, scan)
                    }
                }
                "lhvC" -> {
                    scan.hasLhvc = true
                    scan.foundBoxes.add("ISOBMFF:lhvC")
                }
                "vexu" -> {
                    scan.hasVexu = true
                    scan.foundBoxes.add("ISOBMFF:vexu")
                    walkBoxes(data, payloadStart, boxEnd, depth + 1, scan)
                }
                "st3d" -> {
                    scan.hasSt3d = true
                    scan.foundBoxes.add("ISOBMFF:st3d")
                }
                "sv3d" -> {
                    scan.hasSv3d = true
                    scan.foundBoxes.add("ISOBMFF:sv3d")
                }
                "colr" -> parseColr(data, payloadStart, boxEnd, scan)
                "stsd" -> {
                    // FullBox (4 bytes) + entry_count (4 bytes)
                    if (payloadStart + 8 < boxEnd) {
                        walkBoxes(data, payloadStart + 8, boxEnd, depth + 1, scan)
                    }
                }
                else -> {
                    when {
                        type in FULL_BOX_CONTAINERS -> {
                            if (payloadStart + 4 < boxEnd) {
                                walkBoxes(data, payloadStart + 4, boxEnd, depth + 1, scan)
                            }
                        }
                        type in CONTAINER_BOXES -> {
                            walkBoxes(data, payloadStart, boxEnd, depth + 1, scan)
                        }
                        type in SAMPLE_ENTRY_BOXES -> {
                            // VisualSampleEntry fixed fields = 78 bytes before child boxes
                            if (payloadStart + 78 < boxEnd) {
                                walkBoxes(data, payloadStart + 78, boxEnd, depth + 1, scan)
                            }
                        }
                    }
                }
            }

            if (boxEnd <= offset) break
            offset = boxEnd
        }
    }

    private fun parseFtyp(data: ByteArray, start: Int, end: Int, scan: IsoBmffScan) {
        if (start + 8 > end) return
        val majorBrand = readFourCc(data, start)
        scan.brands.add(majorBrand)
        scan.foundBoxes.add("ftyp:$majorBrand")
        var pos = start + 8 // skip minor_version (4 bytes)
        while (pos + 4 <= end) {
            val brand = readFourCc(data, pos)
            if (isPrintableFourCc(brand)) {
                scan.brands.add(brand)
            }
            pos += 4
        }
    }

    private fun inspectIrefPayload(data: ByteArray, start: Int, end: Int, scan: IsoBmffScan) {
        var pos = start
        while (pos + 8 <= end) {
            val size = readUInt32(data, pos).toInt()
            val refType = readFourCc(data, pos + 4)
            if (size < 8 || !isPrintableFourCc(refType)) break
            if (refType in setOf("ster", "altr", "cdsc", "auxl", "dimg")) {
                scan.foundBoxes.add("iref:$refType")
                if (refType in setOf("ster", "altr", "dimg")) {
                    scan.hasStereoIref = true
                }
            }
            pos += size
        }
    }

    private fun parseColr(data: ByteArray, start: Int, end: Int, scan: IsoBmffScan) {
        // nclx: 4 bytes type + 2 bytes colour_primaries + 2 bytes transfer_characteristics + 2 bytes matrix_coefficients
        if (start + 10 > end) return
        val colorType = readFourCc(data, start)
        if (colorType == "nclx" || colorType == "nclc") {
            val transfer = ((data[start + 6].toInt() and 0xFF) shl 8) or (data[start + 7].toInt() and 0xFF)
            // 16 = SMPTE ST 2084 (PQ / HDR10), 18 = ARIB STD-B67 (HLG)
            if (transfer == 16 || transfer == 18) {
                scan.isHdr = true
                scan.foundBoxes.add(if (transfer == 16) "HDR:PQ" else "HDR:HLG")
            }
        }
    }

    private fun readUInt32(data: ByteArray, offset: Int): Long {
        return ((data[offset].toLong() and 0xFF) shl 24) or
            ((data[offset + 1].toLong() and 0xFF) shl 16) or
            ((data[offset + 2].toLong() and 0xFF) shl 8) or
            (data[offset + 3].toLong() and 0xFF)
    }

    private fun readUInt64(data: ByteArray, offset: Int): Long {
        return (readUInt32(data, offset) shl 32) or readUInt32(data, offset + 4)
    }

    private fun readFourCc(data: ByteArray, offset: Int): String {
        return String(data, offset, 4, StandardCharsets.ISO_8859_1)
    }

    private fun isPrintableFourCc(fourCc: String): Boolean {
        return fourCc.length == 4 && fourCc.all { it.code in 0x20..0x7E }
    }
}
