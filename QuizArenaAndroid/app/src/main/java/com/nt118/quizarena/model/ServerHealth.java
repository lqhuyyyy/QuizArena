package com.nt118.quizarena.model;

public class ServerHealth {
    private boolean success;
    private String service;
    private String databaseMode;
    private boolean geminiConfigured;
    private String geminiModel;
    private int activeRoomCount;
    private int connectedClients;
    private String serverTime;

    public boolean isSuccess() { return success; }
    public String getService() { return service; }
    public String getDatabaseMode() { return databaseMode; }
    public boolean isGeminiConfigured() { return geminiConfigured; }
    public String getGeminiModel() { return geminiModel; }
    public int getActiveRoomCount() { return activeRoomCount; }
    public int getConnectedClients() { return connectedClients; }
    public String getServerTime() { return serverTime; }
}
