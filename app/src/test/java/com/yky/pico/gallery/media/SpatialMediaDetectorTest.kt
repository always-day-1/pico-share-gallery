package com.yky.pico.gallery.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.StandardCharsets

class SpatialMediaDetectorTest {

    private fun box(type: String, payload: ByteArray): ByteArray {
        val total = 8 + payload.size
        return ByteBuffer.allocate(total).apply {
            putInt(total)
            put(type.toByteArray(StandardCharsets.ISO_8859_1))
            put(payload)
        }.array()
    }

    private fun fullBox(type: String, payload: ByteArray): ByteArray {
        val wrapped = ByteArray(4 + payload.size)
        System.arraycopy(payload, 0, wrapped, 4, payload.size)
        return box(type, wrapped)
    }

    private fun concat(vararg arrays: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        arrays.forEach { out.write(it) }
        return out.toByteArray()
    }

    @Test
    fun detectsHeicSpatialPhotoViaStviAndIrefBoxes() {
        val ftyp = box("ftyp", "heic\u0000\u0000\u0000\u0000mif1heic".toByteArray(StandardCharsets.ISO_8859_1))
        val stvi = box("stvi", byteArrayOf(0, 0, 0, 0, 0, 1))
        val ipco = box("ipco", stvi)
        val iprp = box("iprp", ipco)
        val dimg = box("dimg", byteArrayOf(0, 1, 0, 2))
        val iref = fullBox("iref", dimg)
        val meta = fullBox("meta", concat(iprp, iref))
        val data = concat(ftyp, meta)

        val result = SpatialMediaDetector.detectFromBytes(
            header = data,
            displayName = "IMG_20261229_102030.heic",
            relativePath = "DCIM/Camera/",
            mimeType = "image/heic",
            mediaType = MediaType.PHOTO
        )

        assertEquals(SpatialFormat.SPATIAL_PHOTO, result.spatialFormat)
        assertTrue(result.diagnosticTags.contains("ISOBMFF:stvi"))
        assertTrue(result.diagnosticTags.contains("ISOBMFF:iref"))
    }

    @Test
    fun detectsMvHevcSpatialVideoAndHdrPqColorBox() {
        val ftyp = box("ftyp", "mp42\u0000\u0000\u0000\u0000isommp42".toByteArray(StandardCharsets.ISO_8859_1))
        val lhvc = box("lhvC", byteArrayOf(1, 2, 3, 4))
        val vexu = box("vexu", box("stri", byteArrayOf(0, 0, 0, 3)))
        // colr nclx: primaries=9 (BT.2020), transfer=16 (PQ HDR10), matrix=9
        val colrPayload = byteArrayOf(
            'n'.code.toByte(), 'c'.code.toByte(), 'l'.code.toByte(), 'x'.code.toByte(),
            0, 9, 0, 16, 0, 9, 0
        )
        val colr = box("colr", colrPayload)
        val visualEntryPrefix = ByteArray(78)
        val hvc1 = box("hvc1", concat(visualEntryPrefix, lhvc, vexu, colr))
        val stsdPayload = concat(ByteArray(4), byteArrayOf(0, 0, 0, 1), hvc1)
        val moov = box(
            "moov",
            box("trak", box("mdia", box("minf", box("stbl", box("stsd", stsdPayload)))))
        )
        val data = concat(ftyp, moov)

        val result = SpatialMediaDetector.detectFromBytes(
            header = data,
            displayName = "VID_20261229_213000.mp4",
            relativePath = "DCIM/PICO/",
            mimeType = "video/mp4",
            mediaType = MediaType.VIDEO
        )

        assertEquals(SpatialFormat.SPATIAL_VIDEO, result.spatialFormat)
        assertTrue(result.isHdr)
        assertTrue(result.diagnosticTags.contains("ISOBMFF:lhvC"))
        assertTrue(result.diagnosticTags.contains("ISOBMFF:vexu"))
        assertTrue(result.diagnosticTags.contains("HDR:PQ"))
    }

    @Test
    fun detects360PanoramaViaGpanoXmpMetadata() {
        val xmp = """
            <?xpacket begin="" id="W5M0MpCehiHzreSzNTczkc9d"?>
            <x:xmpmeta xmlns:x="adobe:ns:meta/">
              <rdf:RDF xmlns:GPano="http://ns.google.com/photos/1.0/panorama/">
                <rdf:Description GPano:UsePanoramaViewer="True" GPano:ProjectionType="equirectangular"/>
              </rdf:RDF>
            </x:xmpmeta>
        """.trimIndent().toByteArray(StandardCharsets.UTF_8)
        val jpegHeader = concat(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE1.toByte()), xmp)

        val result = SpatialMediaDetector.detectFromBytes(
            header = jpegHeader,
            displayName = "PANO_20261229.jpg",
            relativePath = "Pictures/PICO/",
            mimeType = "image/jpeg",
            mediaType = MediaType.PHOTO
        )

        assertEquals(SpatialFormat.PANORAMA_360, result.spatialFormat)
        assertTrue(result.diagnosticTags.contains("XMP:GPano"))
    }

    @Test
    fun detectsScreenRecordAndScreenshotFromPicoPaths() {
        val recResult = SpatialMediaDetector.detectFromBytes(
            header = ByteArray(16),
            displayName = "ScreenRecord_20261229_221500.mp4",
            relativePath = "Movies/PICO/ScreenRecords/",
            mimeType = "video/mp4",
            mediaType = MediaType.VIDEO
        )
        assertTrue(recResult.isScreenRecord)
        assertFalse(recResult.isScreenshot)
        assertEquals(SpatialFormat.NONE, recResult.spatialFormat)

        val shotResult = SpatialMediaDetector.detectFromBytes(
            header = ByteArray(16),
            displayName = "Screenshot_20261229_221510.png",
            relativePath = "Pictures/Screenshots/",
            mimeType = "image/png",
            mediaType = MediaType.PHOTO
        )
        assertTrue(shotResult.isScreenshot)
        assertFalse(shotResult.isScreenRecord)
    }

    @Test
    fun readsAtMost64KilobytesFromLargeInputStream() {
        var bytesRead = 0
        val infiniteStream = object : InputStream() {
            override fun read(): Int {
                bytesRead++
                return 0
            }

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val chunk = minOf(len, 4096)
                bytesRead += chunk
                return chunk
            }
        }

        val result = SpatialMediaDetector.detect(
            inputStream = infiniteStream,
            displayName = "huge_video.mp4",
            relativePath = "Movies/",
            mimeType = "video/mp4",
            mediaType = MediaType.VIDEO
        )

        assertEquals(SpatialMediaDetector.MAX_HEADER_BYTES, bytesRead)
        assertEquals(SpatialFormat.NONE, result.spatialFormat)
    }
}
