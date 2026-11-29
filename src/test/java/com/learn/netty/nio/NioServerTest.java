package com.learn.netty.nio;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link NioServer} 的生命周期与并发安全测试。
 *
 * <p>重点覆盖 {@link NioServer#startInBackground()} 的「返回即可用」语义，
 * 以及启动过程中并发 {@link NioServer#stop()} 不会遗留停不掉的监听端口。</p>
 *
 * @author zhangli
 * @date 2026/11/29
 */
@DisplayName("NioServer 生命周期测试")
public class NioServerTest {

    private NioServer nioServer;
    private Thread serverThread;

    @BeforeEach
    void setUp() {
        // 端口 0 = 由操作系统分配空闲端口，避免测试间的固定端口冲突
        nioServer = new NioServer(0);
    }

    @AfterEach
    void tearDown() throws InterruptedException {
        if (nioServer != null) {
            nioServer.stop();
        }
        if (serverThread != null) {
            serverThread.join(2000);
        }
    }

    @DisplayName("startInBackground 返回后服务器应已就绪")
    @Test
    void testStartInBackgroundReturnsReadyServer() {
        serverThread = nioServer.startInBackground();

        assertTrue(nioServer.isRunning(), "返回时服务器应已进入运行状态");
        assertNotNull(nioServer.getSelector(), "返回时 selector 应已创建");
        assertTrue(nioServer.getPort() > 0, "绑定端口 0 时应由操作系统分配非零端口");
    }

    @DisplayName("startInBackground 返回后客户端应立即能连接")
    @Test
    void testClientCanConnectImmediately() throws IOException {
        serverThread = nioServer.startInBackground();

        try (Socket client = new Socket()) {
            client.connect(new InetSocketAddress("127.0.0.1", nioServer.getPort()), 2000);
            assertTrue(client.isConnected(), "返回后应立即能建立 TCP 连接");
        }
    }

    @DisplayName("stop 后服务器停止、后台线程退出、资源关闭")
    @Test
    void testStopShutsDownServer() throws InterruptedException {
        serverThread = nioServer.startInBackground();
        assertTrue(nioServer.isRunning());

        nioServer.stop();

        assertFalse(nioServer.isRunning(), "stop 后不应处于运行状态");
        serverThread.join(2000);
        assertFalse(serverThread.isAlive(), "stop 后后台线程应退出");
        assertNotNull(nioServer.getSelector(), "selector 字段应仍持有引用");
        assertFalse(nioServer.getSelector().isOpen(), "stop 后 selector 应已关闭");
    }

    @DisplayName("启动过程中并发 stop 不会遗留停不掉的服务器")
    @Test
    void testStopDuringStartupDoesNotLeak() throws InterruptedException {
        Thread stopper = new Thread(nioServer::stop, "stopper");
        stopper.start();
        serverThread = nioServer.startInBackground();
        stopper.join(2000);

        serverThread.join(2000);
        assertFalse(serverThread.isAlive(), "无论 stop 先到还是后到，后台线程都应退出");
        assertFalse(nioServer.isRunning(), "并发 stop 后不应处于运行状态");
    }

    @DisplayName("端口被占用时 startInBackground 应抛出启动失败异常")
    @Test
    void testStartFailsWhenPortOccupied() throws IOException {
        try (ServerSocket holder = new ServerSocket(0)) {
            int occupiedPort = holder.getLocalPort();

            NioServer conflicting = new NioServer(occupiedPort);
            assertThrows(IllegalStateException.class, conflicting::startInBackground,
                    "端口被占用时启动失败应能被调用方感知");
        }
    }
}