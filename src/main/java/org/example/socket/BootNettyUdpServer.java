// src/main/java/org/example/socket/BootNettyUdpServer.java
package org.example.socket;

import io.netty.bootstrap.Bootstrap;
import io.netty.buffer.PooledByteBufAllocator;
import io.netty.channel.ChannelFuture;
import io.netty.channel.ChannelInitializer;
import io.netty.channel.ChannelOption;
import io.netty.channel.ChannelPipeline;
import io.netty.channel.nio.NioEventLoopGroup;
import io.netty.channel.socket.nio.NioDatagramChannel;
import io.netty.handler.logging.LogLevel;
import io.netty.handler.logging.LoggingHandler;
import org.mybatis.logging.Logger;
import org.mybatis.logging.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class BootNettyUdpServer {

    private static final Logger logger = LoggerFactory.getLogger(BootNettyUdpServer.class);

    private NioEventLoopGroup group;

    @Autowired
    private BootNettyUdpUnifiedHandler udpHandler;

    public void startup(int port) {
        group = new NioEventLoopGroup();
        try {
            Bootstrap b = new Bootstrap();
            b.group(group)
                    .channel(NioDatagramChannel.class)
                    .option(ChannelOption.SO_BROADCAST, false)          // 是否允许广播：按需
                    .option(ChannelOption.SO_RCVBUF, 10 * 1024 * 1024)  // 接收缓冲
                    .option(ChannelOption.ALLOCATOR, PooledByteBufAllocator.DEFAULT)
                    .handler(new ChannelInitializer<NioDatagramChannel>() {
                        @Override
                        protected void initChannel(NioDatagramChannel ch) {
                            ChannelPipeline p = ch.pipeline();
                            p.addLast("logging", new LoggingHandler(LogLevel.INFO)); // 可调成 DEBUG 便于排查
                            p.addLast("udpHandler", udpHandler);
                        }
                    });

            ChannelFuture f = b.bind(port).sync();
            if (f.isSuccess()) {
                System.out.println("UDP server started on port " + port);
                // 阻塞等待直到关闭
                f.channel().closeFuture().sync();
            } else {
                System.out.println("UDP server failed to bind on port " + port);
            }
        } catch (Exception e) {
            System.out.println("UDP start exception: " + e);
        } finally {
            if (group != null) group.shutdownGracefully();
        }
    }
}
