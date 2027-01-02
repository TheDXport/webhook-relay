package com.xin.webhookrelay;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

// A tiny stand-in for "your app": it records every webhook it receives and
// answers with whatever status code the test chooses. Built into the JDK, no extra library.
public class FakeTarget implements AutoCloseable {

    private final HttpServer server;
    private final AtomicInteger statusToReturn = new AtomicInteger(200);
    private final AtomicReference<Duration> responseDelay = new AtomicReference<>(Duration.ZERO);
    private final List<String> receivedBodies = new CopyOnWriteArrayList<>();
    // Handlers run here, not on the server's own thread, so close() does not wait out a sleeping handler.
    private final ExecutorService handlers = Executors.newVirtualThreadPerTaskExecutor();

    public FakeTarget() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0); // port 0 = any free port
        server.createContext("/hook", exchange -> {
            receivedBodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(responseDelay.get());
            } catch (InterruptedException e) {
                exchange.close(); // closed while hanging: drop the request
                return;
            }
            exchange.sendResponseHeaders(statusToReturn.get(), -1); // -1 = no response body
            exchange.close();
        });
        server.setExecutor(handlers);
        server.start();
    }

    public String url() {
        return "http://localhost:" + server.getAddress().getPort() + "/hook";
    }

    public void respondWith(int status) {
        statusToReturn.set(status);
    }

    // Hang this long before answering, e.g. longer than the relay's request timeout.
    public void respondAfter(Duration delay) {
        responseDelay.set(delay);
    }

    public List<String> receivedBodies() {
        return receivedBodies;
    }

    @Override
    public void close() {
        server.stop(0);
        handlers.shutdownNow(); // wakes any handler still sleeping in respondAfter
    }
}