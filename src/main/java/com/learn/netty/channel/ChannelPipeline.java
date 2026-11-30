package com.learn.netty.channel;

/**
 * {@link ChannelHandler} 链的容器。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.ChannelPipeline}，是「责任链模式」的体现：入站事件
 * 从链头向链尾传播（{@code fire*} 系列），出站操作从链尾向链头传播。每个 handler 都可以处理
 * 事件、改写数据，或决定是否继续向下传播。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see ChannelHandler
 * @see ChannelHandlerContext
 */
public interface ChannelPipeline {

    /**
     * 把 handler 添加到链头。
     *
     * @param name    handler 名称，需在 pipeline 内唯一
     * @param handler 待添加的 handler
     * @return 当前 pipeline，便于链式调用
     */
    ChannelPipeline addFirst(String name, ChannelHandler handler);

    /**
     * 把 handler 添加到链尾。
     *
     * @param name    handler 名称，需在 pipeline 内唯一
     * @param handler 待添加的 handler
     * @return 当前 pipeline，便于链式调用
     */
    ChannelPipeline addLast(String name, ChannelHandler handler);

    /**
     * 从 pipeline 中移除指定 handler。
     *
     * @param handler 待移除的 handler
     * @return 当前 pipeline，便于链式调用
     */
    ChannelPipeline remove(ChannelHandler handler);

    /**
     * 返回本 pipeline 所属的 Channel。
     *
     * @return {@link Channel}
     */
    Channel channel();

    /**
     * 从链头开始传播「读到一个消息」事件。
     *
     * @param msg 读到的消息
     * @return 当前 pipeline，便于链式调用
     */
    ChannelPipeline fireChannelRead(Object msg);

    /**
     * 从链头开始传播「Channel 已激活」事件。
     *
     * @return 当前 pipeline，便于链式调用
     */
    ChannelPipeline fireChannelActive();

    /**
     * 从链头开始传播「Channel 已失活」事件。
     *
     * @return 当前 pipeline，便于链式调用
     */
    ChannelPipeline fireChannelInactive();

    /**
     * 从链头开始传播异常事件。
     *
     * @param cause 异常原因
     * @return 当前 pipeline，便于链式调用
     */
    ChannelPipeline fireExceptionCaught(Throwable cause);

}