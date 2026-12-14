package com.henriquesebastiao.downtify.core.data.offline

import java.io.ByteArrayOutputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class MediaFileOutputStreamTest {
    @Test
    fun `audio chunks reach disk as bulk writes and publish only after close`() {
        var singleWrites = 0
        var bulkWrites = 0
        var published = 0
        val disk = object : ByteArrayOutputStream() {
            override fun write(value: Int) {
                singleWrites++
                super.write(value)
            }
            override fun write(bytes: ByteArray, offset: Int, length: Int) {
                bulkWrites++
                super.write(bytes, offset, length)
            }
        }
        val bytes = ByteArray(64 * 1024) { (it % 127).toByte() }

        MediaFileOutputStream(disk) { published++ }.use { stream ->
            stream.write(bytes)
            assertEquals(0, published)
        }

        assertEquals(0, singleWrites)
        assertEquals(1, bulkWrites)
        assertEquals(1, published)
        assertArrayEquals(bytes, disk.toByteArray())
    }
}
