package com.learn.netty.nio;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.channels.CancelledKeyException;
import java.nio.channels.ClosedChannelException;
import java.nio.channels.ClosedSelectorException;
import java.nio.channels.IllegalBlockingModeException;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.util.Iterator;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link NioSelectorDemo} 的单元测试。
 *
 * <p>测试分两类：一类验证演示方法的可观测返回值；另一类直接验证 Selector 的关键语义
 * （注册约束、key 有效性、selectedKeys 不会被自动清空等），把注释里的结论变成可回归的断言。</p>
 *
 * @author zhangli
 * @date 2026/11/28
 */
@DisplayName("NIO Selector 演示测试")
public class NioSelectorDemoTest {

    @DisplayName("单通道注册：Selector 上应有 1 个已注册通道")
    @Test
    void testDemonstrateSelector() throws IOException {
        assertEquals(1, NioSelectorDemo.demonstrateSelector());
    }

    @DisplayName("多通道注册：Selector 上应有 3 个已注册通道")
    @Test
    void testDemonstrateMultipleChannels() throws IOException {
        assertEquals(3, NioSelectorDemo.demonstrateMultipleChannels());
    }

    @DisplayName("事件循环：应处理 ACCEPT 与 READ 两个事件并读到客户端数据")
    @Test
    void testDemonstrateEventLoop() throws IOException {
        NioSelectorDemo.EventLoopResult result = NioSelectorDemo.demonstrateEventLoop();

        assertTrue(result.port() > 0, "服务端应绑定到操作系统分配的非零端口");
        assertEquals(1, result.acceptCount(), "应恰好处理 1 次 OP_ACCEPT");
        assertEquals(1, result.readCount(), "应恰好处理 1 次 OP_READ");
        assertEquals(2, result.envelopeCount(), "事件总数应为 ACCEPT + READ = 2");
        assertEquals("Hello, Selector!", result.receivedData(), "应完整读到客户端发送的数据");
    }

    @DisplayName("注册返回的 key 应持有通道、Selector 与关注事件")
    @Test
    void testRegisterReturnsBoundKey() throws IOException {
        try (Selector selector = Selector.open();
             ServerSocketChannel serverChannel = ServerSocketChannel.open()) {

            serverChannel.configureBlocking(false);
            serverChannel.bind(new InetSocketAddress(0));

            SelectionKey key = serverChannel.register(selector, SelectionKey.OP_ACCEPT);

            assertTrue(key.isValid(), "通道未关闭且未取消时 key 应有效");
            assertEquals(SelectionKey.OP_ACCEPT, key.interestOps(), "关注事件应为 OP_ACCEPT");
            assertSame(serverChannel, key.channel(), "key 应指向注册时的通道");
            assertSame(selector, key.selector(), "key 应指向注册时的 Selector");
        }
    }

    @DisplayName("attach 挂载的对象应能通过 attachment 取回")
    @Test
    void testAttachAndRetrieve() throws IOException {
        try (Selector selector = Selector.open();
             ServerSocketChannel serverChannel = ServerSocketChannel.open()) {

            serverChannel.configureBlocking(false);
            serverChannel.bind(new InetSocketAddress(0));

            SelectionKey key = serverChannel.register(selector, SelectionKey.OP_ACCEPT);
            assertNull(key.attachment(), "未 attach 时 attachment 应为 null");

            key.attach("Server-0");
            assertEquals("Server-0", key.attachment());

            key.attach("Server-1");
            assertEquals("Server-1", key.attachment(), "再次 attach 应覆盖旧值");
        }
    }

    @DisplayName("阻塞通道注册到 Selector 应抛 IllegalBlockingModeException")
    @Test
    void testRegisterBlockingChannelThrows() throws IOException {
        try (Selector selector = Selector.open();
             ServerSocketChannel serverChannel = ServerSocketChannel.open()) {

            serverChannel.bind(new InetSocketAddress(0));

            assertThrows(IllegalBlockingModeException.class,
                    () -> serverChannel.register(selector, SelectionKey.OP_ACCEPT),
                    "默认阻塞的通道不允许注册到 Selector");
        }
    }

