package com.parcelx.controller;

import com.parcelx.service.ParcelManager;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Configures and runs Java's built-in {@link HttpServer} for ParcelX API and static frontend routes.
 */
public class ParcelXServer {

    private final HttpServer httpServer;
    private final ExecutorService executor;
    private final int port;

    public ParcelXServer(int port, ParcelManager parcelManager, String frontendDirectory) throws IOException {
        this.port = port;
        this.httpServer = HttpServer.create(new InetSocketAddress(port), 0);
        this.httpServer.createContext("/api/", new ParcelHttpHandler(parcelManager));
        this.httpServer.createContext("/", new StaticFileHandler(frontendDirectory));
        this.executor = Executors.newFixedThreadPool(8);
        this.httpServer.setExecutor(this.executor);
    }

    public void start() {
        httpServer.start();
    }

    public void stop(int delaySeconds) {
        httpServer.stop(delaySeconds);
        executor.shutdownNow();
    }

    public int getPort() {
        return httpServer.getAddress().getPort();
    }
}
