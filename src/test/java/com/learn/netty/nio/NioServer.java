package com.learn.netty.nio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.CancelledKeyException;
import java.nio.channels.ClosedSelectorException;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.concurrent.CountDownLatch;

/**
 * 基于 NIO {@link Selector} 的单线程服务器。
 *
 * <p>把 STEP-05 的 Selector 事件循环封装成可独立启动 / 停止的服务器，并补齐与 BIO 服务器
 * （{@code SimpleBioServer} / {@code MultiThreadBioServer}）一致的生命周期 API：
 * {@link #start()} / {@link #startInBackground()} / {@link #stop()} / {@link #isRunning()} /
 * {@link #getPort()} / {@link #getSelector()}。</p>
 *
 * <p>与 BIO 服务器最大的不同在于 {@link #startInBackground()} 的并发正确性：{@code Thread.start()}
 * 只是把线程置为可运行状态，调用方返回时后台线程可能尚未执行到 {@code Selector.open()}。
 * 若不做同步，调用方立刻 {@link #stop()} 会读到 {@code selector == null} 而空操作，随后
 * {@code start()} 才继续往下跑，留下一个再也停不掉的监听端口（lost stop）。因此本类引入
 * {@link #startLatch} 保证「返回即就绪」、{@link #stopRequested} 消除 lost stop。</p>
 *
 * <p>说明：本类位于 {@code src/test/java} 下，与 {@code src/main/java} 中的演示类不同，
 * 主要作为后续步骤（如 Netty 对照实现）的测试用服务器。</p>
 *
 * @author zhangli
 * @date 2026/11/29
 * @see java.nio.channels.Selector
 * @see java.nio.channels.ServerSocketChannel
 */
public class NioServer {

    /** 日志记录器。 */
    private static final Logger log = LoggerFactory.getLogger(NioServer.class);

    /** 监听端口，{@code 0} 表示由操作系统分配空闲端口。 */
    private final int port;

    /**
     * 多路复用器，负责等待并返回就绪的通道。
     * {@code volatile} 保证启动线程写入后，{@code stop()} / 调用方线程能立即读到最新引用。
     */
    private volatile Selector selector;

    /**
     * 监听通道，负责接受新连接。
     * {@code volatile} 保证跨线程可见，避免 {@code stop()} 读到陈旧的 {@code null}。
     */
    private volatile ServerSocketChannel serverChannel;

    /**
     * 事件循环控制标志，为 {@code false} 时主循环退出。
     * 使用 {@code volatile} 保证跨线程可见（事件循环线程与 stop 调用线程）。
     */
    private volatile boolean running;

    /**
     * 停止请求标志，用于区分「尚未启动」与「启动过程中被叫停」。
     * 二者 {@code running} 都为 {@code false}，仅靠 {@code running} 无法区分，故单独标记。
     */
    private volatile boolean stopRequested;

    /**
     * 启动是否失败，由 {@link #start()} 在绑定失败时置为 {@code true}，
     * 供 {@link #startInBackground()} 在等待门闩后抛出异常，使失败可感知。
     */
    private volatile boolean startFailed;

    /**
     * 启动门闩，计数为 1。{@code countDown()} 表示启动（无论成功或失败）已完成，
     * 用于让 {@link #startInBackground()} 等待端口真正绑定后再返回。
     */
    private final CountDownLatch startLatch = new CountDownLatch(1);

    /**
     * 构造服务器。
     *
     * @param port 监听端口，{@code 0} 表示由操作系统分配空闲端口
     */
    public NioServer(int port) {
        this.port = port;
    }

