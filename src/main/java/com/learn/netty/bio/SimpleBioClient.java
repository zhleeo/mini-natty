package com.learn.netty.bio;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;

/**
 * 基于 {@link Socket} 实现的 BIO（Blocking I/O）客户端。
 *
 * <p>连接服务器后，逐行发送消息并读取服务器回复。
 * {@code connect()} 建立连接、{@code readLine()} 读取回复均为阻塞操作。</p>
 *
 * @author zhangli
 * @date 2026/11/22
 * @see java.net.Socket
 */
public class SimpleBioClient implements AutoCloseable{

    /** 日志记录器。 */
    private static final Logger log = LoggerFactory.getLogger(SimpleBioClient.class);

    /** 服务器主机名。 */
    private final String host;

    /** 服务器端口。 */
    private final int port;

    /** 与服务器建立连接的客户端套接字。 */
    private Socket socket;

    /** 从服务器读取数据的缓冲读取器。 */
    private BufferedReader reader;

    /** 向服务器发送数据的打印写入器（autoFlush=true，println() 立即刷新）。 */
    private PrintWriter writer;

    /**
     * 构造客户端。
     *
     * @param host 服务器主机名
     * @param port 服务器端口
     */
    public SimpleBioClient(String host, int port) {
        this.host = host;
        this.port = port;
    }

    /**
     * 连接服务器，并初始化输入输出流。
     *
     * @throws IOException 连接失败或获取流失败
     */
    public void connect() throws IOException {
        // 建立 TCP 连接
        socket = new Socket(host, port);
        reader = new BufferedReader(new InputStreamReader(socket.getInputStream()));
        // autoFlush=true：println() 立即刷新到服务器
        writer = new PrintWriter(socket.getOutputStream(), true);
        log.info("simple client connect to {}:{} success", host, port);
    }

    /**
     * 发送一条消息，不等待回复。
     *
     * @param msg 待发送的消息
     * @throws IOException 连接未建立或发送失败
     */
    public void sendMessage(String msg) throws IOException {
        ensureConnected();
        log.info("simple client send message [{}] to {}:{}", msg, host, port);
        writer.println(msg);
    }

    /**
     * 发送消息并阻塞读取服务器回复。
     *
     * @param msg 待发送的消息
     * @return 服务器回复内容，服务器断开（EOF）时返回 {@code null}
     * @throws IOException 连接未建立或读写失败
     */
    public String sendAndReceiveMessage(String msg) throws IOException {
        ensureConnected();
        log.info("simple client send message [{}] to {}:{}", msg, host, port);
        writer.println(msg);
        // readLine() 阻塞读取一行；服务器断开（EOF）时返回 null
        String response = reader.readLine();
        log.info("simple client receive response [{}] from {}:{}", response, host, port);
        return response;
    }

    /**
     * 判断客户端是否已连接。
     *
     * @return {@code true} 表示已连接且未关闭
     */
    public boolean isConnected() {
        return socket != null && socket.isConnected() && !socket.isClosed();
    }

    /**
     * 关闭输入输出流与套接字，释放资源。
     */
    @Override
    public void close() {
        try {
            if(reader != null) {
                reader.close();
            }
            if(writer != null) {
                writer.close();
            }
            if(socket != null && !socket.isClosed()) {
                socket.close();
                log.info("simple client close socket");
            }
        } catch (IOException e) {
            log.error("simple client close socket error:{}" + e.getMessage());
        }
    }

    /**
     * 判断客户端套接字是否已关闭。
     *
     * @return {@code true} 表示已关闭或从未建立连接
     */
    public boolean isClosed() {
        return socket == null || socket.isClosed();
    }

    /**
     * 校验连接状态，未连接时抛出异常。
     *
     * @throws IOException 连接未建立
     */
    private void ensureConnected() throws IOException {
        if (socket == null || socket.isClosed()) {
            throw new IOException("socket not connected");
        }
    }

    /**
     * 程序入口，连接本机 8080 端口，交互式发送消息，输入 {@code quit} 退出。
     *
     * @param args 命令行参数（未使用）
     * @throws Exception 连接或读写失败
     */
    public static void main(String[] args) throws Exception {
        String host = "127.0.0.1";
        int port = 8080;
        // try-with-resources：退出时自动关闭客户端与控制台输入流
        try (SimpleBioClient client = new SimpleBioClient(host, port);
             BufferedReader console = new BufferedReader(new InputStreamReader(System.in));
        ){
            client.connect();
            log.info("send message to server. close when input quit");

            String input;
            while((input = console.readLine()) != null) {
                if("quit".equals(input)) {
                    break;
                }
                client.sendAndReceiveMessage(input);
            }
        }
    }
}