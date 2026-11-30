package com.learn.netty.channel;

/**
 * {@link ChannelHandler} 与 {@link ChannelPipeline} 之间的关联对象。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.ChannelHandlerContext}。handler 不直接持有 pipeline
 * 或 channel，而是通过 ctx 与它们交互：既能读取上下文信息（channel、executor、name 等），又能
 * 触发事件沿 pipeline 向下一个 handler 传播（{@code fire*} 系列）。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see ChannelHandler
 * @see ChannelPipeline
 */
public interface ChannelHandlerContext {

    /**
     * 返回关联的 Channel。
     *
     * @return {@link Channel}
     */
    Channel channel();

    /**
     * 返回承载该 Channel 的事件循环。
     *
     * @return {@link EventLoop}
     */
    EventLoop executor();

    /**
     * 返回本 handler 在 pipeline 中的名称。
     *
     * @return handler 名称
     */
    String name();

    /**
     * 返回本 ctx 绑定的 handler。
     *
     * @return {@link ChannelHandler}
     */
    ChannelHandler handler();

    /**
     * 返回所属的 pipeline。
     *
     * @return {@link ChannelPipeline}
     */
    ChannelPipeline pipeline();

    /**
     * 向 pipeline 中下一个入站 handler 传播「读到一个消息」事件。
     *
     * @param msg 读到的消息
     * @return 当前 ctx，便于链式调用
     */
    ChannelHandlerContext fireChannelRead(Object msg);

    /**
     * 传播「Channel 已激活」事件。
     *
     * @return 当前 ctx，便于链式调用
     */
    ChannelHandlerContext fireChannelActive();

    /**
     * 传播「Channel 已失活」事件。
     *
     * @return 当前 ctx，便于链式调用
     */
    ChannelHandlerContext fireChannelInactive();

    /**
     * 向出站方向写出一个消息（异步）。
     *
     * @param msg 待写出的消息
     * @return 表示写出结果的 {@link ChannelFuture}
     */
    ChannelFuture write(Object msg);

    /**
     * 刷新出站缓冲，把已写入的数据真正发送出去。
     *
     * @return 当前 ctx，便于链式调用
     */
    ChannelHandlerContext flush();

    /**
     * 写出并立即刷新（write + flush 的便捷组合）。
     *
     * @param msg 待写出的消息
     * @return 表示写出结果的 {@link ChannelFuture}
     */
    ChannelFuture writeAndFlush(Object msg);

    /**
     * 异步关闭 Channel。
     *
     * @return 表示关闭结果的 {@link ChannelFuture}
     */
    ChannelFuture close();

}