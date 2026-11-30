package com.learn.netty.channel;

/**
 * {@link ChannelFuture} 完成时的回调监听器。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.ChannelFutureListener}，与
 * {@link ChannelFuture#addListener(ChannelFutureListener)} 配合实现异步回调式编程。
 * 它是函数式接口，可用 lambda 实现。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see ChannelFuture
 */
public interface ChannelFutureListener {

    /**
     * 内置监听器：操作完成时关闭对应的 Channel。
     */
    ChannelFutureListener CLOSE = future -> future.channel().close();

    /**
     * 内置监听器：操作失败时才关闭对应的 Channel。
     */
    ChannelFutureListener CLOSE_ON_FAILURE = future -> {
      if(!future.isSuccess()) {
        future.channel().close();
      }
    };

    /**
     * 操作完成时被回调。
     *
     * @param future 已完成的 future，可通过 {@link ChannelFuture#isSuccess()} 与
     *               {@link ChannelFuture#cause()} 判断结果
     */
    void operationComplete(ChannelFuture future);
}