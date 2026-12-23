import { broadcastMonitorState, pushMonitorLog } from "../monitor/monitorBus.js";

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 2 (Nguyễn Thái Hùng): Điều phối Đấu trường Real-time (Socket.IO)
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
const RESULT_DISPLAY_MS = 3000;
const RESULT_ROOM_RETENTION_MS = 120000;
const LOBBY_RECONNECT_GRACE_MS = 15000;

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

export function forceCloseRoomByAdmin(io, roomPin) {
  const cleanPin = String(roomPin || "").trim();
  const room = activeRooms.get(cleanPin);
  if (!room) return null;

  clearRoomTimers(room);
  const summary = {
    roomPin: room.roomPin,
    quizTitle: room.quizTitle,
    playerCount: room.players.size
  };

  if (io) {
    io.to(cleanPin).emit("arena_error", {
      success: false,
      message: "Phòng thi đã được đóng bởi quản trị viên Quiz Arena."
    });
    io.in(cleanPin).socketsLeave?.(cleanPin);
  }

  activeRooms.delete(cleanPin);
  pushMonitorLog("SYSTEM", "ADMIN_CLOSE_ROOM", summary);
  broadcastMonitorState();
  return summary;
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
    questionStartedAt: null,
    deadlineAt: null,
    questionTimer: null,
    transitionTimer: null,
    isResolvingQuestion: false,
    answers: new Map(),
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
        { userId: "host_demo", displayName: "Host Mẫu (Monitor)", score: 0, correctCount: 0, isHost: true, answeredCurrent: false }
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
      const requestId = String(payload.requestId || "");
      const existing = requestId && Array.from(activeRooms.values()).find((room) =>
        room.createRequestId === requestId && room.createUserId === payload.userId);
      if (existing && existing.status === "WAITING") {
        const oldId = existing.hostSocketId;
        const host = existing.players.get(oldId);
        if (host) {
          clearTimeout(existing.disconnectTimers?.get(oldId));
          existing.disconnectTimers?.delete(oldId);
          existing.players.delete(oldId);
          host.disconnected = false;
          existing.players.set(socket.id, host);
          existing.hostSocketId = socket.id;
          socket.join(existing.roomPin);
          const state = serializeRoom(existing);
          socket.emit("room_created", state);
          io.to(existing.roomPin).emit("room_updated", state);
          acknowledge(ack, { success: true, room: state });
          return;
        }
      }
      const roomPin = generateUniquePin();
      const hostPlayer = {
        userId: payload.userId || socket.id,
        displayName: payload.displayName || "Chủ phòng",
        score: 0,
        correctCount: 0,
        isHost: true,
        answeredCurrent: false
      };

      const room = {
        roomPin,
        createRequestId: requestId,
        createUserId: payload.userId,
        quizSetId: payload.quizSetId || "custom_quiz",
        quizTitle: payload.quizTitle || "Phòng thi QuizArena",
        hostSocketId: socket.id,
        status: "WAITING",
        currentQuestionIndex: -1,
        questionStartedAt: null,
        deadlineAt: null,
        questionTimer: null,
        transitionTimer: null,
        isResolvingQuestion: false,
        answers: new Map(),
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

    // 3. Người chơi nhập mã PIN 6 số tham gia phòng chờ (hoặc kết nối lại vào phòng đang chơi)
    socket.on("join_room", (payload = {}, ack) => {
      const roomPin = String(payload.roomPin || "").trim();
      const room = activeRooms.get(roomPin);

      if (!room) {
        const err = { success: false, message: `Không tìm thấy phòng với mã PIN ${roomPin}` };
        socket.emit("arena_error", err);
        if (typeof ack === "function") ack(err);
        return;
      }

      const incomingUserId = payload.userId ? String(payload.userId).trim() : "";
      const existingEntry = incomingUserId
        ? Array.from(room.players.entries()).find(([, existing]) => existing.userId === incomingUserId)
        : null;

      if (room.status === "FINISHED") {
        if (existingEntry && room.matchResult) {
          const [oldSocketId, existingPlayer] = existingEntry;
          existingPlayer.disconnected = false;
          if (oldSocketId !== socket.id) {
            room.players.delete(oldSocketId);
            room.players.set(socket.id, existingPlayer);
          }
          socket.join(roomPin);
          socket.emit("match_finished", room.matchResult);
          pushMonitorLog("SOCKET", "match_finished_replayed", { roomPin, userId: incomingUserId });
          if (typeof ack === "function") ack({ success: true, result: room.matchResult, reconnected: true });
          return;
        }
        const err = { success: false, message: "Phòng thi này đã kết thúc." };
        socket.emit("arena_error", err);
        if (typeof ack === "function") ack(err);
        return;
      }

      if (existingEntry) {
        const [oldSocketId, existingPlayer] = existingEntry;
        clearTimeout(room.disconnectTimers?.get(oldSocketId));
        room.disconnectTimers?.delete(oldSocketId);
        existingPlayer.disconnected = false;
        if (payload.displayName) {
          existingPlayer.displayName = payload.displayName;
        }
        if (oldSocketId !== socket.id) {
          room.players.delete(oldSocketId);
          room.players.set(socket.id, existingPlayer);
          if (room.hostSocketId === oldSocketId) {
            room.hostSocketId = socket.id;
          }
          if (room.answers.has(oldSocketId)) {
            const existingAnswer = room.answers.get(oldSocketId);
            room.answers.delete(oldSocketId);
            room.answers.set(socket.id, existingAnswer);
          }
        }

        socket.join(roomPin);
        const state = serializeRoom(room);
        pushMonitorLog("SOCKET", "join_room", { roomPin, player: existingPlayer.displayName, reconnected: true });
        broadcastMonitorState();
        io.to(roomPin).emit("room_updated", state);
        if (typeof ack === "function") ack({ success: true, room: state, reconnected: true });

        if (room.status === "IN_PROGRESS" && !room.isResolvingQuestion
            && room.currentQuestionIndex >= 0 && room.currentQuestionIndex < room.questions.length) {
          const currentQuestion = room.questions[room.currentQuestionIndex];
          const qType = normalizeQuestionType(currentQuestion);
          const timeLimitMs = getTimeLimitMs(currentQuestion);
          const sentOptions = qType === "ORDERING"
            ? (room.currentShuffledOptions || shuffleArrayNonTrivial(currentQuestion.options))
            : currentQuestion.options;
          socket.emit("new_question", {
            roomPin: room.roomPin,
            questionIndex: room.currentQuestionIndex,
            totalQuestions: room.questions.length,
            questionType: qType,
            questionText: currentQuestion.questionText,
            options: sentOptions,
            timeLimitSec: timeLimitMs / 1000,
            serverTime: Date.now(),
            deadlineAt: room.deadlineAt,
            alreadyAnswered: Boolean(room.answers.get(socket.id)),
            selectedOption: room.answers.get(socket.id)?.selectedOption ?? -1,
            orderedAnswers: room.answers.get(socket.id)?.orderedAnswers ?? null
          });
        }
        return;
      }

      if (room.status !== "WAITING") {
        const err = { success: false, message: "Phòng thi này đã bắt đầu hoặc đã kết thúc." };
        socket.emit("arena_error", err);
        if (typeof ack === "function") ack(err);
        return;
      }

      const player = {
        userId: incomingUserId || socket.id,
        displayName: payload.displayName || `Người chơi ${room.players.size + 1}`,
        score: 0,
        correctCount: 0,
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

    // 3b. Chỉ chủ phòng được đổi bộ đề khi phòng đang ở trạng thái chờ.
    socket.on("update_room_quiz", (payload = {}, ack) => {
      const roomPin = String(payload.roomPin || "").trim();
      const room = activeRooms.get(roomPin);

      if (!room) {
        return sendArenaError(socket, ack, `Không tìm thấy phòng với mã PIN ${roomPin}`);
      }
      if (room.hostSocketId !== socket.id) {
        return sendArenaError(socket, ack, "Chỉ chủ phòng mới có thể đổi bộ đề.");
      }
      if (room.status !== "WAITING") {
        return sendArenaError(socket, ack, "Chỉ có thể đổi bộ đề khi phòng đang chờ.");
      }
      const nextQuestions = Array.isArray(payload.questions) ? payload.questions : [];
      if (nextQuestions.length === 0) {
        return sendArenaError(socket, ack, "Bộ đề được chọn chưa có câu hỏi.");
      }
      const invalidQuestionIndex = nextQuestions.findIndex((question) => !isValidQuestion(question));
      if (invalidQuestionIndex !== -1) {
        return sendArenaError(socket, ack, `Câu hỏi số ${invalidQuestionIndex + 1} thiếu nội dung, lựa chọn hoặc đáp án hợp lệ.`);
      }

      room.quizSetId = payload.quizSetId || room.quizSetId || "custom_quiz";
      room.quizTitle = String(payload.quizTitle || "").trim() || "Phòng thi QuizArena";
      room.questions = nextQuestions;

      const state = serializeRoom(room);
      pushMonitorLog("SOCKET", "update_room_quiz", {
        roomPin,
        quizTitle: room.quizTitle,
        questionCount: room.questions.length
      });
      broadcastMonitorState();
      io.to(roomPin).emit("room_updated", state);
      acknowledge(ack, { success: true, room: state });
    });

    // 4. Chỉ chủ phòng được bắt đầu trận.
    socket.on("start_match", (payload = {}, ack) => {
      const roomPin = String(payload.roomPin || "").trim();
      const room = activeRooms.get(roomPin);

      if (!room) {
        return sendArenaError(socket, ack, `Không tìm thấy phòng với mã PIN ${roomPin}`);
      }
      if (room.hostSocketId !== socket.id) {
        return sendArenaError(socket, ack, "Chỉ chủ phòng mới có thể bắt đầu trận đấu.");
      }
      if (room.status !== "WAITING") {
        return sendArenaError(socket, ack, "Phòng này không ở trạng thái chờ.");
      }
      if (room.questions.length === 0) {
        return sendArenaError(socket, ack, "Phòng chưa có câu hỏi để thi đấu.");
      }

      const invalidQuestionIndex = room.questions.findIndex((question) => !isValidQuestion(question));
      if (invalidQuestionIndex !== -1) {
        return sendArenaError(socket, ack, `Câu hỏi số ${invalidQuestionIndex + 1} thiếu nội dung, lựa chọn hoặc đáp án hợp lệ.`);
      }

      room.status = "IN_PROGRESS";
      room.currentQuestionIndex = 0;
      // Players who did not reconnect to the lobby do not enter the match.
      for (const [id, player] of room.players) {
        if (player.disconnected) {
          clearTimeout(room.disconnectTimers?.get(id));
          room.disconnectTimers?.delete(id);
          room.players.delete(id);
        }
      }
      room.players.forEach((player) => {
        player.score = 0;
        player.correctCount = 0;
        player.answeredCurrent = false;
      });

      pushMonitorLog("SOCKET", "start_match", { roomPin, by: socket.id });
      broadcastMonitorState();
      sendCurrentQuestion(io, room);
      acknowledge(ack, { success: true, roomPin, status: room.status });
    });

    // 5. Mỗi người chơi chỉ được nộp một đáp án cho câu hiện tại (MCQ / TRUE_FALSE / ORDERING).
    socket.on("submit_answer", (payload = {}, ack) => {
      const roomPin = String(payload.roomPin || "").trim();
      const room = activeRooms.get(roomPin);
      const player = room?.players.get(socket.id);
      const questionIndex = Number(payload.questionIndex);

      if (!room || room.status !== "IN_PROGRESS") {
        return sendArenaError(socket, ack, "Không tìm thấy trận đấu đang diễn ra.");
      }
      if (!player) {
        return sendArenaError(socket, ack, "Bạn không ở trong phòng đấu này.");
      }
      if (room.isResolvingQuestion || questionIndex !== room.currentQuestionIndex) {
        return sendArenaError(socket, ack, "Câu hỏi này đã kết thúc hoặc không còn hiện hành.");
      }
      if (player.answeredCurrent) {
        return sendArenaError(socket, ack, "Bạn đã gửi đáp án cho câu hỏi này rồi.");
      }

      const question = room.questions[room.currentQuestionIndex];
      const qType = normalizeQuestionType(question);
      let isCorrect = false;
      let selectedOption = -1;
      let orderedAnswers = null;

      if (qType === "ORDERING") {
        const incomingOrder = Array.isArray(payload.orderedAnswers)
          ? payload.orderedAnswers.map((s) => String(s || "").trim())
          : null;
        if (!incomingOrder || incomingOrder.length !== question.options.length) {
          return sendArenaError(socket, ack, "Thứ tự sắp xếp chưa đủ các bước hợp lệ.");
        }
        if (Date.now() > room.deadlineAt) {
          resolveCurrentQuestion(io, room);
          return sendArenaError(socket, ack, "Đã hết thời gian trả lời câu hỏi.");
        }
        orderedAnswers = incomingOrder;
        isCorrect = question.options.every((step, idx) => String(step).trim() === incomingOrder[idx]);
      } else {
        selectedOption = Number(payload.selectedOption);
        if (payload.selectedOption === undefined || payload.selectedOption === null || payload.selectedOption === ""
            || !Number.isInteger(selectedOption) || selectedOption < 0 || selectedOption >= question.options.length) {
          return sendArenaError(socket, ack, "Lựa chọn đáp án không hợp lệ.");
        }
        if (Date.now() > room.deadlineAt) {
          resolveCurrentQuestion(io, room);
          return sendArenaError(socket, ack, "Đã hết thời gian trả lời câu hỏi.");
        }
        isCorrect = selectedOption === Number(question.correctOption);
      }

      const receivedAt = Date.now();
      const timeLimitMs = getTimeLimitMs(question);
      const elapsedMs = Math.min(timeLimitMs, Math.max(0, receivedAt - room.questionStartedAt));
      // Đồng bộ với ScoreCalculator.java: đúng trước khi hết giờ luôn đạt tối thiểu 500 điểm.
      const points = isCorrect
        ? Math.max(500, Math.floor(1000 * (1 - elapsedMs / (2 * timeLimitMs))))
        : 0;

      player.answeredCurrent = true;
      player.score += points;
      if (isCorrect) player.correctCount += 1;
      room.answers.set(socket.id, {
        userId: player.userId,
        displayName: player.displayName,
        selectedOption,
        orderedAnswers,
        isCorrect,
        points
      });

      pushMonitorLog("SOCKET", "submit_answer", {
        roomPin,
        player: player.displayName,
        questionIndex,
        questionType: qType,
        isCorrect,
        points
      });
      broadcastMonitorState();
      acknowledge(ack, { success: true, isCorrect, points });

      if (Array.from(room.players.values()).every((roomPlayer) => roomPlayer.answeredCurrent)) {
        resolveCurrentQuestion(io, room);
      }
    });

    // Người chơi có thể rời phòng mà vẫn giữ kết nối Socket.IO cho màn hình khác.
    socket.on("leave_room", (payload = {}, ack) => {
      const roomPin = String(payload.roomPin || "").trim();
      const roomsToLeave = roomPin
        ? [[roomPin, activeRooms.get(roomPin)]]
        : Array.from(activeRooms.entries()).filter(([, room]) => room.players.has(socket.id));
      let roomsLeft = 0;

      for (const [pin, room] of roomsToLeave) {
        if (removePlayerFromRoom(io, socket, pin, room, false)) roomsLeft += 1;
      }

      acknowledge(ack, { success: true, roomsLeft });
    });

    // Dọn các phòng còn lại khi người chơi ngắt kết nối đột ngột.
    socket.on("disconnect", () => {
      for (const [roomPin, room] of Array.from(activeRooms.entries())) {
        removePlayerFromRoom(io, socket, roomPin, room, true);
      }
      broadcastMonitorState();
    });
  });
}

function sendCurrentQuestion(io, room) {
  if (room.status !== "IN_PROGRESS") return;
  if (room.currentQuestionIndex >= room.questions.length) {
    finishMatch(io, room);
    return;
  }

  clearTimeout(room.questionTimer);
  clearTimeout(room.transitionTimer);
  room.transitionTimer = null;
  room.isResolvingQuestion = false;
  room.answers = new Map();

  const question = room.questions[room.currentQuestionIndex];
  const qType = normalizeQuestionType(question);
  const now = Date.now();
  const timeLimitMs = getTimeLimitMs(question);
  room.questionStartedAt = now;
  room.deadlineAt = now + timeLimitMs;
  room.currentShuffledOptions = qType === "ORDERING"
    ? shuffleArrayNonTrivial(question.options)
    : null;
  room.players.forEach((player) => {
    player.answeredCurrent = false;
  });

  // Không gửi correctOption/explanation/correctOrder trước khi câu hỏi được tổng kết.
  io.to(room.roomPin).emit("new_question", {
    roomPin: room.roomPin,
    questionIndex: room.currentQuestionIndex,
    totalQuestions: room.questions.length,
    questionType: qType,
    questionText: question.questionText,
    options: qType === "ORDERING" ? room.currentShuffledOptions : question.options,
    timeLimitSec: timeLimitMs / 1000,
    serverTime: now,
    deadlineAt: room.deadlineAt
  });

  room.questionTimer = setTimeout(() => resolveCurrentQuestion(io, room), timeLimitMs);
  pushMonitorLog("SOCKET", "new_question", {
    roomPin: room.roomPin,
    questionIndex: room.currentQuestionIndex
  });
  broadcastMonitorState();
}

function resolveCurrentQuestion(io, room) {
  if (room.status !== "IN_PROGRESS" || room.isResolvingQuestion) return;
  room.isResolvingQuestion = true;
  clearTimeout(room.questionTimer);
  room.questionTimer = null;

  const questionIndex = room.currentQuestionIndex;
  const question = room.questions[questionIndex];
  const qType = normalizeQuestionType(question);
  const playerAnswers = Array.from(room.answers.values());
  const nextQuestionIndex = questionIndex + 1;

  io.to(room.roomPin).emit("question_result", {
    roomPin: room.roomPin,
    questionIndex,
    questionType: qType,
    correctOption: qType === "ORDERING" ? -1 : Number(question.correctOption),
    correctOrder: qType === "ORDERING" ? question.options : null,
    explanation: question.explanation || "",
    answers: playerAnswers,
    leaderboard: buildLeaderboard(room),
    hasNextQuestion: nextQuestionIndex < room.questions.length
  });

  pushMonitorLog("SOCKET", "question_result", {
    roomPin: room.roomPin,
    questionIndex,
    leaderboard: buildLeaderboard(room)
  });
  broadcastMonitorState();

  room.transitionTimer = setTimeout(() => {
    if (room.status !== "IN_PROGRESS") return;
    room.currentQuestionIndex = nextQuestionIndex;
    sendCurrentQuestion(io, room);
  }, RESULT_DISPLAY_MS);
}

function finishMatch(io, room) {
  clearRoomTimers(room);
  room.status = "FINISHED";
  room.isResolvingQuestion = true;

  const leaderboard = buildLeaderboard(room);
  room.finishedAt = Date.now();
  room.matchResult = {
    roomPin: room.roomPin,
    quizSetId: room.quizSetId,
    quizTitle: room.quizTitle,
    finishedAt: room.finishedAt,
    totalQuestions: room.questions.length,
    leaderboard
  };
  room.resultCleanupTimer = setTimeout(() => {
    if (activeRooms.get(room.roomPin) === room) {
      clearRoomTimers(room);
      activeRooms.delete(room.roomPin);
      broadcastMonitorState();
    }
  }, RESULT_ROOM_RETENTION_MS);
  room.resultCleanupTimer.unref?.();
  io.to(room.roomPin).emit("match_finished", room.matchResult);
  pushMonitorLog("SOCKET", "match_finished", { roomPin: room.roomPin, leaderboard });
  broadcastMonitorState();
}

function buildLeaderboard(room) {
  return Array.from(room.players.values())
    .map((player) => ({
      userId: player.userId,
      displayName: player.displayName,
      score: player.score,
      correctCount: player.correctCount || 0,
      isHost: player.isHost
    }))
    .sort((a, b) => b.score - a.score || a.displayName.localeCompare(b.displayName))
    .map((player, index) => ({ ...player, rank: index + 1 }));
}

function normalizeQuestionType(question) {
  const raw = String(question?.questionType || "").trim().toUpperCase();
  if (raw === "TRUE_FALSE" || raw === "TF" || raw === "BOOLEAN") return "TRUE_FALSE";
  if (raw === "ORDERING" || raw === "ORDER" || raw === "DRAG_ORDER") return "ORDERING";
  if (raw === "MCQ") return "MCQ";
  if (Array.isArray(question?.options) && question.options.length === 2) return "TRUE_FALSE";
  return "MCQ";
}

function shuffleArrayNonTrivial(list) {
  const arr = Array.isArray(list) ? [...list] : [];
  if (arr.length <= 1) return arr;
  for (let attempt = 0; attempt < 8; attempt++) {
    for (let i = arr.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [arr[i], arr[j]] = [arr[j], arr[i]];
    }
    if (arr.some((v, idx) => v !== list[idx])) return arr;
  }
  [arr[0], arr[arr.length - 1]] = [arr[arr.length - 1], arr[0]];
  return arr;
}

function isValidQuestion(question) {
  if (!question || typeof question.questionText !== "string" || !question.questionText.trim()) {
    return false;
  }
  if (!Array.isArray(question.options)) return false;
  const qType = normalizeQuestionType(question);
  if (qType === "ORDERING") {
    return question.options.length >= 3
      && question.options.length <= 8
      && question.options.every((opt) => typeof opt === "string" && opt.trim().length > 0);
  }
  const hasCorrectOption = question?.correctOption !== undefined
    && question?.correctOption !== null
    && question?.correctOption !== "";
  return Boolean(
    question.options.length >= 2
    && hasCorrectOption
    && Number.isInteger(Number(question.correctOption))
    && Number(question.correctOption) >= 0
    && Number(question.correctOption) < question.options.length
  );
}

function getTimeLimitMs(question) {
  const seconds = Number(question.timeLimitSec);
  return (Number.isFinite(seconds) && seconds > 0 ? seconds : 15) * 1000;
}

function sendArenaError(socket, ack, message) {
  const error = { success: false, message };
  socket.emit("arena_error", error);
  acknowledge(ack, error);
  return error;
}

function removePlayerFromRoom(io, socket, roomPin, room, disconnecting) {
  if (!room || !room.players.has(socket.id)) return false;

  const leaving = room.players.get(socket.id);
  if (disconnecting && room.status === "IN_PROGRESS") {
    leaving.disconnected = true;
    pushMonitorLog("SOCKET", "PLAYER_DISCONNECTED", { roomPin, player: leaving.displayName });

    // Keep the room until the match finishes so even the last player can rejoin.
    io.to(roomPin).emit("room_updated", serializeRoom(room));
    broadcastMonitorState();
    return true;
  }

  if (disconnecting && room.status === "WAITING") {
    leaving.disconnected = true;
    room.disconnectTimers ??= new Map();
    const timer = setTimeout(() => {
      room.disconnectTimers.delete(socket.id);
      if (activeRooms.get(roomPin) !== room || room.status !== "WAITING"
          || !room.players.get(socket.id)?.disconnected) return;
      removePlayerFromRoom(io, socket, roomPin, room, false);
    }, LOBBY_RECONNECT_GRACE_MS);
    timer.unref?.();
    room.disconnectTimers.set(socket.id, timer);
    io.to(roomPin).emit("room_updated", serializeRoom(room));
    broadcastMonitorState();
    return true;
  }

  if (disconnecting && room.status === "FINISHED") {
    leaving.disconnected = true;
    pushMonitorLog("SOCKET", "PLAYER_DISCONNECTED", { roomPin, player: leaving.displayName });
    broadcastMonitorState();
    return true;
  }

  room.players.delete(socket.id);
  room.answers.delete(socket.id);
  if (!disconnecting) socket.leave(roomPin);

  pushMonitorLog("SOCKET", "PLAYER_LEFT", { roomPin, player: leaving.displayName });

  if (room.players.size === 0) {
    clearRoomTimers(room);
    activeRooms.delete(roomPin);
  } else {
    if (room.status === "WAITING" && room.hostSocketId === socket.id) {
      room.createRequestId = null;
      for (const player of room.players.values()) player.isHost = false;
      const [nextHostSocketId, nextHost] = room.players.entries().next().value;
      room.hostSocketId = nextHostSocketId;
      nextHost.isHost = true;
    }

    io.to(roomPin).emit("room_updated", serializeRoom(room));
    if (room.status === "IN_PROGRESS" && !room.isResolvingQuestion
        && Array.from(room.players.values()).every((roomPlayer) => roomPlayer.answeredCurrent)) {
      resolveCurrentQuestion(io, room);
    }
  }

  broadcastMonitorState();
  return true;
}

function acknowledge(ack, payload) {
  if (typeof ack === "function") ack(payload);
}

function clearRoomTimers(room) {
  clearTimeout(room.questionTimer);
  clearTimeout(room.transitionTimer);
  clearTimeout(room.resultCleanupTimer);
  for (const timer of room.disconnectTimers?.values() || []) clearTimeout(timer);
  room.disconnectTimers?.clear();
  room.questionTimer = null;
  room.transitionTimer = null;
  room.resultCleanupTimer = null;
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
