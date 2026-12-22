package com.nt118.quizarena.network;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.nt118.quizarena.utils.SessionManager;

import java.net.URISyntaxException;
import java.util.HashMap;
import java.util.Map;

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
    private final Map<String, Emitter.Listener> mainThreadListeners = new HashMap<>();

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

        // Keep a disconnected socket for Socket.IO's automatic reconnection.
        // Replacing it here would drop the reconnect attempt and its listeners.
        if (socket != null && serverUrl.equals(connectedUrl)) {
            return socket;
        }

        disconnect();

        try {
            IO.Options options = new IO.Options();
            options.reconnection = true;
            options.timeout = 30000; // Chờ tối đa 30s khi server Render Free khởi động từ trạng thái ngủ
            socket = IO.socket(serverUrl, options);
            connectedUrl = serverUrl;
            socket.connect();
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Địa chỉ Socket Server không hợp lệ: " + serverUrl, e);
        }
        return socket;
    }

    public synchronized Emitter.Listener onMainThread(String event, MainThreadListener listener) {
        if (socket == null) return null;
        Emitter.Listener previous = mainThreadListeners.remove(event);
        if (previous != null) socket.off(event, previous);

        Emitter.Listener registered = new Emitter.Listener() {
            @Override
            public void call(Object... args) {
                mainHandler.post(() -> listener.onEvent(args));
            }
        };
        mainThreadListeners.put(event, registered);
        socket.on(event, registered);
        return registered;
    }

    public synchronized void removeMainThreadListener(String event, Emitter.Listener listener) {
        if (socket == null || listener == null) return;
        if (mainThreadListeners.get(event) == listener) mainThreadListeners.remove(event);
        socket.off(event, listener);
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
        mainThreadListeners.clear();
    }
}