    /**
     * 启动服务器：创建 selector、绑定端口、注册 {@code OP_ACCEPT} 后进入事件循环。
     *
     * <p>流程拆分为「准备资源」与「进入循环」两段：</p>
     * <ol>
     *     <li>准备资源：打开 selector、创建非阻塞监听通道并绑定端口、注册 ACCEPT 事件；</li>
     *     <li>进入循环：{@code select()} 阻塞等待就绪事件，遍历就绪 key 并分派 ACCEPT。</li>
     * </ol>
     *
     * <p>并发语义：若 {@link #stop()} 在启动过程中被调用（{@link #stopRequested} 为
     * {@code true}），则直接关闭资源返回，不进入事件循环，避免留下停不掉的监听端口。</p>
     *
     * @throws IOException 端口绑定或通道注册失败（且非 {@code stop()} 并发触发）时抛出
     */
    public void start() throws IOException {
        try {
            selector = Selector.open();
            serverChannel = ServerSocketChannel.open();
            serverChannel.configureBlocking(false);
            serverChannel.bind(new InetSocketAddress(port));
            serverChannel.register(selector, SelectionKey.OP_ACCEPT);
        } catch (IOException e) {
            closeResources();
            if (!stopRequested) {
                startFailed = true;
                throw e;
            }
            // stop() 并发关闭了 channel/selector 导致的 IOException，属正常中止而非启动失败
            log.info("NioServer start aborted by stop, port: {}", port);
            return;
        } finally {
            // 无论启动成功、失败还是被 stop 中止，都释放门闩，避免等待方被永久阻塞
            startLatch.countDown();
        }

        // stop() 可能在启动过程中被并发调用：此时不再进入事件循环，避免留下停不掉的监听端口
        if (stopRequested) {
            closeResources();
            return;
        }

        running = true;
        log.info("NioServer start, port: {}", port);

        while (running) {
            try {
                // select(timeout) 至多阻塞 500ms，超时返回 0，属正常「本轮无事件」
                if (selector.select(500) == 0) {
                    continue;
                }

                Iterator<SelectionKey> iterator = selector.selectedKeys().iterator();
                while (iterator.hasNext()) {
                    SelectionKey key = iterator.next();
                    // selectedKeys 不会自动清空，必须紧跟 next() 手动移除，否则同一事件被重复处理
                    iterator.remove();
                    try {
                        if (key.isAcceptable()) {
                            handleAccept(key);
                        } else if (key.isReadable()) {
                            handleRead(key);
                        } else if (key.isWritable()) {
                            handleWrite(key);
                        }
                    } catch (CancelledKeyException e) {
                        // stop() 并发关闭通道会使 key 失效，isAcceptable() 抛此异常
                        if (running) {
                            log.error("NioServer key cancelled", e.getMessage());
                        }
                    } catch (IOException e) {
                        log.error("NioServer accept error", e.getMessage());
                    }
                }
            } catch (ClosedSelectorException e) {
                // stop() 关闭 selector 会让阻塞中的 select() 抛此 RuntimeException
                if (running) {
                    log.error("NioServer selector closed unexpectedly", e.getMessage());
                }
                running = false;
            } catch (IOException e) {
                if (running) {
                    log.error("NioServer select error", e.getMessage());
                }
                running = false;
            }
        }

        closeResources();
        log.info("NioServer stopped, port: {}", port);
    }

    /**
     * 在后台守护线程启动服务器，并等待启动完成后再返回。
     *
     * <p>返回时服务器已就绪：selector 已创建、端口已绑定，{@link #getSelector()} /
     * {@link #getPort()} / {@link #isRunning()} 均返回有效值；若启动失败则抛异常。</p>
     *
     * @return 承载服务器运行的后台线程（守护线程，不阻止 JVM 退出）
     * @throws IllegalStateException 启动失败（如端口被占用）时抛出
     */
    public Thread startInBackground() {
        Thread serverThread = new Thread(() -> {
           try {
               start();
           } catch (IOException e) {
               log.error("NioServer start error", e.getMessage());
           }
        }, "NioServer");

        // 守护线程：JVM 退出时不会等待该线程
        serverThread.setDaemon(true);
        serverThread.start();

        try {
            // 等待启动完成（无论成败都 countDown），保证返回时端口已绑定
            startLatch.await();
        } catch (InterruptedException e) {
            // 捕获中断后恢复中断状态
            Thread.currentThread().interrupt();
            log.error("NioServer start interrupted", e.getMessage());
        }

        if(startFailed) {
            throw new IllegalStateException("NioServer start failed, port: " + port);
        }

        return serverThread;
    }

