package com.learn.netty.channel;

import java.util.concurrent.Future;

/**
 * {@link EventLoop} 组：管理一组事件循环，负责把 {@link Channel} 分配给某个 {@link EventLoop}。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.EventLoopGroup}，是 Reactor 模型的「多线程」容器：
 * 调用方通过 {@link #register(Channel)} 把一个 Channel 交给组，组内部选择一个 {@link EventLoop}
 * 来承载该 Channel 后续的所有 I/O 事件，从而把大量连接分散到多个线程上处理。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see EventLoop
 * @see Channel
 */
public interface EventLoopGroup {

    /**
     * 从组中选出一个 {@link EventLoop} 来承载新的 Channel。
     *
     * <p>通常采用轮询（round-robin）策略，使连接尽量均匀地分布到各线程。</p>
     *
     * @return 被选中的 {@link EventLoop}
     */
    EventLoop nextEventLoop();

    /**
     * 把 Channel 注册到该组，由组内某个 {@link EventLoop} 接管其后续 I/O 事件。
     *
     * @param channel 待注册的 Channel
     * @return 表示注册结果的异步 {@link ChannelFuture}
     */
    ChannelFuture register(Channel channel);

    /**
     * 优雅关闭：不再接受新任务，处理完已提交任务后逐个关闭 EventLoop。
     *
     * @return 表示关闭过程的异步 {@link Future}
     */
    Future<?> shutdownGracefully();

    /**
     * 判断是否已发起关闭。
     *
     * @return {@code true} 表示已调用关闭，但可能尚未完全终止
     */
    boolean isShutDown();

    /**
     * 判断是否已完全终止。
     *
     * @return {@code true} 表示所有 EventLoop 均已关闭完毕
     */
    boolean isTerminated();
}