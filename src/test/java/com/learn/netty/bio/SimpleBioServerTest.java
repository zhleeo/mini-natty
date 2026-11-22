package com.learn.netty.bio;

import org.junit.jupiter.api.*;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.Socket;
import java.net.SocketTimeoutException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("simple bio server test")
public class SimpleBioServerTest {

    private SimpleBioServer simpleBioServer;

    private final int port = 9999;

    @BeforeEach
    public void beforeEach() {
        simpleBioServer = new SimpleBioServer(port);
    }

    @AfterEach
    public void afterEach() {
        if(null != simpleBioServer)simpleBioServer.stop();
    }

    @Test
    @DisplayName("test server start and stop")
    void testServerStartAndStop() {

        assertFalse(simpleBioServer.isRunning());

        simpleBioServer.startInBackground();
        assertTrue(simpleBioServer.isRunning());
        assertTrue(simpleBioServer.getPort() == port);

        simpleBioServer.stop();

        assertFalse(simpleBioServer.isRunning());
    }

    @Test
    @DisplayName("test server respond to client")
    void serverRespondToClient() throws IOException {
        simpleBioServer.startInBackground();

        try(
                Socket clientSocket = new Socket("localhost", simpleBioServer.getPort());
                PrintWriter writer = new PrintWriter(clientSocket.getOutputStream(), true);
                BufferedReader reader = new BufferedReader(new InputStreamReader(clientSocket.getInputStream()))
        ) {
            writer.println("hello server 1");
            String response1 = reader.readLine();
            assertEquals("echo: hello server 1", response1);

            writer.println("hello server 2");
            String response2 = reader.readLine();
            assertEquals("echo: hello server 2", response2);
        }
    }

    @Test
    @DisplayName("test server handle client close")
    void serverHandleClientClose() throws IOException {
        simpleBioServer.startInBackground();

        Socket clientSocket = new Socket("localhost", simpleBioServer.getPort());
        clientSocket.close();

        assertTrue(simpleBioServer.isRunning());
    }

    @Test
    @DisplayName("test server handles only one client at a time")
    void serverHandlesSingleClientAtATime() throws IOException {
        simpleBioServer.startInBackground();

        try (
                Socket firstClient = new Socket("localhost", simpleBioServer.getPort());
                PrintWriter writer = new PrintWriter(firstClient.getOutputStream(), true);
                BufferedReader reader = new BufferedReader(new InputStreamReader(firstClient.getInputStream()))
        ) {
            writer.println("hello from first client");

            assertEquals("echo: hello from first client", reader.readLine());

            try (Socket secondClient = new Socket("localhost", simpleBioServer.getPort())) {
                secondClient.setSoTimeout(1000);
                PrintWriter secondWriter = new PrintWriter(secondClient.getOutputStream(), true);
                secondWriter.println("hello from second client");

                BufferedReader secondReader = new BufferedReader(new InputStreamReader(secondClient.getInputStream()));
                assertThrows(SocketTimeoutException.class, secondReader::readLine);
            }
        }
    }
}