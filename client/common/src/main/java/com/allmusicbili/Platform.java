package com.allmusicbili;

public interface Platform {
    void log(String message);

    void actionBar(String message);

    void runOnClientThread(Runnable task);

    void sendProgress(String json);
}
