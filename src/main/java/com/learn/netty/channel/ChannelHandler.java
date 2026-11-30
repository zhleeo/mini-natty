package com.learn.netty.channel;

/**
 * 处理或拦截 I/O 事件的组件。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.ChannelHandler}，是业务逻辑的载体。多个 handler
 * 被串成一条 {@link ChannelPipeline}，事件在其中按顺序流动，每个 handler 处理后决定是继续转发
 * 还是终止传播。入站事件由 {@link ChannelInboundHandler} 处理，出站操作由
 * {@link ChannelOutboundHandler} 处理。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see ChannelPipeline
 * @see ChannelHandlerContext
 */
public interface ChannelHandler {

    /**
     * handler 被加入 pipeline 时回调。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @throws Exception 回调处理异常
     */
    void handlerAdded(ChannelHandlerContext ctx) throws Exception;

    /**
     * handler 从 pipeline 中移除时回调。
     *
     * @param ctx 关联的 {@link ChannelHandlerContext}
     * @throws Exception 回调处理异常
     */
    void handlerRemoved(ChannelHandlerContext ctx) throws Exception;

}