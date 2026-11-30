package com.learn.netty.nio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link NioClient} 的连接与收发测试。
 *
 * <p>重点覆盖阻塞 {@code connect()} 的「返回即连上」语义，以及收发在阻塞模式下的正确性。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 */
@DisplayName("NioClient 测试")
public class NioClientTest {

    @DisplayName("阻塞 connect 返回后应已连上 NioServer")
    @Test
    void testConnectToNioServer() throws IOException, InterruptedException {
        NioServer server = new NioServer(0);
        Thread serverThread = server.startInBackground();
        try (NioClient client = new NioClient("127.0.0.1", server.getPort())) {
            client.connect();
            assertTrue(client.isConnected(), "阻塞 connect 返回后应已建立连接");
        } finally {
            server.stop();
            serverThread.join(2000);
        }
    }

    @DisplayName("sendAndReceive 应收到服务端回显的内容")
    @Test
    void testSendAndReceiveEcho() throws IOException, InterruptedException {
        try (ServerSocket echoServer = new ServerSocket(0)) {
            int port = echoServer.getLocalPort();
            Thread echoThread = startEchoServer(echoServer);
            try (NioClient client = new NioClient("127.0.0.1", port)) {
                client.connect();
                assertEquals("hello", client.sendAndReceive("hello"),
                        "阻塞 read 应收到回显的内容");
            } finally {
                echoThread.join(2000);
            }
        }
    }

    @DisplayName("未连接就调用 sendAndReceive 应抛 IOException")
    @Test
    void testSendAndReceiveWithoutConnectThrows() {
        NioClient client = new NioClient("127.0.0.1", 8080);
        try {
            assertThrows(IOException.class, () -> client.sendAndReceive("hello"),
                    "未连接时发送应失败");
        } finally {
            client.close();
        }
    }

    @DisplayName("close 后 isConnected 应为 false")
    @Test
    void testClose() throws IOException {
        try (ServerSocket server = new ServerSocket(0)) {
            int port = server.getLocalPort();
            NioClient client = new NioClient("127.0.0.1", port);
            try {
                client.connect();
                assertTrue(client.isConnected());

                client.close();
                assertFalse(client.isConnected(), "close 后不应再处于已连接状态");
            } finally {
                client.close();
            }
        }
    }

    /**
     * 启动一个最小回显服务器：读取字节并原样写回，连接关闭时退出。
     *
     * @param server 已绑定的 {@link ServerSocket}
     * @return 承载回显逻辑的后台线程
     */
    private static Thread startEchoServer(ServerSocket server) {
        Thread thread = new Thread(() -> {
            try (Socket socket = server.accept()) {
                InputStream in = socket.getInputStream();
                OutputStream out = socket.getOutputStream();
                byte[] buf = new byte[1024];
                int n;
                while ((n = in.read(buf)) != -1) {
                    out.write(buf, 0, n);
                    out.flush();
                }
            } catch (IOException ignored) {
                // 测试结束关闭连接导致的正常退出
            }
        }, "echo-server");
        thread.setDaemon(true);
        thread.start();
        return thread;
    }
}