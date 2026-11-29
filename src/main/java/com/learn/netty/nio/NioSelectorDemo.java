package com.learn.netty.nio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.Set;

/**
 * NIO 中 {@link Selector}（多路复用器）的演示。
 *
 * <p>Selector 解决的是 BIO 的核心痛点：一个线程只能阻塞等待一个连接。NIO 把一个或多个
 * {@link java.nio.channels.SelectableChannel} 注册到 {@link Selector} 上，由单个线程
 * 通过一次 {@code select()} 调用同时等待多个通道的 I/O 事件，从而用少量线程支撑大量连接，
 * 这就是「I/O 多路复用」，也是 Netty EventLoop 的底层基础。</p>
 *
 * <p>三个演示方法覆盖递进的三层：</p>
 * <ul>
 *     <li>{@link #demonstrateSelector()}：单个通道注册与事件监听的基本流程；</li>
 *     <li>{@link #demonstrateMultipleChannels()}：一个 Selector 同时管理多个通道；</li>
 *     <li>{@link #demonstrateEventLoop()}：完整的「select → 取事件 → 处理」事件循环，
 *     包含 ACCEPT 接入新连接与 READ 读取数据两个阶段。</li>
 * </ul>
 *
 * <p>各演示方法均返回可观测结果，便于单元测试断言行为而不依赖日志输出。</p>
 *
 * @author zhangli
 * @date 2026/11/28
 * @see java.nio.channels.Selector
 * @see java.nio.channels.SelectionKey
 * @see java.nio.channels.ServerSocketChannel
 */
public class NioSelectorDemo {

    /** 日志记录器。 */
    private static final Logger log = LoggerFactory.getLogger(NioSelectorDemo.class);

    /**
     * 事件循环的观测结果，供调用方与单元测试使用。
     *
     * @param envelopeCount 累计处理的事件数
     * @param acceptCount   处理 OP_ACCEPT 事件的次数
     * @param readCount     处理 OP_READ 事件的次数
     * @param receivedData  从客户端读到的数据，未读到则为 {@code null}
     * @param port          服务端实际绑定的端口
     */
    public record EventLoopResult(int envelopeCount, int acceptCount, int readCount,
                                  String receivedData, int port) {
    }

    /**
     * 演示 Selector 的基本用法：打开 Selector、创建非阻塞通道、绑定端口并注册事件。
     *
     * <p>注册动作由通道发起：{@code channel.register(selector, ops)} 返回一个
     * {@link SelectionKey}，它代表「这个通道在这个 Selector 上关注哪些事件」的绑定关系。</p>
     *
     * @return 注册完成后 Selector 上管理的通道数量（预期为 1）
     * @throws IOException 打开 Selector 或绑定端口失败
     */
    public static int demonstrateSelector() throws IOException {

        log.info("Demonstrate Nio Selector basic usage");

        // Selector 是多路复用器，一个线程可通过它同时等待多个通道
        Selector selector = Selector.open();
        log.info("Nio Selector open");

        // 只有非阻塞通道才能注册到 Selector，因此必须先 configureBlocking(false)
        ServerSocketChannel serverChannel = ServerSocketChannel.open();
        serverChannel.configureBlocking(false);
        // 绑定端口 0 表示由操作系统分配一个空闲端口，避免测试时端口冲突
        serverChannel.bind(new InetSocketAddress(0));
        int port = serverChannel.socket().getLocalPort();
        log.info("nio server channel bind at port {}", port);

        // OP_ACCEPT：关注「有新连接可接受」事件；返回的 key 是通道与 Selector 的绑定凭证
        SelectionKey key = serverChannel.register(selector, SelectionKey.OP_ACCEPT);
        log.info("nio server channel register to selector, key: {}", key);

        // keys() 返回所有已注册的 key；须在关闭前读取，否则会抛 ClosedSelectorException
        int registeredCount = selector.keys().size();

        serverChannel.close();
        selector.close();
        log.info("Nio Selector resource closed");

        return registeredCount;
    }

    /**
     * 演示用一个 Selector 同时管理多个通道。
     *
     * <p>每个通道注册后都会得到一个独立的 {@link SelectionKey}，可通过
     * {@link SelectionKey#attach(Object)} 挂载业务对象（此处为通道名字），
     * 处理事件时再用 {@link SelectionKey#attachment()} 取出，这是 Netty 中
     * 「把 Channel 与业务上下文关联」思想的雏形。</p>
     *
     * @return 注册完成后 Selector 上管理的通道数量（预期为 3）
     * @throws IOException 打开通道或绑定端口失败
     */
    public static int demonstrateMultipleChannels() throws IOException {

        log.info("Demonstrate Nio Selector with multiple channels");

        Selector selector = Selector.open();
        ServerSocketChannel[] serverChannels = new ServerSocketChannel[3];

        for(int i = 0; i < serverChannels.length; i++) {
            ServerSocketChannel serverChannel = ServerSocketChannel.open();
            serverChannel.configureBlocking(false);
            serverChannel.bind(new InetSocketAddress(0));
            int port = serverChannel.socket().getLocalPort();
            log.info("nio server channel bind at port {}", port);
            serverChannels[i] = serverChannel;

            // 同一个 Selector 可注册任意多个通道，各自产生一个独立的 key
            SelectionKey key = serverChannel.register(selector, SelectionKey.OP_ACCEPT);
            // attach 可挂载任意对象，供事件处理时取回上下文
            key.attach("Server-" + i);
            log.info("nio server channel register to selector, key: {}", key);
        }

        int registeredCount = selector.keys().size();
        log.info("Nio Selector has {} channels registered", registeredCount);

        for(int i = 0; i < serverChannels.length; i++) {
            serverChannels[i].close();
        }
        selector.close();
        log.info("Nio Selector resource closed");

        return registeredCount;
    }