    @DisplayName("selectedKeys 不会自动清空：旧的 key 会残留在集合中")
    @Test
    void testSelectedKeysNotAutoCleared() throws IOException {
        try (Selector selector = Selector.open();
             ServerSocketChannel serverChannel = ServerSocketChannel.open();
             SocketChannel clientChannel = SocketChannel.open()) {

            serverChannel.configureBlocking(false);
            serverChannel.bind(new InetSocketAddress(0));
            int port = serverChannel.socket().getLocalPort();
            serverChannel.register(selector, SelectionKey.OP_ACCEPT);

            clientChannel.configureBlocking(false);
            clientChannel.connect(new InetSocketAddress("localhost", port));

            assertEquals(1, selector.select(2000), "客户端连接后应有 1 个通道就绪");
            Set<SelectionKey> selectedKeys = selector.selectedKeys();
            assertEquals(1, selectedKeys.size());

            // 关键语义：不调用 remove 时，第二次 select 返回 0（同一事件不重复计入返回值），
            // 但 selectedKeys 中的旧 key 并不会被自动清空，仍然残留在集合里。
            // 因此若每次 select 后都遍历 selectedKeys，残留的 key 会被重复处理，必须手动移除。
            assertEquals(0, selector.select(2000), "已就绪的旧 key 不会再次计入返回值");
            assertEquals(1, selector.selectedKeys().size(), "selectedKeys 不会自动清空，旧 key 仍残留");

            Iterator<SelectionKey> iterator = selector.selectedKeys().iterator();
            while (iterator.hasNext()) {
                iterator.next();
                iterator.remove();
            }
            assertEquals(0, selector.selectedKeys().size(), "手动移除后集合应为空");
        }
    }

    @DisplayName("Iterator.remove 连续调用两次应抛 IllegalStateException")
    @Test
    void testIteratorRemoveTwiceThrows() throws IOException {
        try (Selector selector = Selector.open();
             ServerSocketChannel serverChannel = ServerSocketChannel.open();
             SocketChannel clientChannel = SocketChannel.open()) {

            serverChannel.configureBlocking(false);
            serverChannel.bind(new InetSocketAddress(0));
            int port = serverChannel.socket().getLocalPort();
            serverChannel.register(selector, SelectionKey.OP_ACCEPT);

            clientChannel.configureBlocking(false);
            clientChannel.connect(new InetSocketAddress("localhost", port));

            assertEquals(1, selector.select(2000));

            Iterator<SelectionKey> iterator = selector.selectedKeys().iterator();
            iterator.next();
            iterator.remove();

            assertThrows(IllegalStateException.class, iterator::remove,
                    "同一个 next() 之后重复 remove 会抛 IllegalStateException");
        }
    }

    @DisplayName("Selector 关闭后 key 失效，访问 keys 抛 ClosedSelectorException")
    @Test
    void testSelectorCloseInvalidatesKeys() throws IOException {
        Selector selector = Selector.open();
        ServerSocketChannel serverChannel = ServerSocketChannel.open();
        serverChannel.configureBlocking(false);
        serverChannel.bind(new InetSocketAddress(0));

        SelectionKey key = serverChannel.register(selector, SelectionKey.OP_ACCEPT);
        assertTrue(key.isValid());

        selector.close();
        serverChannel.close();

        assertFalse(key.isValid(), "Selector 关闭后 key 应失效");
        assertThrows(CancelledKeyException.class, key::interestOps,
                "失效的 key 读取 interestOps 会抛 CancelledKeyException");
        assertThrows(ClosedSelectorException.class, selector::keys,
                "已关闭的 Selector 调用 keys() 会抛 ClosedSelectorException");
    }

    @DisplayName("通道关闭后对应 key 失效，再次注册抛 ClosedChannelException")
    @Test
    void testClosedChannelKeyInvalid() throws IOException {
        try (Selector selector = Selector.open()) {
            ServerSocketChannel serverChannel = ServerSocketChannel.open();
            serverChannel.configureBlocking(false);
            serverChannel.bind(new InetSocketAddress(0));

            SelectionKey key = serverChannel.register(selector, SelectionKey.OP_ACCEPT);
            serverChannel.close();

            assertFalse(key.isValid(), "通道关闭后 key 应失效");
            assertThrows(ClosedChannelException.class,
                    () -> serverChannel.register(selector, SelectionKey.OP_ACCEPT),
                    "已关闭的通道不能再注册到 Selector");
        }
    }

    @DisplayName("bind 到端口 0 时由操作系统分配可用端口")
    @Test
    void testBindEphemeralPort() throws IOException {
        try (ServerSocketChannel serverChannel = ServerSocketChannel.open()) {
            serverChannel.configureBlocking(false);
            serverChannel.bind(new InetSocketAddress(0));

            int port = serverChannel.socket().getLocalPort();
            assertTrue(port > 0 && port <= 65535, "应分配到合法的端口号");
            assertNotNull(serverChannel.getLocalAddress());
        }
    }
}