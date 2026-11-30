package com.learn.netty.channel;

import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 事件循环：单线程的 Reactor，负责处理注册在其上的所有 {@link Channel} 的 I/O 事件与任务。
 *
 * <p>对标 Netty 的 {@code io.netty.channel.EventLoop}。核心思想是「一个线程、一个循环、
 * 多个 Channel」：线程在循环里反复等待 I/O 事件（即 STEP-05 的 {@code select()} 循环），
 * 事件到达后分派给对应的 {@link ChannelHandler} 处理。因为它继承 {@link EventLoopGroup}，
 * 所以单个 EventLoop 也能作为「只含自身一个成员」的组来使用。</p>
 *
 * @author zhangli
 * @date 2026/11/30
 * @see EventLoopGroup
 * @see Channel
 */
public interface EventLoop extends EventLoopGroup {

    /**
     * 返回所属的父 {@link EventLoopGroup}。
     *
     * @return 父组
     */
    EventLoopGroup parent();

    /**
     * 返回自身。EventLoop 是只含一个成员的组，唯一成员就是它自己。
     *
     * @return 自身
     */
    EventLoop next();

    /**
     * 判断当前线程是否是本 EventLoop 的执行线程。
     *
     * @return {@code true} 表示调用线程就是事件循环线程
     */
    boolean isEventLoop();

    /**
     * 判断指定线程是否是本 EventLoop 的执行线程。
     *
     * @param thread 待判断的线程
     * @return {@code true} 表示该线程是事件循环线程
     */
    boolean isEventLoop(Thread thread);

    /**
     * 提交一个任务到事件循环线程执行。
     *
     * <p>若当前已在事件循环线程内，则直接执行；否则入队，由事件循环稍后取出执行。这是保证
     * 「所有 Channel 操作都发生在同一线程、无需加锁」的关键机制。</p>
     *
     * @param task 待执行的任务
     */
    void execute(Runnable task);

    /**
     * 提交一个延迟执行的定时任务。
     *
     * @param task  待执行的任务
     * @param delay 延迟时间
     * @param unit  时间单位
     * @return 可用于取消任务的 {@link ScheduledFuture}
     */
    ScheduledFuture<?> schedule(Runnable task, long delay, TimeUnit unit);

    /**
     * 提交一个以固定频率执行的周期任务（每隔 period 执行一次）。
     *
     * @param task   待执行的任务
     * @param delay  首次执行的延迟时间
     * @param period 执行周期
     * @param unit   时间单位
     * @return 可用于取消任务的 {@link ScheduledFuture}
     */
    ScheduledFuture<?> scheduleAtFixedRate(Runnable task, long delay, long period, TimeUnit unit);

}