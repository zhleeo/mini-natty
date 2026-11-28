package com.learn.netty.nio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.BufferOverflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("NIO Channel 与 Buffer 演示测试")
public class NioChannelBufferDemoTest {

    @DisplayName("堆缓冲区：写入 Hello 后读取应还原内容")
    @Test
    void testDemonstrateByteBuffer() {
        assertEquals("Hello", NioChannelBufferDemo.demonstrateByteBuffer());
    }

    @DisplayName("compact：读走 He 后应保留 llo，追加 ! 后读出 llo!")
    @Test
    void testDemonstrateCompact() {
        assertEquals("llo!", NioChannelBufferDemo.demonstrateCompact());
    }

    @DisplayName("FileChannel：写入文件后应能原样读回")
    @Test
    void testDemonstrateFileChannel() throws IOException {
        Path tempFile = Files.createTempFile("nio-demo-test", ".txt");
        try {
            assertEquals("Hello, World!", NioChannelBufferDemo.demonstrateFileChannel(tempFile));

            // 独立校验文件内容，确认写入确实落盘
            String onDisk = Files.readString(tempFile, StandardCharsets.UTF_8);
            assertEquals("Hello, World!", onDisk);
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    @DisplayName("FileChannel：目标文件不存在时应自动创建")
    @Test
    void testDemonstrateFileChannelCreatesFile() throws IOException {
        Path dir = Files.createTempDirectory("nio-demo-test");
        Path target = dir.resolve("not-exists.txt");
        try {
            assertFalse(Files.exists(target));
            assertEquals("Hello, World!", NioChannelBufferDemo.demonstrateFileChannel(target));
            assertTrue(Files.exists(target));
        } finally {
            Files.deleteIfExists(target);
            Files.deleteIfExists(dir);
        }
    }

    @DisplayName("FileChannel：目标文件已有更长内容时，旧数据不应残留")
    @Test
    void testDemonstrateFileChannelTruncatesExistingContent() throws IOException {
        Path tempFile = Files.createTempFile("nio-demo-test", ".txt");
        try {
            // 预置 36 字节旧内容，比待写入的 "Hello, World!"（13 字节）更长
            Files.writeString(tempFile, "XXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXXX", StandardCharsets.UTF_8);

            assertEquals("Hello, World!", NioChannelBufferDemo.demonstrateFileChannel(tempFile));

            // 关键：文件长度应被截断为 13，而不是保留尾部 23 个旧字符
            assertEquals(13, Files.size(tempFile));
            assertEquals("Hello, World!", Files.readString(tempFile, StandardCharsets.UTF_8));
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

    @DisplayName("直接缓冲区：allocateDirect 的 isDirect 为 true，allocate 的为 false")
    @Test
    void testDemonstrateDirectBuffer() {
        ByteBuffer directBuffer = NioChannelBufferDemo.demonstrateDirectBuffer();
        assertNotNull(directBuffer);
        assertTrue(directBuffer.isDirect());
        assertEquals(10, directBuffer.capacity());

        ByteBuffer heapBuffer = ByteBuffer.allocate(10);
        assertFalse(heapBuffer.isDirect());
    }

    @DisplayName("Buffer 指针：put / flip / clear 引起的 position、limit 变化")
    @Test
    void testBufferPointerTransitions() {
        ByteBuffer buffer = ByteBuffer.allocate(10);
        assertEquals(10, buffer.capacity());
        assertEquals(0, buffer.position());
        assertEquals(10, buffer.limit());

        // 写入 5 字节后 position 前移，limit 不变
        buffer.put("Hello".getBytes(StandardCharsets.UTF_8));
        assertEquals(5, buffer.position());
        assertEquals(10, buffer.limit());
        assertEquals(5, buffer.remaining());

        // flip 后 position 归零、limit 收缩到已写字节数，进入读模式
        buffer.flip();
        assertEquals(0, buffer.position());
        assertEquals(5, buffer.limit());
        assertEquals(5, buffer.remaining());

        // 读走 2 字节后 position 前移
        buffer.get();
        buffer.get();
        assertEquals(2, buffer.position());
        assertEquals(5, buffer.limit());

        // compact 把剩余 3 字节前移，position = 剩余字节数，limit 恢复为 capacity
        buffer.compact();
        assertEquals(3, buffer.position());
        assertEquals(10, buffer.limit());

        // clear 后回到初始写模式状态
        buffer.clear();
        assertEquals(0, buffer.position());
        assertEquals(10, buffer.limit());
    }

    @DisplayName("Buffer 越界：写入超过 capacity 应抛出 BufferOverflowException")
    @Test
    void testBufferOverflow() {
        ByteBuffer buffer = ByteBuffer.allocate(4);
        buffer.put("abcd".getBytes(StandardCharsets.UTF_8));

        assertThrows(BufferOverflowException.class, () -> buffer.put((byte) 'e'));
    }
}