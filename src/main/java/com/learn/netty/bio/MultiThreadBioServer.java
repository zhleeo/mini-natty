package com.learn.netty.bio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 基于 {@link ServerSocket} + 线程池实现的多线程 BIO（Blocking I/O）服务器。
 *
 * <p>与 {@link SimpleBioServer}（单线程串行处理，同一时刻只服务一个客户端）不同，
 * 本类每接受一个客户端连接，就把它交给 {@link ExecutorService} 线程池中的一个工作线程处理，
 * 因此可以同时服务多个客户端。每个工作线程内部的 {@code readLine()} 仍然是阻塞的。</p>
 *
 * <p>关键设计点：</p>
 * <ul>
 *   <li>{@link #activeConnections} 用 {@link AtomicInteger} 统计当前活跃连接数；</li>
 *   <li>{@link #startLatch} 保证 {@link #startInBackground()} 在端口绑定完成后才返回；</li>
 *   <li>{@link #clientSockets} 记录所有已建立的客户端 socket，供 {@link #stop()} 统一关闭，
 *       以中断工作线程中阻塞的 {@code readLine()}（阻塞式 socket I/O 不响应线程 interrupt）。</li>
 * </ul>
 *
 * @author zhangli
 * @date 2026/11/22
 * @see java.net.ServerSocket
 * @see java.net.Socket
 * @see java.util.concurrent.ExecutorService
 */
public class MultiThreadBioServer {

    /** 日志记录器。 */
    private static final Logger log = LoggerFactory.getLogger(MultiThreadBioServer.class);

    /** 监听端口。 */
    private final int port;

    /** 工作线程池大小，即同时最多能处理的客户端数量。 */
    private final int threadPoolSize;

    /** 监听并接受客户端连接的服务器套接字。 */
    private ServerSocket serverSocket;

    /** 处理客户端连接的线程池。 */
    private ExecutorService executorService;

    /**
     * 主循环控制标志，为 {@code false} 时停止接受新连接。
     * 使用 {@code volatile} 保证跨线程可见性（主循环线程与 stop 调用线程）。
     */
    private volatile boolean running;

    /** 当前活跃连接数（已进入工作线程处理且尚未关闭的客户端连接）。 */
    private final AtomicInteger activeConnections = new AtomicInteger(0);

    /**
     * 启动门闩，计数为 1。{@code countDown()} 表示端口已绑定完成（无论成功或失败），
     * 用于让 {@link #startInBackground()} 等待服务器真正就绪后再返回。
     */
    private final CountDownLatch startLatch = new CountDownLatch(1);

    /**
     * 已建立连接的客户端 socket 集合。使用 {@link ConcurrentHashMap#newKeySet()} 保证线程安全：
     * accept 线程负责添加，工作线程负责移除，stop 线程负责遍历关闭。
     */
    private final Set<Socket> clientSockets = ConcurrentHashMap.newKeySet();

    /**
     * 构造服务器。
     *
     * @param port           监听端口
     * @param threadPoolSize 工作线程池大小，必须大于 0
     * @throws IllegalArgumentException 当 {@code threadPoolSize <= 0} 时抛出
     */
    public MultiThreadBioServer(int port, int threadPoolSize) {
        if (threadPoolSize <= 0) {
            throw new IllegalArgumentException("threadPoolSize must be positive");
        }
        this.port = port;
        this.threadPoolSize = threadPoolSize;
    }

    /**
     * 构造服务器，使用默认线程池大小 10。
     *
     * @param port 监听端口
     */
    public MultiThreadBioServer(int port) {
        this.port = port;
        this.threadPoolSize = 10;
    }

    /**
     * 启动服务器：绑定端口、创建线程池，并进入 accept 主循环。
     *
     * <p>主循环逻辑：</p>
     * <ol>
     *   <li>阻塞等待客户端连接 {@code accept()}；</li>
     *   <li>将新连接的 socket 登记到 {@link #clientSockets}；</li>
     *   <li>把客户端交给线程池中的一个工作线程处理 {@code handleClient()}。</li>
     * </ol>
     *
     * @throws IOException 端口绑定失败时抛出
     */
    public void start() throws IOException {
        try {
            // 绑定端口、初始化线程池、置运行标志
            serverSocket = new ServerSocket(port);
            executorService = Executors.newFixedThreadPool(threadPoolSize);
            running = true;
            log.info("multi thread bio server start, listen port:{}, thread pool size:{}", port, threadPoolSize);
        } finally {
            // 无论绑定成功还是抛异常，都释放门闩，避免等待方被永久阻塞
            startLatch.countDown();
        }

        // 主循环：running 为 true 时持续接受连接
        while (running) {
            try {
                // 阻塞等待客户端连接
                Socket socket = serverSocket.accept();
                // 先登记到集合，覆盖"已 accept 但还排在线程池队列中"的窗口，
                // 保证 stop() 时也能关闭这些尚未被处理的连接
                clientSockets.add(socket);
                try {
                    // 交给工作线程处理，主循环立刻回到 accept 继续接受下一个连接
                    executorService.submit(() -> handleClient(socket));
                } catch (RejectedExecutionException e) {
                    // stop() 时线程池已 shutdown，新任务被拒绝：回滚登记并关闭 socket，避免连接泄漏
                    log.warn("multi thread bio server reject connection: {}", e.getMessage());
                    clientSockets.remove(socket);
                    try {
                        socket.close();
                    } catch (IOException ex) {
                        log.warn("multi thread bio server close rejected socket error: {}", ex.getMessage());
                    }
                }
            } catch (IOException e) {
                if (running) {
                    // 非 stop() 导致的真实 I/O 错误：记录并终止主循环
                    log.error("multi thread bio server accept error: {}", e.getMessage());
                    running = false;
                } else {
                    // running == false：stop() 关闭 serverSocket 导致的正常关闭，属预期行为
                    log.info("multi thread bio server accept interrupted due to shutdown");
                }
            }
        }
    }

    /**
     * 在后台线程启动服务器，并等待端口绑定完成后再返回。
     *
     * @return 承载服务器运行的后台线程（守护线程，不阻止 JVM 退出）
     */
    public Thread startInBackground() {
        Thread serverThread = new Thread(() -> {
            try {
                start();
            } catch (IOException e) {
                log.error("multi thread bio server start error:{}", e.getMessage());
            }
        }, "multiThreadBioServer");
        // 守护线程：JVM 退出时不会等待该线程
        serverThread.setDaemon(true);
        serverThread.start();

        try {
            // 等待端口绑定完成，使 isRunning()/getPort() 返回有效值
            startLatch.await();
        } catch (InterruptedException e) {
            // 捕获中断后恢复中断状态，并记录日志
            log.error("multi thread bio server start error:{}", e.getMessage());
            Thread.currentThread().interrupt();
        }

        return serverThread;
    }

    /**
     * 停止服务器：停止接受新连接，并关闭所有已建立的客户端连接。
     *
     * <p>顺序说明：先置 {@code running = false} 并调用 {@code executorService.shutdownNow()}
     * 中断工作线程；再关闭 {@code serverSocket} 让阻塞中的 {@code accept()} 抛出异常退出主循环；
     * 最后关闭 {@link #clientSockets} 中的每个客户端 socket，让阻塞在 {@code readLine()} 上的
     * 工作线程抛出异常退出（阻塞式 socket I/O 不响应线程 interrupt，必须靠关闭 socket 来中断）。</p>
     */
    public void stop() {
        // 置停止标志，使主循环退出、accept 异常时走"优雅关闭"分支
        running = false;

        // 中断工作线程（对阻塞中的 readLine 无效，但仍会中断空闲/等待中的线程）
        if(executorService != null) {
            executorService.shutdownNow();
        }

        // 关闭监听 socket，解除 accept() 阻塞
        if(serverSocket != null) {
            try {
                serverSocket.close();
                log.info("multi thread bio server closed");
            } catch (IOException e) {
                log.error("multi thread bio server stop error:{}", e.getMessage());
            }
        }

        // 关闭所有已建立连接的客户端 socket，解除工作线程 readLine() 的阻塞
        for (Socket clientSocket : clientSockets) {
            try {
                clientSocket.close();
            } catch (IOException e) {
                log.error("multi thread bio server close client socket error:{}", e.getMessage());
            }
        }
        clientSockets.clear();
    }

    /**
     * 判断服务器是否在运行。
     *
     * @return {@code true} 表示运行中且监听 socket 未关闭
     */
    public boolean isRunning() {
        return running && serverSocket != null && !serverSocket.isClosed();
    }

    /**
     * 返回当前活跃连接数。
     *
     * @return 已进入工作线程处理且尚未关闭的客户端连接数量
     */
    public int getActiveConnections() {
        return activeConnections.get();
    }

    /**
     * 返回实际绑定的端口。
     *
     * @return 已绑定则返回实际端口，未绑定时返回构造时传入的端口
     */
    public int getPort() {
        return serverSocket == null ? port : serverSocket.getLocalPort();
    }

    /**
     * 在独立工作线程中处理单个客户端连接：逐行读取消息并回复。
     *
     * <p>该方法运行在线程池的工作线程中，多个客户端由不同线程并发执行。</p>
     *
     * @param socket 客户端连接
     */
    private void handleClient(Socket socket) {

        // 连接开始处理，活跃连接数 +1
        activeConnections.incrementAndGet();

        try (
                // 用 BufferedReader 按行读取客户端输入
                BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
                // autoFlush=true：println() 立即刷新到客户端
                PrintWriter writer = new PrintWriter(socket.getOutputStream(), true);
        ) {
            String line;
            // readLine() 阻塞读取一行；客户端断开（EOF）时返回 null，退出循环
            while((line = reader.readLine()) != null) {
                log.info("multi thread bio server, {} receive message:{}", Thread.currentThread().getName(), line);
                String response = "hello, mini-netty";
                writer.println(response);
                log.info("multi thread bio server, {} send message:{}", Thread.currentThread().getName(), response);
            }
        } catch (IOException e) {
            // 客户端异常断开，或 stop() 关闭 socket 导致 readLine 抛出 SocketException
            log.error("multi thread bio server handle client error:{}", e.getMessage());
        } finally {
            // 从登记集合移除并尽力关闭 socket，最后活跃连接数 -1
            clientSockets.remove(socket);
            try {
                socket.close();
            } catch (IOException e) {
                // 关闭失败可忽略（可能已被对端或 stop() 关闭）
            }
            activeConnections.decrementAndGet();
        }

    }

    /**
     * 程序入口，在 8080 端口启动服务器。
     *
     * @param args 命令行参数（未使用）
     * @throws IOException 启动失败
     */
    public static void main(String[] args) throws IOException {
        MultiThreadBioServer server = new MultiThreadBioServer(8080);
        server.start();
    }
}