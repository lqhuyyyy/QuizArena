package com.nt118.quizarena.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class RoomState implements Serializable {
    private String roomPin;
    private String quizSetId;
    private String quizTitle;
    private String status;
    private int questionCount;
    private List<RoomPlayer> players = new ArrayList<>();

    public String getRoomPin() { return roomPin; }
    public void setRoomPin(String roomPin) { this.roomPin = roomPin; }

    public String getQuizSetId() { return quizSetId; }
    public void setQuizSetId(String quizSetId) { this.quizSetId = quizSetId; }

    public String getQuizTitle() { return quizTitle; }
    public void setQuizTitle(String quizTitle) { this.quizTitle = quizTitle; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getQuestionCount() { return questionCount; }
    public void setQuestionCount(int questionCount) { this.questionCount = questionCount; }

    public List<RoomPlayer> getPlayers() { return players; }
    public void setPlayers(List<RoomPlayer> players) { this.players = players; }
}
