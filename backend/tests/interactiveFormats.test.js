import test from "node:test";
import assert from "node:assert/strict";
import { io as ioc } from "socket.io-client";
import { createQuizArenaServer } from "../src/server.js";

test("AI PDF Flashcards endpoint & Multi-format (TRUE_FALSE + ORDERING) Arena Socket grading", async () => {
  const prevKey = process.env.GEMINI_API_KEY;
  const prevFallback = process.env.ALLOW_MOCK_AI_FALLBACK;
  process.env.GEMINI_API_KEY = ""; // Dùng fallback deterministic để test nhanh & ổn định
  process.env.ALLOW_MOCK_AI_FALLBACK = "true";

  const { httpServer, io } = createQuizArenaServer();
  await new Promise((resolve) => httpServer.listen(0, "127.0.0.1", resolve));
  const { port } = httpServer.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  let hostSocket = null;
  let guestSocket = null;
  try {
    // 1. POST /api/ai/generate-quiz với questionFormat=MIXED & includeFlashcards=true
    const mixedRes = await fetch(`${baseUrl}/api/ai/generate-quiz`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        rawText: "Mạng máy tính TCP/IP và Android Lifecycle",
        count: 6,
        difficulty: "medium",
        questionFormat: "MIXED",
        includeFlashcards: true
      })
    });
    assert.equal(mixedRes.status, 200);
    const mixedJson = await mixedRes.json();
    assert.equal(mixedJson.success, true);
    const types = new Set(mixedJson.data.questions.map((q) => q.questionType));
    assert.ok(types.has("MCQ"), "MIXED phải có câu MCQ");
    assert.ok(types.has("TRUE_FALSE"), "MIXED phải có câu TRUE_FALSE");
    assert.ok(types.has("ORDERING"), "MIXED phải có câu ORDERING");
    assert.ok(Array.isArray(mixedJson.data.studyFlashcards) && mixedJson.data.studyFlashcards.length >= 4);

    // 2. POST /api/ai/generate-flashcards (tạo riêng bộ Flashcard ôn tập kiến thức)
    const fcRes = await fetch(`${baseUrl}/api/ai/generate-flashcards`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ rawText: "7 tầng OSI và Android Activity Lifecycle", count: 5 })
    });
    assert.equal(fcRes.status, 200);
    const fcJson = await fcRes.json();
    assert.equal(fcJson.success, true);
    assert.equal(fcJson.data.flashcards.length, 5);
    assert.ok(fcJson.data.flashcards[0].front && fcJson.data.flashcards[0].back);

    // 3. Socket.IO chấm điểm câu TRUE_FALSE và câu ORDERING
    hostSocket = ioc(baseUrl, { transports: ["websocket"] });
    guestSocket = ioc(baseUrl, { transports: ["websocket"] });
    await Promise.all([
      new Promise((r) => hostSocket.once("connect", r)),
      new Promise((r) => guestSocket.once("connect", r))
    ]);

    const correctSteps = ["Client gửi SYN", "Server trả SYN-ACK", "Client gửi ACK"];
    const createAck = await new Promise((resolve) => {
      hostSocket.emit("create_room", {
        userId: "host_fmt",
        displayName: "Host",
        quizTitle: "Đề đa định dạng",
        questions: [
          {
            questionType: "TRUE_FALSE",
            questionText: "HTTPS chạy trên cổng 443.",
            options: ["Đúng", "Sai"],
            correctOption: 0,
            explanation: "Đúng.",
            timeLimitSec: 15
          },
          {
            questionType: "ORDERING",
            questionText: "Sắp xếp 3 bước bắt tay TCP",
            options: correctSteps,
            correctOption: 0,
            explanation: "SYN -> SYN-ACK -> ACK",
            timeLimitSec: 20
          }
        ]
      }, resolve);
    });
    assert.equal(createAck.success, true);
    const pin = createAck.room.roomPin;

    const joinAck = await new Promise((resolve) => {
      guestSocket.emit("join_room", { roomPin: pin, userId: "guest_fmt", displayName: "Guest" }, resolve);
    });
    assert.equal(joinAck.success, true);

    const q1Promise = new Promise((resolve) => hostSocket.once("new_question", resolve));
    hostSocket.emit("start_match", { roomPin: pin });
    const q1 = await q1Promise;
    assert.equal(q1.questionType, "TRUE_FALSE");

    // Host chọn Đúng (0), Guest chọn Sai (1) -> chờ sang câu 2 (ORDERING)
    const q2Promise = new Promise((resolve) => hostSocket.once("new_question", resolve));
    const q1ResultPromise = new Promise((resolve) => hostSocket.once("question_result", resolve));
    hostSocket.emit("submit_answer", { roomPin: pin, questionIndex: 0, selectedOption: 0 });
    guestSocket.emit("submit_answer", { roomPin: pin, questionIndex: 0, selectedOption: 1 });
    const q1Result = await q1ResultPromise;
    assert.equal(q1Result.questionType, "TRUE_FALSE");
    assert.equal(q1Result.correctOption, 0);

    const q2 = await q2Promise;
    assert.equal(q2.questionType, "ORDERING");
    assert.equal(q2.options.length, 3);
    assert.notDeepEqual(q2.options, correctSteps, "Server phải xáo trộn thứ tự trước khi gửi client");

    const q2ResultPromise = new Promise((resolve) => hostSocket.once("question_result", resolve));
    const hostOrdAck = await new Promise((resolve) => {
      hostSocket.emit("submit_answer", { roomPin: pin, questionIndex: 1, orderedAnswers: correctSteps }, resolve);
    });
    const guestOrdAck = await new Promise((resolve) => {
      guestSocket.emit("submit_answer", {
        roomPin: pin,
        questionIndex: 1,
        orderedAnswers: [...correctSteps].reverse()
      }, resolve);
    });
    assert.equal(hostOrdAck.isCorrect, true);
    assert.ok(hostOrdAck.points >= 500);
    assert.equal(guestOrdAck.isCorrect, false);
    assert.equal(guestOrdAck.points, 0);

    const q2Result = await q2ResultPromise;
    assert.equal(q2Result.questionType, "ORDERING");
    assert.deepEqual(q2Result.correctOrder, correctSteps);
  } finally {
    process.env.GEMINI_API_KEY = prevKey;
    process.env.ALLOW_MOCK_AI_FALLBACK = prevFallback;
    hostSocket?.disconnect();
    guestSocket?.disconnect();
    await new Promise((resolve) => io.close(resolve));
  }
});
