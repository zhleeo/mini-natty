package com.learn.netty.nio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * NIO 中 {@link ByteBuffer}（缓冲区）与 {@link FileChannel}（通道）的演示。
 *
 * <p>覆盖三个核心概念：</p>
 * <ul>
 *     <li>Buffer 的 capacity / position / limit 三个指针，以及 put、flip、get、clear、compact 引起的状态转换；</li>
 *     <li>Channel 面向缓冲区读写：数据总是先写进 Buffer，再由 Channel 搬运到文件或网络；</li>
 *     <li>直接缓冲区（堆外内存）与堆缓冲区（JVM 堆内存）的差异。</li>
 * </ul>
 *
 * <p>各 {@code demonstrate*} 方法除打印日志外还会返回演示结果，便于单元测试对行为进行断言。</p>
 *
 * @author zhangli
 * @date 2026/11/28
 * @see java.nio.ByteBuffer
 * @see java.nio.channels.FileChannel
 */
public class NioChannelBufferDemo {

    /** 日志记录器。 */
    private static final Logger log = LoggerFactory.getLogger(NioChannelBufferDemo.class);

    /**
     * 演示堆缓冲区的完整生命周期：写入 → 切换读模式 → 读取 → 清空。
     *
     * @return 从缓冲区读出的内容（预期为 {@code "Hello"}）
     */
    public static String demonstrateByteBuffer() {
        // 分配 10 字节的堆缓冲区：capacity = 10, position = 0, limit = 10
        ByteBuffer byteBuffer = ByteBuffer.allocate(10);
        printBufferState("initial buffer with capacity 10", byteBuffer);

        // put：把字节写到 position 处，position 随之前移
        byteBuffer.put((byte) 'H');
        byteBuffer.put((byte) 'e');
        byteBuffer.put((byte) 'l');
        byteBuffer.put((byte) 'l');
        byteBuffer.put((byte) 'o');
        printBufferState("after put 'Hello'", byteBuffer);

        // flip：limit 移到 position，position 归零，从而切换到读模式
        byteBuffer.flip();
        printBufferState("after flip, switch to read mode", byteBuffer);

        // get：从 position 处读取字节，position 随之前移；position 追上 limit 时 hasRemaining() 为 false
        StringBuilder sb = new StringBuilder();
        while (byteBuffer.hasRemaining()) {
            sb.append((char) byteBuffer.get());
        }
        log.info("read content: {}", sb.toString());
        printBufferState("after finish read", byteBuffer);

        // clear：position 归零、limit 回到 capacity，重新进入写模式（数据本身并未被擦除）
        byteBuffer.clear();
        printBufferState("after clear, switch to write mode", byteBuffer);

        return sb.toString();
    }

    /**
     * 演示通过 {@link FileChannel} 写入文件后再读回。
     *
     * <p>{@link RandomAccessFile} 以 {@code "rw"} 模式打开，文件不存在时会自动创建；
     * 每次重新打开文件都会得到从头开始的独立文件指针，因此写入后可以再次打开读取。</p>
     *
     * <p>注意：{@code "rw"} 模式只是"打开"，并不截断已有内容。若目标文件已存在且比新内容更长，
     * 直接写入只会覆盖开头部分、尾部旧数据仍会残留，因此写入前先调用
     * {@link FileChannel#truncate(long) truncate(0)} 清空文件。</p>
     *
     * @param path 目标文件路径
     * @return 从文件读回的内容（预期为 {@code "Hello, World!"}）
     * @throws IOException 文件打开或读写失败
     */
    public static String demonstrateFileChannel(Path path) throws IOException {
        log.info("demonstrate file Channel");

        String content = "Hello, World!";

        // 写入：先 put 到缓冲区，再 flip 切到读模式，Channel 才能"看到" position ~ limit 之间的数据
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw")) {
            FileChannel fileChannel = file.getChannel();

            // 截断到 0 字节，避免目标文件已有的更长内容残留在尾部
            fileChannel.truncate(0);

            ByteBuffer byteBuffer = ByteBuffer.allocate(48);
            byteBuffer.put(content.getBytes(StandardCharsets.UTF_8));
            byteBuffer.flip();

            // write 把缓冲区数据搬运到文件，返回值是本次实际写入的字节数
            int bytesWritten = fileChannel.write(byteBuffer);
            log.info("write content to file: {}", bytesWritten);
        }

