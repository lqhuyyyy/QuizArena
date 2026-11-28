import { broadcastMonitorState, pushMonitorLog } from "../monitor/monitorBus.js";

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 2 (Đồng đội): Điều phối Đấu trường Real-time (Socket.IO)
 * Nhánh làm việc: feat/member2-auth-realtime-arena
 * ============================================================================
 *
 * Cấu trúc 1 phòng trong activeRooms Map:
 * {
 *   roomPin: "482910",
 *   quizSetId: "quiz_demo_1",
 *   quizTitle: "Mạng máy tính TCP/IP",
 *   hostSocketId: "...",
 *   status: "WAITING" | "IN_PROGRESS" | "FINISHED",
 *   currentQuestionIndex: -1,
 *   questions: [...],
 *   players: Map<socketId, { userId, displayName, score, isHost, answeredCurrent }>
 * }
 */
const activeRooms = new Map();

export function getActiveRoomsSummary() {
  return Array.from(activeRooms.values()).map((room) => ({
    roomPin: room.roomPin,
    quizTitle: room.quizTitle,
    status: room.status,
    currentQuestionIndex: room.currentQuestionIndex,
    totalQuestions: room.questions.length,
    players: Array.from(room.players.values())
  }));
}

export function createDemoRoomForMonitor() {
  const roomPin = generateUniquePin();
  activeRooms.set(roomPin, {
    roomPin,
    quizSetId: "demo_monitor_seed",
    quizTitle: "Đề mẫu Kiểm tra Kết nối Socket",
    hostSocketId: "monitor-virtual-host",
    status: "WAITING",
    currentQuestionIndex: -1,
    questions: [
      {
        questionText: "Cổng mặc định của HTTPS là cổng nào?",
        options: ["80", "443", "22", "3306"],
        correctOption: 1,
        explanation: "HTTPS hoạt động mặc định trên cổng TCP 443.",
        timeLimitSec: 15
      }
    ],
    players: new Map([
      [
        "monitor-virtual-host",
        { userId: "host_demo", displayName: "Host Mẫu (Monitor)", score: 0, isHost: true, answeredCurrent: false }
      ]
    ])
  });
  pushMonitorLog("SOCKET", "DEMO_ROOM_CREATED", { roomPin });
  broadcastMonitorState();
  return roomPin;
}

