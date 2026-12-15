package com.nt118.quizarena.model;

import java.io.Serializable;

public class UserProfile implements Serializable {
    private String uid;
    private String email;
    private String phoneNumber;
    private String displayName;
    private String avatarUrl;
    private String authProvider; // "email" | "phone" | "google" | "facebook" | "dev_mock"
    private int totalScore;

    public UserProfile() {
        // Constructor rỗng bắt buộc cho Firebase Firestore
    }

    public UserProfile(String uid, String email, String displayName, String authProvider, int totalScore) {
        this.uid = uid;
        this.email = email;
        this.displayName = displayName;
        this.authProvider = authProvider;
        this.totalScore = totalScore;
    }

    public String getUid() { return uid; }
    public void setUid(String uid) { this.uid = uid; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getPhoneNumber() { return phoneNumber; }
    public void setPhoneNumber(String phoneNumber) { this.phoneNumber = phoneNumber; }

    public String getDisplayName() { return displayName; }
    public void setDisplayName(String displayName) { this.displayName = displayName; }

    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }

    public String getAuthProvider() { return authProvider; }
    public void setAuthProvider(String authProvider) { this.authProvider = authProvider; }

    public int getTotalScore() { return totalScore; }
    public void setTotalScore(int totalScore) { this.totalScore = totalScore; }
}
