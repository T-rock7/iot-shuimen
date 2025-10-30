package org.example.socket;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Objects;

@Component
public class BootNettyUdpServerThread extends Thread {

    @Value("${udp.port:8886}")
    private int port;

    @Autowired
    private BootNettyUdpServer bootNettyUdpServer;

    @Override
    public void run() {
        Objects.requireNonNull(this);
        bootNettyUdpServer.startup(port);
    }
}
