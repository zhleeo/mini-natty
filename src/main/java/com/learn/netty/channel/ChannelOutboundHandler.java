package com.learn.netty.channel;

import java.net.SocketAddress;

/**
 * 处理出站操作的 {@link ChannelHandler}。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.ChannelOutboundHandler}。出站操作指「从本端发起」的
 * 操作：bind、connect、write、flush、close 等。它们沿 pipeline 从后往前传播，最终由最底层的
 * 传输实现真正执行。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see ChannelHandler
 * @see ChannelInboundHandler
 */
public interface ChannelOutboundHandler extends ChannelHandler {

    /**
     * 绑定本地地址。
     *
     * @param ctx          关联的 {@link ChannelHandlerContext}
     * @param localAddress 待绑定的本地地址
     * @param promise      可写的 {@link ChannelPromise}，用于通知操作结果
     * @throws Exception 处理异常
     */
    void bind(ChannelHandlerContext ctx, SocketAddress localAddress, ChannelPromise promise) throws Exception;

    /**
     * 连接到远端地址。
     *
     * @param ctx           关联的 {@link ChannelHandlerContext}
     * @param remoteAddress 远端地址
     * @param localAddress  本地地址，可为 {@code null}
     * @param promise       可写的 {@link ChannelPromise}
     * @throws Exception 处理异常
     */
    void connect(ChannelHandlerContext ctx, SocketAddress remoteAddress, SocketAddress localAddress, ChannelPromise promise) throws Exception;

    /**
     * 断开连接。
     *
     * @param ctx     关联的 {@link ChannelHandlerContext}
     * @param promise 可写的 {@link ChannelPromise}
     * @throws Exception 处理异常
     */
    void disconnect(ChannelHandlerContext ctx, ChannelPromise promise) throws Exception;

    /**
     * 关闭 Channel。
     *
     * @param ctx     关联的 {@link ChannelHandlerContext}
     * @param promise 可写的 {@link ChannelPromise}
     * @throws Exception 处理异常
     */
    void close(ChannelHandlerContext ctx, ChannelPromise promise) throws Exception;

    /**
     * 写出消息。
     *
     * @param ctx     关联的 {@link ChannelHandlerContext}
     * @param msg     待写出的消息
     * @param promise 可写的 {@link ChannelPromise}
     * @throws Exception 处理异常
     */
    void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception;

    /**
     * 刷新缓冲，把已写出的数据真正发送出去。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @throws Exception 处理异常
     */
    void flush(ChannelHandlerContext ctx) throws Exception;

    /**
     * 请求从 Channel 读取更多数据（通常用于流量控制 / 背压）。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @throws Exception 处理异常
     */
    void read(ChannelHandlerContext ctx) throws Exception;

}