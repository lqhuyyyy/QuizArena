package com.nt118.quizarena.network;

/**
 * Tầng Core Dùng Chung: Quy ước tên sự kiện WebSocket giữa Android và Node.js.
 * Hai thành viên không tự ý đổi chuỗi hằng số tại đây để tránh lệch giao thức.
 */
public final class SocketEvents {
    private SocketEvents() {}

    // Client -> Server
    public static final String PING_ARENA = "ping_arena";
    public static final String CREATE_ROOM = "create_room";
    public static final String JOIN_ROOM = "join_room";
    public static final String UPDATE_ROOM_QUIZ = "update_room_quiz";
    public static final String LEAVE_ROOM = "leave_room";
    public static final String START_MATCH = "start_match";
    public static final String SUBMIT_ANSWER = "submit_answer";

    // Server -> Client
    public static final String PONG_ARENA = "pong_arena";
    public static final String ROOM_CREATED = "room_created";
    public static final String ROOM_UPDATED = "room_updated";
    public static final String NEW_QUESTION = "new_question";
    public static final String QUESTION_RESULT = "question_result";
    public static final String MATCH_FINISHED = "match_finished";
    public static final String ARENA_ERROR = "arena_error";
}
