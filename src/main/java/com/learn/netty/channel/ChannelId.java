package com.learn.netty.channel;

/**
 * 通道的唯一标识。
 *
 * <p>每个 {@link Channel} 都持有一个全局唯一的 {@code ChannelId}，用于日志、排查和区分
 * 不同连接。对标 Netty 的 {@code io.netty.channel.ChannelId}，提供短文本与长文本两种表示，
 * 分别适用于日志打印与需要全局唯一性的场景。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see Channel
 */
public interface ChannelId {

    /**
     * 返回长文本形式的标识，保证全局唯一。
     *
     * @return 长文本标识，通常形如 {@code "主机名-进程ID-时间戳-计数器"}
     */
    String asLongText();

    /**
     * 返回短文本形式的标识，可读性优先，通常用于日志输出。
     *
     * @return 短文本标识，不保证全局唯一
     */
    String asShortText();

}