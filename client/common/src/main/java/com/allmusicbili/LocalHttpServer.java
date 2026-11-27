package com.allmusicbili;

import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

public final class LocalHttpServer {
    private final MediaCache cache;
    private final ServerSocket serverSocket;
    private final Thread acceptThread;
    private volatile boolean running = true;

    public LocalHttpServer(MediaCache cache) throws IOException {
        this.cache = cache;
        // The url() below always uses 127.0.0.1, so bind IPv4 explicitly.
        this.serverSocket = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        this.acceptThread = new Thread(this::acceptLoop, "allmusic-bili-http");
        this.acceptThread.setDaemon(true);
    }

    public void start() {
        acceptThread.start();
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    public String url(String bv) {
        return "http://127.0.0.1:" + port() + "/bili/" + bv + ".mp3";
    }

    public void close() {
        running = false;
        try {
            serverSocket.close();
        } catch (IOException ignored) {
        }
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                Thread t = new Thread(() -> handle(socket), "allmusic-bili-http-conn");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                if (running) {
                    System.err.println("[allmusic-bili] local http accept failed: " + e);
                }
            }
        }
    }

    private void handle(Socket socket) {
        try (Socket s = socket) {
            s.setSoTimeout(10000);
            InputStream in = s.getInputStream();
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int b;
            int matched = 0;
            byte[] endMark = new byte[]{'\r', '\n', '\r', '\n'};
            while ((b = in.read()) != -1) {
                head.write(b);
                if (b == endMark[matched]) {
                    matched++;
                    if (matched == endMark.length) break;
                } else {
                    matched = b == endMark[0] ? 1 : 0;
                }
                if (head.size() > 16384) break;
            }
            String request = head.toString(StandardCharsets.ISO_8859_1);
            String[] lines = request.split("\r\n");
            if (lines.length == 0 || lines[0].isEmpty()) {
                return;
            }
            String[] parts = lines[0].split(" ");
            if (parts.length < 2) {
                sendError(s.getOutputStream(), 400, "Bad Request", null);
                return;
            }
            String method = parts[0].toUpperCase(Locale.ROOT);
            String requestPath = parts[1];
            if (!method.equals("GET") && !method.equals("HEAD")) {
                sendError(s.getOutputStream(), 405, "Method Not Allowed", "Allow: GET, HEAD\r\n");
                return;
            }
            int q = requestPath.indexOf('?');
            if (q >= 0) requestPath = requestPath.substring(0, q);
            String prefix = "/bili/";
            if (!requestPath.startsWith(prefix) || !requestPath.endsWith(".mp3")) {
                sendError(s.getOutputStream(), 404, "Not Found", null);
                return;
            }
            String bv = requestPath.substring(prefix.length(), requestPath.length() - 4);
            if (!bv.matches("BV[0-9A-Za-z]{10}")) {
                sendError(s.getOutputStream(), 404, "Not Found", null);
                return;
            }
            Path file = cache.getFile(bv);
            if (!Files.isRegularFile(file)) {
                sendError(s.getOutputStream(), 404, "Not Found", null);
                return;
            }
            long total = Files.size(file);
            String range = null;
            for (int i = 1; i < lines.length; i++) {
                int colon = lines[i].indexOf(':');
                if (colon > 0 && lines[i].substring(0, colon).trim().equalsIgnoreCase("Range")) {
                    range = lines[i].substring(colon + 1).trim();
                }
            }
            long start = 0;
            long end = total - 1;
            boolean partial = false;
            if (range != null && range.startsWith("bytes=")) {
                String spec = range.substring(6).trim();
                int dash = spec.indexOf('-');
                if (dash >= 0) {
                    try {
                        String a = spec.substring(0, dash).trim();
                        String b2 = spec.substring(dash + 1).trim();
                        if (!a.isEmpty()) start = Long.parseLong(a);
                        if (!b2.isEmpty()) end = Long.parseLong(b2);
                        if (start < 0 || start >= total || end < start) {
                            sendError(s.getOutputStream(), 416, "Range Not Satisfiable", "Content-Range: bytes */" + total + "\r\n");
                            return;
                        }
                        if (end >= total) end = total - 1;
                        partial = true;
                    } catch (NumberFormatException e) {
                        sendError(s.getOutputStream(), 416, "Range Not Satisfiable", "Content-Range: bytes */" + total + "\r\n");
                        return;
                    }
                }
            }
            long length = end - start + 1;
            StringBuilder resp = new StringBuilder();
            resp.append(partial ? "HTTP/1.1 206 Partial Content\r\n" : "HTTP/1.1 200 OK\r\n");
            resp.append("Content-Type: audio/mpeg\r\n");
            resp.append("Accept-Ranges: bytes\r\n");
            resp.append("Content-Length: ").append(length).append("\r\n");
            if (partial) {
                resp.append("Content-Range: bytes ").append(start).append('-').append(end).append('/').append(total).append("\r\n");
            }
            resp.append("Cache-Control: no-store\r\n");
            resp.append("Connection: close\r\n\r\n");
            OutputStream out = new BufferedOutputStream(s.getOutputStream());
            out.write(resp.toString().getBytes(StandardCharsets.ISO_8859_1));
            if (!method.equals("HEAD")) {
                byte[] buf = new byte[65536];
                try (InputStream fileIn = Files.newInputStream(file)) {
                    long skipped = 0;
                    while (skipped < start) {
                        long n = fileIn.skip(start - skipped);
                        if (n <= 0) break;
                        skipped += n;
                    }
                    long remaining = length;
                    while (remaining > 0) {
                        int n = fileIn.read(buf, 0, (int) Math.min(buf.length, remaining));
                        if (n < 0) break;
                        out.write(buf, 0, n);
                        remaining -= n;
                    }
                }
            }
            out.flush();
        } catch (Exception e) {
            // Client disconnects are normal.
        }
    }

    private void sendError(OutputStream out, int code, String reason, String extraHeaders) throws IOException {
        String body = reason;
        StringBuilder resp = new StringBuilder();
        resp.append("HTTP/1.1 ").append(code).append(' ').append(reason).append("\r\n");
        resp.append("Content-Type: text/plain; charset=utf-8\r\n");
        resp.append("Content-Length: ").append(body.getBytes(StandardCharsets.UTF_8).length).append("\r\n");
        if (extraHeaders != null) resp.append(extraHeaders);
        resp.append("Connection: close\r\n\r\n");
        out.write(resp.toString().getBytes(StandardCharsets.ISO_8859_1));
        out.write(body.getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}
