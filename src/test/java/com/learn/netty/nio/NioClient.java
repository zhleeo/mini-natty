package com.learn.netty.nio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;

/**
 * 基于 NIO {@link SocketChannel} 的阻塞式客户端。
 *
 * <p>与 STEP-06 的 {@link NioServer}（非阻塞 + Selector）配套，用于演示客户端如何用
 * NIO 的 Channel 建立连接并收发数据。这里有意使用<strong>阻塞模式</strong>：客户端是
 * 同步的「发一条、收一条」请求-响应模型，阻塞的 {@code connect()} / {@code write()} /
 * {@code read()} 与之天然对应，代码最简单也最不易出错。</p>
 *
 * <p>阻塞与非阻塞 {@code connect()} 的差异见 {@link #connect()} 的说明；这也是本类最初的
 * 一个 bug 来源——非阻塞 connect 立即返回，未等连接建立就进入收发，表现为「连不上」。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see java.nio.channels.SocketChannel
 */
public class NioClient implements AutoCloseable {

    /** 日志记录器。 */
    private static final Logger log = LoggerFactory.getLogger(NioClient.class);

    /** 服务器主机名。 */
    private final String host;

    /** 服务器端口。 */
    private final int port;

    /** 与服务器通信的通道。 */
    private SocketChannel channel;

    /**
     * 构造客户端。
     *
     * @param host 服务器主机名
     * @param port 服务器端口
     */
    public NioClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * 建立到服务器的连接（阻塞）。
     *
     * <p>这里使用阻塞模式的 connect：{@code SocketChannel.connect()} 在阻塞模式下会一直阻塞
     * 到连接建立成功（返回 {@code true}）或失败（抛 {@link IOException}）。</p>
     *
     * <p>对比：若先调用 {@code configureBlocking(false)} 切到非阻塞，{@code connect()} 会
     * 立即返回（通常返回 {@code false}），此时连接尚未建立、{@code isConnected()} 仍为
     * {@code false}，必须再等 {@code OP_CONNECT} 就绪后调用 {@code finishConnect()} 才算真正
     * 连上。本类最初正是漏了这一步，导致后续 {@code ensureConnected()} 抛「channel is non
     * connected」。</p>
     *
     * @throws IOException 连接失败（服务器未监听、端口不可达等）
     */
    public void connect() throws IOException {
        channel = SocketChannel.open();
        channel.configureBlocking(true);
        channel.connect(new InetSocketAddress(host, port));
        log.info("nio client connect to " + host + ":" + port);
    }

    /**
     * 发送一条消息并阻塞读取一条响应。
     *
     * <p>阻塞模式下 {@code write()} 会把缓冲区剩余字节全部写出，{@code read()} 则阻塞到至少
     * 读到 1 字节（或对端关闭返回 -1）。</p>
     *
     * @param message 待发送的消息
     * @return 读到的响应字符串；对端直接关闭（读到 EOF）时返回 {@code null}
     * @throws IOException 通道未连接、写出或读取失败
     */
    public String sendAndReceive(String message) throws IOException {

        ensureConnected();

        ByteBuffer writeBuffer = ByteBuffer.wrap(message.getBytes(StandardCharsets.UTF_8));
        channel.write(writeBuffer);
        log.info("nio client send message {}", message);

        ByteBuffer readBuffer = ByteBuffer.allocate(1024);
        int bytesRead = channel.read(readBuffer);

        if (bytesRead > 0) {
            readBuffer.flip();
            byte[] data = new byte[readBuffer.remaining()];
            readBuffer.get(data);
            String response = new String(data, StandardCharsets.UTF_8).trim();
            log.info("nio client receive response {}", response);
            return response;
        }

        return null;
    }

    /**
     * 校验通道已连接，未连接时抛出 {@link IOException}。
     *
     * @throws IOException 通道为 {@code null} 或尚未连接
     */
    private void ensureConnected() throws IOException {
        if (channel == null || !channel.isConnected()) {
            throw new IOException("channel is non connected");
        }
    }

    /**
     * 判断通道是否已建立连接。
     *
     * @return {@code true} 表示通道已连接；注意这只表示「连接已建立」，不代表链路仍存活
     */
    public boolean isConnected() {
        return channel != null && channel.isConnected();
    }

    /**
     * 关闭通道，释放资源。
     */
    @Override
    public void close() {
        if (channel != null && channel.isOpen()) {
            try {
                channel.close();
                log.info("nio client close channel");
            } catch (IOException e) {
                log.error("nio client close channel failed", e.getMessage());
            }
        }
    }

    /**
     * 交互式客户端入口：连接 8080 端口，逐行发送并打印响应，输入 quit 退出。
     *
     * @param args 命令行参数（未使用）
     * @throws IOException 连接或读写失败
     */
    public static void main(String[] args) throws IOException {
        String host = "127.0.0.1";
        int port = 8080;

        try(
                NioClient client = new NioClient(host, port);
                BufferedReader console = new BufferedReader(new InputStreamReader(System.in));
                ) {
            client.connect();
            log.info("nio client send message(input quit to exit)");

            String input;
            while((input = console.readLine()) != null) {
                if(input.equals("quit")) {
                    break;
                }
                String response = client.sendAndReceive(input);
                log.info("nio client receive response {}", response);
            }
        }
    }
}