export function registerArenaSocketHandlers(io) {
  io.on("connection", (socket) => {
    pushMonitorLog("SOCKET", "CLIENT_CONNECTED", { socketId: socket.id });
    broadcastMonitorState();

    // 1. Kiểm tra độ trễ kết nối từ DevHubActivity
    socket.on("ping_arena", (payload, ack) => {
      const response = {
        pong: true,
        serverTime: new Date().toISOString(),
        echo: payload || null
      };
      pushMonitorLog("SOCKET", "ping_arena", { socketId: socket.id });
      if (typeof ack === "function") ack(response);
      socket.emit("pong_arena", response);
    });

    // 2. Chủ phòng tạo phòng mới (sinh mã PIN 6 số)
    socket.on("create_room", (payload = {}, ack) => {
      const roomPin = generateUniquePin();
      const hostPlayer = {
        userId: payload.userId || socket.id,
        displayName: payload.displayName || "Chủ phòng",
        score: 0,
        isHost: true,
        answeredCurrent: false
      };

      const room = {
        roomPin,
        quizSetId: payload.quizSetId || "custom_quiz",
        quizTitle: payload.quizTitle || "Phòng thi QuizArena",
        hostSocketId: socket.id,
        status: "WAITING",
        currentQuestionIndex: -1,
        questions: Array.isArray(payload.questions) ? payload.questions : [],
        players: new Map([[socket.id, hostPlayer]])
      };

      activeRooms.set(roomPin, room);
      socket.join(roomPin);

      const state = serializeRoom(room);
      pushMonitorLog("SOCKET", "create_room", { roomPin, host: hostPlayer.displayName });
      broadcastMonitorState();

      socket.emit("room_created", state);
      if (typeof ack === "function") ack({ success: true, room: state });
    });

    // 3. Người chơi nhập mã PIN 6 số tham gia phòng chờ
    socket.on("join_room", (payload = {}, ack) => {
      const roomPin = String(payload.roomPin || "").trim();
      const room = activeRooms.get(roomPin);

      if (!room) {
        const err = { success: false, message: `Không tìm thấy phòng với mã PIN ${roomPin}` };
        socket.emit("arena_error", err);
        if (typeof ack === "function") ack(err);
        return;
      }

      if (room.status !== "WAITING") {
        const err = { success: false, message: "Phòng thi này đã bắt đầu hoặc đã kết thúc." };
        socket.emit("arena_error", err);
        if (typeof ack === "function") ack(err);
        return;
      }

      const player = {
        userId: payload.userId || socket.id,
        displayName: payload.displayName || `Người chơi ${room.players.size + 1}`,
        score: 0,
        isHost: false,
        answeredCurrent: false
      };

      room.players.set(socket.id, player);
      socket.join(roomPin);

      const state = serializeRoom(room);
      pushMonitorLog("SOCKET", "join_room", { roomPin, player: player.displayName });
      broadcastMonitorState();

      io.to(roomPin).emit("room_updated", state);
      if (typeof ack === "function") ack({ success: true, room: state });
    });

    /**
     * TODO [Thành viên 2]: Hoàn thiện 2 sự kiện cốt lõi của trận đấu trực tuyến:
     *
     * 4. socket.on("start_match", ({ roomPin }) => { ... })
     *    - Kiểm tra người gửi là hostSocketId.
     *    - Chuyển room.status = "IN_PROGRESS", gửi câu hỏi đầu tiên qua io.to(roomPin).emit("new_question", ...).
     *    - Khởi tạo setTimeout theo timeLimitSec của từng câu hỏi để tự động tổng kết câu khi hết giờ.
     *
     * 5. socket.on("submit_answer", ({ roomPin, questionIndex, selectedOption, elapsedMs }) => { ... })
     *    - Kiểm tra đáp án với room.questions[questionIndex].correctOption.
     *    - Tính điểm thưởng tốc độ: Math.floor(1000 * (1 - elapsedMs / (2 * timeLimitMs))).
     *    - Khi tất cả người chơi trong phòng đã trả lời (hoặc hết giờ), phát sự kiện "question_result"
     *      kèm bảng xếp hạng tạm thời; nếu hết câu cuối thì phát "match_finished".
     */
    socket.on("start_match", (payload = {}) => {
      const roomPin = String(payload.roomPin || "").trim();
      pushMonitorLog("SOCKET", "start_match (stub)", { roomPin, by: socket.id });
      io.to(roomPin).emit("match_started_stub", {
        roomPin,
        message: "Sự kiện start_match đã thông suốt! Thành viên 2 tiếp tục triển khai vòng lặp câu hỏi tại arenaSocket.js."
      });
    });

    socket.on("submit_answer", (payload = {}) => {
      pushMonitorLog("SOCKET", "submit_answer (stub)", payload);
    });

    // Dọn phòng khi người chơi ngắt kết nối
    socket.on("disconnect", () => {
      for (const [roomPin, room] of activeRooms.entries()) {
        if (room.players.has(socket.id)) {
          const leaving = room.players.get(socket.id);
          room.players.delete(socket.id);
          pushMonitorLog("SOCKET", "PLAYER_LEFT", { roomPin, player: leaving.displayName });

          if (room.players.size === 0) {
            activeRooms.delete(roomPin);
          } else {
            io.to(roomPin).emit("room_updated", serializeRoom(room));
          }
        }
      }
      broadcastMonitorState();
    });
  });
}

function generateUniquePin() {
  let pin;
  do {
    pin = String(Math.floor(100000 + Math.random() * 900000));
  } while (activeRooms.has(pin));
  return pin;
}

function serializeRoom(room) {
  return {
    roomPin: room.roomPin,
    quizSetId: room.quizSetId,
    quizTitle: room.quizTitle,
    status: room.status,
    questionCount: room.questions.length,
    players: Array.from(room.players.values())
  };
}