        // 读取：Channel 把文件数据写进缓冲区，缓冲区此后同样需要 flip 才能 get
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "rw")) {
            FileChannel fileChannel = file.getChannel();

            ByteBuffer byteBuffer = ByteBuffer.allocate(48);
            // read 把文件内容填入缓冲区的 [position, limit) 区间并前移 position；
            // 返回值是本次读到的字节数，可能小于文件总长度，也可能为 -1（无数据可读）
            int bytesRead = fileChannel.read(byteBuffer);
            log.info("read content from file: {}", bytesRead);

            // flip 令 limit = 已读到的字节数、position = 0，此后 remaining() 才是真实数据长度
            byteBuffer.flip();
            byte[] data = new byte[byteBuffer.remaining()];
            byteBuffer.get(data);
            String readData = new String(data, StandardCharsets.UTF_8);
            log.info("read content: {}", readData);

            return readData;
        }
    }

    /**
     * 演示 {@link ByteBuffer#compact()}：读走部分数据后压缩缓冲区，保留未读数据。
     *
     * @return 压缩后继续写入并读出的内容（预期为 {@code "llo!"}）
     */
    public static String demonstrateCompact() {
        log.info("demonstrate buffer compact");
        ByteBuffer buffer = ByteBuffer.allocate(10);

        // 写入 5 字节：position = 5, limit = 10
        buffer.put("Hello".getBytes(StandardCharsets.UTF_8));
        printBufferState("after write hello", buffer);

        // 切到读模式：position = 0, limit = 5
        buffer.flip();
        printBufferState("after flip, switch to read mode", buffer);

        // 读走前 2 字节：position = 2, limit = 5，剩余未读数据为 "llo"
        buffer.get();
        buffer.get();
        printBufferState("after read 'He'", buffer);

        // compact：把未读的 "llo" 前移到索引 0，position = 剩余字节数 3，limit = capacity
        buffer.compact();
        printBufferState("after compact", buffer);

        // 继续写入：position 由 3 前移到 4
        buffer.put((byte) '!');
        printBufferState("after put '!'", buffer);

        // 切到读模式后读取剩余内容，预期 "llo!"
        buffer.flip();
        StringBuilder builder = new StringBuilder();
        while (buffer.hasRemaining()) {
            builder.append((char) buffer.get());
        }
        log.info("the last read content: {}", builder);

        return builder.toString();
    }

    /**
     * 演示直接缓冲区与堆缓冲区的差异。
     *
     * <p>直接缓冲区的数据区分配在 JVM 堆外（本地内存），不受堆大小限制，
     * 可减少数据在 Java 堆与内核缓冲区之间的复制；但分配/释放成本较高，
     * 且堆外内存并非由 GC 直接回收——只是当 {@code DirectByteBuffer} 对象本身被 GC 回收时，
     * 由 Cleaner 触发释放对应的堆外内存，时机不确定。堆缓冲区的数据区则位于 JVM 堆内，由 GC 管理。</p>
     *
     * @return 演示用的直接缓冲区实例，供调用方进一步观察
     */
    public static ByteBuffer demonstrateDirectBuffer() {
        log.info("demonstrate direct byte buffer");

        // allocateDirect：申请堆外内存，isDirect() 返回 true
        ByteBuffer directBuffer = ByteBuffer.allocateDirect(10);
        log.info("initial direct buffer with capacity 10, isDirect: {}", directBuffer.isDirect());

        // allocate：申请 JVM 堆内存，isDirect() 返回 false
        ByteBuffer heapBuffer = ByteBuffer.allocate(10);
        log.info("initial heap buffer with capacity 10, isDirect: {}", heapBuffer.isDirect());

        return directBuffer;
    }

    /**
     * 打印缓冲区的当前状态，便于观察各操作引起的指针变化。
     *
     * @param description 操作描述
     * @param buffer      待观察的缓冲区
     */
    private static void printBufferState(String description, ByteBuffer buffer) {
        log.info("{} : ", description);
        log.info("capacity = {}, position = {}, limit = {}, remaining = {}",
                buffer.capacity(), buffer.position(),
                buffer.limit(), buffer.remaining());
    }

    /**
     * 程序入口：依次演示堆缓冲区、直接缓冲区、compact，以及文件通道读写。
     *
     * <p>文件通道演示使用系统临时目录中的临时文件，结束后删除，避免污染工作区。</p>
     *
     * @param args 命令行参数（未使用）
     * @throws IOException 临时文件创建或读写失败
     */
    public static void main(String[] args) throws IOException {
        demonstrateByteBuffer();
        demonstrateDirectBuffer();
        demonstrateCompact();

        Path tempFile = Files.createTempFile("nio-demo-temp", ".txt");
        try {
            demonstrateFileChannel(tempFile);
        } finally {
            Files.deleteIfExists(tempFile);
        }
    }

}