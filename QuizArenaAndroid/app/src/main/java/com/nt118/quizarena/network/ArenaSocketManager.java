package com.nt118.quizarena.network;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.nt118.quizarena.utils.SessionManager;

import java.net.URISyntaxException;

import io.socket.client.IO;
import io.socket.client.Socket;
import io.socket.emitter.Emitter;

/**
 * Tầng Core Dùng Chung: Singleton quản lý kết nối Socket.IO cho Phòng đấu PIN 6 số.
 * Đảm bảo mọi callback trả về đều chạy trên Android Main Thread để cập nhật UI an toàn.
 */
public class ArenaSocketManager {
    private static ArenaSocketManager instance;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Socket socket;
    private String connectedUrl;

    public interface MainThreadListener {
        void onEvent(Object... args);
    }

    private ArenaSocketManager() {}

    public static synchronized ArenaSocketManager getInstance() {
        if (instance == null) {
            instance = new ArenaSocketManager();
        }
        return instance;
    }

    public synchronized Socket connect(Context context) {
        String serverUrl = new SessionManager(context).getServerUrl();
        if (serverUrl.endsWith("/")) {
            serverUrl = serverUrl.substring(0, serverUrl.length() - 1);
        }

        if (socket != null && socket.connected() && serverUrl.equals(connectedUrl)) {
            return socket;
        }

        disconnect();

        try {
            IO.Options options = new IO.Options();
            options.reconnection = true;
            options.timeout = 8000;
            socket = IO.socket(serverUrl, options);
            connectedUrl = serverUrl;
            socket.connect();
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Địa chỉ Socket Server không hợp lệ: " + serverUrl, e);
        }
        return socket;
    }

    public void onMainThread(String event, MainThreadListener listener) {
        if (socket == null) return;
        socket.off(event);
        socket.on(event, new Emitter.Listener() {
            @Override
            public void call(Object... args) {
                mainHandler.post(() -> listener.onEvent(args));
            }
        });
    }

    public Socket getSocket() {
        return socket;
    }

    public synchronized void disconnect() {
        if (socket != null) {
            socket.off();
            socket.disconnect();
            socket = null;
        }
    }
}