    /**
     * 停止服务器：置停止标志、唤醒阻塞中的 {@code select()}，并关闭监听通道与 selector。
     *
     * <p>{@code wakeup()} 让阻塞在 {@code select()} 上的事件循环线程立即返回，
     * 随后的 {@code closeResources()} 关闭 channel 与 selector，使循环退出。</p>
     */
    public void stop() {
        stopRequested = true;
        running = false;

        // 唤醒阻塞中的 select()，避免其一直等到超时
        Selector currentSelector = selector;
        if(currentSelector != null) {
            currentSelector.wakeup();
        }
        closeResources();

        log.info("NioServer stop");
    }

    /**
     * 返回实际绑定的端口。
     *
     * @return 实际绑定端口；监听通道尚未创建时返回构造时传入的 {@code port}
     */
    public int getPort() {
        ServerSocketChannel channel = serverChannel;
        return channel == null ? port : channel.socket().getLocalPort();
    }

    /**
     * 返回多路复用器。
     *
     * @return selector，服务器尚未启动完成时可能为 {@code null}
     */
    public Selector getSelector() {
        return selector;
    }

    /**
     * 判断服务器是否运行中。
     *
     * @return {@code true} 表示事件循环运行中且监听通道仍处于打开状态
     */
    public boolean isRunning() {
        return running && serverChannel != null && serverChannel.isOpen();
    }

    /**
     * 处理 ACCEPT 事件：接受新连接，将其切换为非阻塞并注册 {@code OP_READ}。
     *
     * @param key 就绪的 ACCEPT 事件对应的 SelectionKey
     * @throws IOException accept 或注册读事件失败
     */
    private void handleAccept(SelectionKey key) throws IOException {
        ServerSocketChannel serverSocketChannel = (ServerSocketChannel) key.channel();
        SocketChannel clientChannel = serverSocketChannel.accept();

        if(clientChannel != null) {
            clientChannel.configureBlocking(false);
            clientChannel.register(selector, SelectionKey.OP_READ);
            log.info("NioServer accept client {} connected", clientChannel.getRemoteAddress());
        }
    }

    private void handleRead(SelectionKey key) throws IOException {
        SocketChannel clientChannel = (SocketChannel) key.channel();
        ByteBuffer readBuffer = ByteBuffer.allocate(1024);
        int bytesRead = clientChannel.read(readBuffer);

        if(bytesRead == -1) {
            log.info("NioServer client {} disconnected", clientChannel.getRemoteAddress());
            key.cancel();
            clientChannel.close();
            return;
        }

        if(bytesRead > 0) {
            readBuffer.flip();
            byte[] data = new byte[readBuffer.remaining()];
            readBuffer.get(data);
            String message = new String(data, StandardCharsets.UTF_8).trim();
            log.info("NioServer receive message {}", message);

            String response = "Hello, mini-netty server!";
            key.attach(ByteBuffer.wrap(response.getBytes(StandardCharsets.UTF_8)));
            key.interestOps(SelectionKey.OP_WRITE);
        }
    }

    private void handleWrite(SelectionKey key) throws IOException {
        SocketChannel clientChannel = (SocketChannel) key.channel();
        ByteBuffer writeBuffer = (ByteBuffer) key.attachment();

        if(writeBuffer != null) {
            clientChannel.write(writeBuffer);
            log.info("NioServer send response: hello, mini-netty server!");

            if(!writeBuffer.hasRemaining()) {
                key.attach(null);
                key.interestOps(SelectionKey.OP_READ);
            }
        }
    }

    /**
     * 幂等关闭监听通道与 selector，释放系统资源。
     *
     * <p>多次调用安全：两个资源都先判空并检查 {@code isOpen()}，已关闭时跳过。</p>
     */
    private void closeResources() {
        ServerSocketChannel currentChannel = serverChannel;
        if(currentChannel != null && currentChannel.isOpen()) {
            try {
                currentChannel.close();
            } catch (IOException e) {
                log.error("NioServer close serverChannel error", e.getMessage());
            }
        }

        Selector currentSelector = selector;
        if(currentSelector != null && currentSelector.isOpen()) {
            try {
                currentSelector.close();
            } catch (IOException e) {
                log.error("NioServer close selector error", e.getMessage());
            }
        }
    }

    /**
     * 程序入口，在 8080 端口启动服务器。
     *
     * @param args 命令行参数（未使用）
     * @throws IOException 启动失败
     */
    public static void main(String[] args) throws IOException {
        int port = 8080;
        NioServer server = new NioServer(port);
        server.start();
    }
}