package com.learn.netty.bio;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

@DisplayName("多客户端并发测试")
public class MultiThreadBioServerTest {

    private static final int PORT = 9999;
    private static final int THREAD_POOL_SIZE = 5;
    private static final Logger log = LoggerFactory.getLogger(MultiThreadBioServerTest.class);
    private MultiThreadBioServer server;

    @BeforeEach
    void setUp() {
        server = new MultiThreadBioServer(PORT, THREAD_POOL_SIZE);
        server.startInBackground();
    }

    @AfterEach
    void tearDown() {
        server.stop();
    }

    @DisplayName("服务器启动与停止")
    @Test
    void testServerStartAndStop() {
        assertTrue(server.isRunning());
        assertEquals(PORT, server.getPort());

        server.stop();

        assertFalse(server.isRunning());
    }

    @DisplayName("多客户端并发通信")
    @Test
    void testMultiClientConcurrent() throws Exception {
        assertTrue(server.isRunning());
        assertEquals(3, runConcurrentClients(3));
    }

    @DisplayName("客户端数超过线程池大小时仍能全部处理")
    @Test
    void testMoreClientsThanThreadPool() throws Exception {
        assertEquals(8, runConcurrentClients(8));
    }

    @DisplayName("真实并发：一个客户端保持连接时另一个仍能及时得到响应")
    @Test
    void testServerHandlesClientsConcurrently() throws Exception {
        try (Socket first = new Socket("localhost", PORT);
             PrintWriter firstWriter = new PrintWriter(first.getOutputStream(), true);
             BufferedReader firstReader = new BufferedReader(new InputStreamReader(first.getInputStream()))) {

            firstWriter.println("hello from first");
            assertEquals("hello, mini-netty", firstReader.readLine());
            // first 连接保持打开，服务端工作线程继续阻塞等待下一条消息

            try (Socket second = new Socket("localhost", PORT)) {
                second.setSoTimeout(3000);
                PrintWriter secondWriter = new PrintWriter(second.getOutputStream(), true);
                BufferedReader secondReader = new BufferedReader(new InputStreamReader(second.getInputStream()));
                secondWriter.println("hello from second");
                assertEquals("hello, mini-netty", secondReader.readLine());
            }
        }
    }

    @DisplayName("同一连接上发送多条消息")
    @Test
    void testMultipleMessagesOnSameConnection() throws Exception {
        try (SimpleBioClient client = new SimpleBioClient("localhost", PORT)) {
            client.connect();
            assertEquals("hello, mini-netty", client.sendAndReceiveMessage("first"));
            assertEquals("hello, mini-netty", client.sendAndReceiveMessage("second"));
            assertEquals("hello, mini-netty", client.sendAndReceiveMessage("third"));
        }
    }

    @DisplayName("客户端关闭后活跃连接数归零")
    @Test
    void testActiveConnectionsReturnsToZero() throws Exception {
        try (SimpleBioClient client = new SimpleBioClient("localhost", PORT)) {
            client.connect();
            assertEquals("hello, mini-netty", client.sendAndReceiveMessage("hello"));
            waitFor("活跃连接数应变为 1", () -> server.getActiveConnections() == 1);
        }
        waitFor("客户端关闭后活跃连接数应归零", () -> server.getActiveConnections() == 0);
    }

    @DisplayName("stop 后拒绝新连接")
    @Test
    void testRejectNewConnectionAfterStop() {
        server.stop();
        assertFalse(server.isRunning());
        assertThrows(IOException.class, () -> new Socket("localhost", PORT).close());
    }

    @DisplayName("stop 关闭阻塞中的客户端连接，工作线程退出")
    @Test
    void testStopClosesBlockedClientThread() throws Exception {
        SimpleBioClient client = new SimpleBioClient("localhost", PORT);
        client.connect();
        try {
            assertEquals("hello, mini-netty", client.sendAndReceiveMessage("hello"));
            waitFor("工作线程应已登记连接", () -> server.getActiveConnections() == 1);

            server.stop();

            waitFor("stop 后工作线程应退出并释放连接计数", () -> server.getActiveConnections() == 0);
            assertFalse(server.isRunning());
        } finally {
            client.close();
        }
    }

    private int runConcurrentClients(int clientCount) throws Exception {
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch completeLatch = new CountDownLatch(clientCount);
        AtomicInteger successCount = new AtomicInteger(0);
        ExecutorService clientPool = Executors.newFixedThreadPool(clientCount);

        try {
            for (int i = 0; i < clientCount; i++) {
                final int clientId = i;
                clientPool.submit(() -> {
                    try {
                        startLatch.await();
                        try (SimpleBioClient client = new SimpleBioClient("localhost", PORT)) {
                            client.connect();
                            String response = client.sendAndReceiveMessage("hello from client " + clientId);
                            if ("hello, mini-netty".equals(response)) {
                                successCount.incrementAndGet();
                            }
                        } catch (IOException e) {
                            log.error("client {} error:{}", clientId, e.getMessage());
                        } finally {
                            completeLatch.countDown();
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }

            startLatch.countDown();
            assertTrue(completeLatch.await(10, TimeUnit.SECONDS), "客户端未在超时时间内全部完成");
            return successCount.get();
        } finally {
            clientPool.shutdownNow();
        }
    }

    private void waitFor(String message, BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(50);
        }
        fail(message);
    }
}