package com.xin.webhookrelay;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

// A tiny stand-in for "your app": it records every webhook it receives and
// answers with whatever status code the test chooses. Built into the JDK, no extra library.
public class FakeTarget implements AutoCloseable {

    private final HttpServer server;
    private final AtomicInteger statusToReturn = new AtomicInteger(200);
    private final List<String> receivedBodies = new CopyOnWriteArrayList<>();

    public FakeTarget() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0); // port 0 = any free port
        server.createContext("/hook", exchange -> {
            receivedBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(statusToReturn.get(), -1); // -1 = no response body
            exchange.close();
        });
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort() + "/hook";
    }

    public void respondWith(int status) {
        statusToReturn.set(status);
    }

    public List<String> receivedBodies() {
        return receivedBodies;
    }

    @Override
    public void close() {
        server.stop(0);
    }
}