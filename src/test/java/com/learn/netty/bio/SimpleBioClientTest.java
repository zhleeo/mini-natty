package com.learn.netty.bio;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("simple bio client test")
public class SimpleBioClientTest {

    private final String host = "127.0.0.1";
    private final int port = 9999;

    private SimpleBioServer simpleBioServer;
    private SimpleBioClient simpleBioClient;

    @BeforeEach
    public void setUp() throws IOException {
        simpleBioServer = new SimpleBioServer(port);
        simpleBioClient = new SimpleBioClient(host, port);
        simpleBioServer.startInBackground();
        simpleBioClient.connect();
    }

    @AfterEach
    public void tearDown() {
        simpleBioClient.close();
        simpleBioServer.stop();
    }

    @Test
    @DisplayName("connect to server")
    public void testConnect() throws IOException {
        simpleBioClient.connect();
        assertTrue(simpleBioClient.isConnected());
    }

    @Test
    @DisplayName("send message to server")
    public void testSendMessage() throws IOException {
        assertDoesNotThrow(() -> simpleBioClient.sendMessage("hello"));
    }

    @Test
    @DisplayName("send and receive message from server")
    public void testSendAndReceiveMessage() throws IOException {
        String response = simpleBioClient.sendAndReceiveMessage("hello");
        assertTrue(response.equals("echo: hello"));
    }

    @Test
    @DisplayName("close socket")
    public void testCloseSocket() throws IOException {
        simpleBioClient.close();
        assertTrue(!simpleBioClient.isConnected());
        assertTrue(simpleBioClient.isClosed());
    }

}
