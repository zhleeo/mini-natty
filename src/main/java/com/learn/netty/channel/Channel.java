package com.learn.netty.channel;

/**
 * 网络连接的抽象。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.Channel}，表示一个已连接（或待连接）的 I/O 通道，
 * 所有读写、绑定、关闭等操作都通过它发起，且这些操作都是<strong>异步</strong>的：调用后立即
 * 返回 {@link ChannelFuture}，而非阻塞等待结果。</p>
 *
 * <p>当前是最小化定义，仅包含 {@link #id()} 与 {@link #close()}；读、写、绑定、连接、事件
 * 注册等能力会在后续步骤逐步补全。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see ChannelId
 * @see ChannelFuture
 * @see ChannelPipeline
 */
public interface Channel {

    /**
     * 返回本 Channel 的唯一标识。
     *
     * @return {@link ChannelId}
     */
    ChannelId id();

    /**
     * 异步关闭本 Channel。
     *
     * @return 表示关闭操作结果的 {@link ChannelFuture}
     */
    ChannelFuture close();

}