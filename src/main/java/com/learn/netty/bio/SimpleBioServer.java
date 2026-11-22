package com.learn.netty.bio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;

/**
 * 基于 {@link ServerSocket} 实现的 BIO（Blocking I/O）服务器。
 *
 * <p>接收客户端连接，逐行读取消息并回复。同一时刻只处理一个连接，
 * {@code accept()} 和 {@code readLine()} 均为阻塞操作。</p>
 *
 * @author zhangli
 * @date 2026/11/22
 * @see java.net.ServerSocket
 * @see java.net.Socket
 */
public class SimpleBioServer {

    /** 日志记录器。 */
    private static final Logger logger = LoggerFactory.getLogger(SimpleBioServer.class);

    /** 监听端口。 */
    private final int port;

    /** 倒计时门闩（CountDownLatch），用于等待服务器完成启动。 */
    private final CountDownLatch startLatch = new CountDownLatch(1);

    /** 监听并接受客户端连接的服务器套接字。 */
    private ServerSocket serverSocket;

    /** 主循环控制标志，为 {@code false} 时停止接受新连接。 */
    private volatile boolean running = false;

    /**
     * 构造服务器。
     *
     * @param port 监听端口
     */
    public SimpleBioServer(int port) {
        this.port = port;
    }

    /**
     * 启动服务器，绑定端口并循环接受客户端连接。
     *
     * @throws IOException 端口绑定失败
     */
    public void start() throws IOException {
        try {
            serverSocket = new ServerSocket(port);
            running = true;
            logger.info("simple bio server start, port: {}", serverSocket.getLocalPort());
        } finally {
            // 无论成败都执行 countDown()，避免等待方被永久卡住
            startLatch.countDown();
        }

        // 主循环：running 为 true 时持续接受连接
        while (running) {
            try {
                // 阻塞等待客户端连接
                Socket clientSocket = serverSocket.accept();
                logger.info("simple bio server accept connection from client: {}", clientSocket.getRemoteSocketAddress());
                handleClient(clientSocket);
            } catch (IOException e) {
                if (running) {
                    // 非 stop() 导致的 I/O 错误，终止循环
                    logger.error("simple bio server connect error: {}", e.getMessage());
                    return;
                }
                // running == false：stop() 关闭 socket 导致，属正常关闭
                logger.info("simple bio server accept interrupted due to shutdown");
            }
        }
    }

    /**
     * 处理单个客户端连接，读取消息并回复。
     *
     * @param clientSocket 客户端连接
     */
    private void handleClient(Socket clientSocket) {
        try (
                BufferedReader reader = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()));
                // autoFlush=true：println() 立即刷新到客户端
                PrintWriter writer = new PrintWriter(clientSocket.getOutputStream(), true);
        ) {
            String line;
            // readLine() 阻塞读取一行；客户端断开（EOF）时返回 null
            while ((line = reader.readLine()) != null) {
                logger.info("simple bio server receive message: {}", line);
                String response = "echo: " + line;
                writer.println(response);
                logger.info("simple bio server send message: {}", response);
            }
        } catch (IOException e) {
            logger.error("simple bio server handle client error: {}", e.getMessage());
        } finally {
            // 尽力关闭 socket，释放系统资源
            try {
                clientSocket.close();
            } catch (IOException e) {
                logger.error("[simple bio server] - client socket close error: {}", e.getMessage());
            }
        }
    }

    /**
     * 在后台线程启动服务器。
     *
     * @return 承载服务器运行的后台线程
     */
    public Thread startInBackground() {
        Thread serverThread = new Thread(() -> {
            try {
                start();
            } catch (IOException e) {
                logger.error("simple bio server error: {}", e.getMessage());
            }
        }, "simple-bio-server");
        // 守护线程：不阻止 JVM 退出
        serverThread.setDaemon(true);
        serverThread.start();

        try {
            // 等待端口绑定完成，使 getPort()/isRunning() 返回有效值
            startLatch.await();
        } catch (InterruptedException e) {
            // 捕获中断后恢复中断状态
            Thread.currentThread().interrupt();
            logger.error("simple bio server start error in process: {}", e.getMessage());
        }

        return serverThread;
    }

    /**
     * 停止服务器，关闭监听套接字。
     */
    public void stop() {
        running = false;
        if (serverSocket != null && !serverSocket.isClosed()) {
            try {
                serverSocket.close();
                logger.info("simple bio server stop success");
            } catch (IOException e) {
                logger.error("simple bio server stop error: {}", e.getMessage());
            }
        }
    }

    /**
     * 返回实际绑定的端口。
     *
     * @return 实际绑定端口
     */
    public int getPort() {
        return serverSocket == null ? port : serverSocket.getLocalPort();
    }

    /**
     * 判断服务器是否在运行。
     *
     * @return {@code true} 表示运行中
     */
    public boolean isRunning() {
        return serverSocket != null && !serverSocket.isClosed() && running;
    }

    /**
     * 程序入口，在 8080 端口启动服务器。
     *
     * @param args 命令行参数（未使用）
     * @throws IOException 启动失败
     */
    public static void main(String[] args) throws IOException {
        SimpleBioServer server = new SimpleBioServer(8080);
        server.start();
    }
}