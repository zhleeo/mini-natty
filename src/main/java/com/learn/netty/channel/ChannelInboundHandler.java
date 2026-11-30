package com.learn.netty.channel;

/**
 * 处理入站事件的 {@link ChannelHandler}。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.ChannelInboundHandler}。入站事件指「从远端而来」的
 * 事件：连接建立 / 断开、收到数据、异常等。它们由 I/O 线程触发，沿 pipeline 从前往后传播。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see ChannelHandler
 * @see ChannelOutboundHandler
 */
public interface ChannelInboundHandler extends ChannelHandler {

    /**
     * Channel 注册到 {@link EventLoop} 完成时回调。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @throws Exception 回调处理异常
     */
    void channelRegistered(ChannelHandlerContext ctx) throws Exception;

    /**
     * Channel 从 {@link EventLoop} 注销时回调。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @throws Exception 回调处理异常
     */
    void channelUnregistered(ChannelHandlerContext ctx) throws Exception;

    /**
     * Channel 已激活（如 TCP 连接建立成功）时回调。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @throws Exception 回调处理异常
     */
    void channelActive(ChannelHandlerContext ctx) throws Exception;

    /**
     * Channel 已失活（如对端关闭连接）时回调。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @throws Exception 回调处理异常
     */
    void channelInactive(ChannelHandlerContext ctx) throws Exception;

    /**
     * 读到一个消息时回调。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @param msg 读到的消息
     * @throws Exception 回调处理异常
     */
    void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception;

    /**
     * 本轮读操作完成时回调。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @throws Exception 回调处理异常
     */
    void channelReadComplete(ChannelHandlerContext ctx) throws Exception;

    /**
     * 处理过程中抛出异常时回调。
     *
     * @param ctx   关联的 {@link ChannelHandlerContext}
     * @param cause 异常原因
     * @throws Exception 回调处理异常
     */
    void exceptionCaught(ChannelHandlerContext ctx, Throwable cause) throws Exception;

}