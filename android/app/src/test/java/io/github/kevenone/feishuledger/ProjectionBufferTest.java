package io.github.kevenone.feishuledger;

import static org.junit.Assert.*;

import org.junit.Test;

import java.nio.ByteBuffer;

public final class ProjectionBufferTest {
    @Test
    public void ignoreOnlyCompletelyUninitializedRgbaBuffers() {
        int width = 30, height = 40, stride = width * 4 + 24;
        ByteBuffer bytes = ByteBuffer.allocateDirect(8 + stride * (height - 1) + width * 4);
        bytes.position(8);
        for (int i = 0; i < height - 1; i++) bytes.putInt(8 + i * stride + width * 4, 0xff);
        int limit = bytes.limit();
        assertTrue(ProjectionService.uninitialized(bytes, width, height, stride));
        // An opaque black frame is a fully initialized frame. It must go straight to
        // the blank/protected-page check, never wait for different content.
        for (int y = 0; y < height; y++)
            for (int x = 0; x < width; x++) bytes.put(8 + y * stride + x * 4 + 3, (byte) 255);
        assertFalse(ProjectionService.uninitialized(bytes, width, height, stride));
        assertEquals(8, bytes.position());
        assertEquals(limit, bytes.limit());
    }
}
