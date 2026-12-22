package com.nt118.quizarena.model;

import java.io.Serializable;

public class RoomPlayer implements Serializable {
    private String userId;
    private String displayName;
    private int score;
    private boolean isHost;
    private boolean disconnected;

    public RoomPlayer() {
    }

    public RoomPlayer(String userId, String displayName, int score, boolean isHost) {
        this.userId = userId;
        this.displayName = displayName;
        this.score = score;
        this.isHost = isHost;
    }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public int getScore() { return score; }
    public void setScore(int score) { this.score = score; }

    public boolean isHost() { return isHost; }
    public void setHost(boolean host) { isHost = host; }
    public boolean isDisconnected() { return disconnected; }
}
