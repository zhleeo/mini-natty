package com.learn.netty.channel;

import java.util.concurrent.Future;

/**
 * 异步 I/O 操作的结果容器。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.ChannelFuture}。Netty 中所有 I/O 操作（connect、
 * bind、write、close 等）都是异步的：调用后立即返回一个 {@code ChannelFuture}，操作真正的完成
 * 状态（成功 / 失败 / 失败原因）会在该 future 上异步填充。调用方既可以用 {@link #sync()} /
 * {@link #await()} 阻塞等待，也可以用 {@link #addListener(ChannelFutureListener)} 注册回调。</p>
 *
 * <p>继承 {@link Future} 但语义略有差异：{@code Future.get()} 会在失败时抛执行异常，而这里用
 * {@link #cause()} 单独暴露失败原因，{@code isDone()} 只表示「操作已结束」。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see ChannelFutureListener
 * @see ChannelPromise
 */
public interface ChannelFuture extends Future<Void> {

    /**
     * 返回本次操作关联的 Channel。
     *
     * @return 关联的 {@link Channel}
     */
    Channel channel();

    /**
     * 判断操作是否成功完成。
     *
     * @return {@code true} 表示操作成功；未完成或已失败均返回 {@code false}
     */
    boolean isSuccess();

    /**
     * 返回操作失败的原因。
     *
     * @return 失败原因；未失败（成功或未完成）时返回 {@code null}
     */
    Throwable cause();

    /**
     * 注册一个完成回调。
     *
     * <p>若操作已完成，回调会被立即执行。</p>
     *
     * @param listener 完成时触发的回调
     * @return 当前 future，便于链式调用
     */
    ChannelFuture addListener(ChannelFutureListener listener);

    /**
     * 阻塞等待操作完成；若操作失败则把 {@link #cause()} 包装后抛出。
     *
     * @return 当前 future
     * @throws InterruptedException 等待被中断
     */
    ChannelFuture sync() throws InterruptedException;

    /**
     * 阻塞等待操作完成，即使失败也不抛出异常。
     *
     * @return 当前 future
     * @throws InterruptedException 等待被中断
     */
    ChannelFuture await() throws InterruptedException;

}