    /**
     * 演示完整的事件循环：{@code select} 等待事件、遍历就绪 key、分派并处理事件。
     *
     * <p>流程与 Netty 的 {@code NioEventLoop#run} 一致：阻塞在 {@code select} 上，
     * 有事件就绪后遍历 {@code selectedKeys}，按事件类型分派到不同处理逻辑，
     * 处理完把 key 从集合中移除。本演示由后台线程发起一次连接，主线程负责接入与读取。</p>
     *
     * @return 事件循环的观测结果（事件数、ACCEPT/READ 次数、读到的数据、监听端口）
     * @throws IOException 打开 Selector 或绑定端口失败
     */
    public static EventLoopResult demonstrateEventLoop() throws IOException {

        log.info("Demonstrate Nio Selector event loop");

        Selector selector = Selector.open();
        ServerSocketChannel serverChannel = ServerSocketChannel.open();
        serverChannel.configureBlocking(false);
        serverChannel.bind(new InetSocketAddress(0));
        int port = serverChannel.socket().getLocalPort();
        serverChannel.register(selector, SelectionKey.OP_ACCEPT);

        log.info("nio server start at port {}, waiting for connection", port);

        // 客户端线程：连接、发送一条消息、关闭。关闭会触发服务端的 EOF（read 返回 -1）
        Thread clientThread = new Thread(() -> {
            try {
                SocketChannel clientChannel = SocketChannel.open();
                clientChannel.connect(new InetSocketAddress("localhost", port));

                // wrap 直接把字节数组包成缓冲区，position = 0、limit = 数据长度，无需 flip
                ByteBuffer buffer = ByteBuffer.wrap("Hello, Selector!".getBytes(StandardCharsets.UTF_8));
                clientChannel.write(buffer);

                clientChannel.close();
            } catch (IOException e) {
                log.error("Error connecting to server", e);
            }
        }, "nio-demo-client");
        clientThread.start();

        int envelopeCount = 0;
        int acceptCount = 0;
        int readCount = 0;
        String receivedData = null;
        long startTime = System.currentTimeMillis();

        // 预期收到 2 个事件（1 次 ACCEPT + 1 次 READ）；同时设置 2 秒上限，防止演示挂死
        while(envelopeCount < 2 && (System.currentTimeMillis() - startTime) < 2000) {
            // select 阻塞等待，直到有通道就绪或超时（500ms）；返回就绪通道数
            int readyChannels = selector.select(500);
            // 返回 0 表示本次超时没有事件，继续下一轮等待
            if(readyChannels == 0) continue;

            log.info("nio server ready {} channels", readyChannels);
            Set<SelectionKey> selectedKeys = selector.selectedKeys();
            Iterator<SelectionKey> iterator = selectedKeys.iterator();
            while(iterator.hasNext()) {
                SelectionKey key = iterator.next();

                // 取出后必须立即移除，且每轮只移除一次：
                // selectedKeys 不会自动清空，未移除的旧 key 会残留在集合中，
                // 下一轮遍历时被重复处理（同一个事件可能被处理多次）；
                // 而 Iterator.remove() 必须紧跟 next()，重复调用会抛 IllegalStateException。
                iterator.remove();

                if(key.isAcceptable()) {
                    acceptCount++;
                    envelopeCount++;
                    log.info("handle event : OP_ACCEPT");
                    // key.channel() 返回注册时对应的通道，强转回具体类型才能调用 accept
                    ServerSocketChannel server = (ServerSocketChannel) key.channel();
                    SocketChannel clientChannel = server.accept();
                    // 接入的客户端通道同样要设为非阻塞，才能注册到同一个 Selector
                    clientChannel.configureBlocking(false);

                    // 接入后把关注点从 ACCEPT 改为 READ，等待该连接上有数据可读
                    clientChannel.register(selector, SelectionKey.OP_READ);
                    log.info("receive connection from remote address {}", clientChannel.getRemoteAddress());
                } else if(key.isReadable()) {
                    readCount++;
                    envelopeCount++;
                    log.info("handle event : OP_READ");
                    SocketChannel clientChannel = (SocketChannel) key.channel();
                    ByteBuffer buffer = ByteBuffer.allocate(256);
                    // 非阻塞 read：>0 读到数据，0 本次无数据（正常），-1 对端已关闭
                    int bytesRead = clientChannel.read(buffer);

                    if(bytesRead > 0) {
                        // 数据已写入缓冲区，flip 后才能从 position 0 开始读
                        buffer.flip();
                        byte[] data = new byte[buffer.remaining()];
                        buffer.get(data);
                        receivedData = new String(data, StandardCharsets.UTF_8);
                        log.info("read data {} from client", receivedData);
                    } else if(bytesRead == -1) {
                        log.info("client {} closed", clientChannel.getRemoteAddress());
                        clientChannel.close();
                    }
                    // bytesRead == 0：本次没有可读数据，直接跳过即可，等待下一轮 select
                }
            }
        }

        // 等待客户端线程结束，避免它在 Selector 关闭后仍访问通道而打印多余错误日志
        try {
            clientThread.join(2000);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }

        serverChannel.close();
        selector.close();
        log.info("demonstrate Nio Selector event loop end, total {} events", envelopeCount);

        return new EventLoopResult(envelopeCount, acceptCount, readCount, receivedData, port);
    }

    /**
     * 程序入口：依次演示单通道注册、多通道注册与事件循环。
     *
     * @param args 命令行参数（未使用）
     * @throws IOException 演示过程中的 I/O 异常
     */
    public static void main(String[] args) throws IOException {
        demonstrateSelector();
        demonstrateMultipleChannels();
        demonstrateEventLoop();
    }
}