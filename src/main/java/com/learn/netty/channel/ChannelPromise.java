package com.learn.netty.channel;

/**
 * 可写的 {@link ChannelFuture}。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.ChannelPromise}。普通的 {@link ChannelFuture} 对调用
 * 方是只读的（只能等待 / 监听结果），而 {@code ChannelPromise} 提供给真正执行 I/O 操作的那一方，
 * 用于在操作完成后「写入」结果（成功或失败）。I/O 操作会创建一个 promise 传给 handler，handler
 * 处理完后调用 {@link #setSuccess()} / {@link #setFailure(Throwable)} 通知等待者。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see ChannelFuture
 */
public interface ChannelPromise extends ChannelFuture {

    /**
     * 标记为成功。
     *
     * @return 当前 promise
     * @throws IllegalStateException 若 promise 已完成（结果不可重复设置）
     */
    ChannelPromise setSuccess();

    /**
     * 尝试标记为成功；若已完成则返回 {@code false} 而不抛异常。
     *
     * @return {@code true} 表示标记成功，{@code false} 表示 promise 已完成
     */
    boolean trySuccess();

    /**
     * 标记为失败。
     *
     * @param cause 失败原因
     * @return 当前 promise
     * @throws IllegalStateException 若 promise 已完成（结果不可重复设置）
     */
    ChannelPromise setFailure(Throwable cause);

    @Override
    ChannelPromise addListener(ChannelFutureListener listener);

    @Override
    ChannelPromise sync() throws InterruptedException;

    @Override
    ChannelPromise await() throws InterruptedException;

}