import assert from "node:assert/strict";
import test from "node:test";
import { io as createClient } from "socket.io-client";
import { createQuizArenaServer } from "../src/server.js";

test("QuizArena Backend Smoke Test: Health, Monitor UI, AI JSON & Multipart, Study Feedback & Socket Room PIN", async () => {
  const previousKey = process.env.GEMINI_API_KEY;
  const previousFallback = process.env.ALLOW_MOCK_AI_FALLBACK;
  // Chạy test tự động ở chế độ deterministic offline để không phụ thuộc mạng ngoài hay quota API
  process.env.GEMINI_API_KEY = "";
  process.env.ALLOW_MOCK_AI_FALLBACK = "true";

  const { httpServer, io } = createQuizArenaServer();
  await new Promise((resolve) => httpServer.listen(0, "127.0.0.1", resolve));
  const { port } = httpServer.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    // 1. Kiểm tra giao diện Live Monitor HTML
    const htmlRes = await fetch(`${baseUrl}/`);
    assert.equal(htmlRes.status, 200);
    const htmlText = await htmlRes.text();
    assert.match(htmlText, /Live Server Monitor/);

    // 2. Kiểm tra REST /api/health
    const healthRes = await fetch(`${baseUrl}/api/health`);
    const healthJson = await healthRes.json();
    assert.equal(healthJson.success, true);

    // 3. Kiểm tra REST /api/ai/generate-quiz với JSON rawText
    const aiRes = await fetch(`${baseUrl}/api/ai/generate-quiz`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        rawText: "Giao thức TCP và UDP trong mạng máy tính",
        count: 3,
        difficulty: "medium"
      })
    });
    const aiJson = await aiRes.json();
    assert.equal(aiJson.success, true);
    assert.equal(aiJson.data.questions.length, 3);
    assert.equal(aiJson.data.questions[0].options.length, 4);

    // 4. Kiểm tra REST /api/ai/generate-quiz với Multipart Upload file tài liệu (.txt/.pdf)
    const form = new FormData();
    form.append("document", new Blob(["Tầng giao vận gồm TCP và UDP."], { type: "text/plain" }), "Chuong3_TCP.txt");
    form.append("count", "4");
    form.append("difficulty", "hard");
    const uploadRes = await fetch(`${baseUrl}/api/ai/generate-quiz`, {
      method: "POST",
      body: form
    });
    const uploadJson = await uploadRes.json();
    assert.equal(uploadJson.success, true);
    assert.equal(uploadJson.data.questions.length, 4);
    assert.match(uploadJson.data.title, /Chuong3_TCP/);

    // 5. Kiểm tra REST /api/ai/study-feedback
    const fbRes = await fetch(`${baseUrl}/api/ai/study-feedback`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        quizTitle: "Mạng máy tính TCP/IP",
        correctCount: 2,
        totalQuestions: 3,
        wrongQuestions: [{ questionText: "Bắt tay 3 bước của TCP là gì?" }]
      })
    });
    const fbJson = await fbRes.json();
    assert.equal(fbJson.success, true);
    assert.ok(fbJson.data.feedback.length > 20);

    // 6. Kiểm tra luồng WebSocket 2 máy ảo (Host tạo phòng PIN 6 số -> Player 2 tham gia)
    const hostClient = createClient(baseUrl, { transports: ["websocket"] });
    const playerClient = createClient(baseUrl, { transports: ["websocket"] });

    await Promise.all([
      new Promise((res) => hostClient.on("connect", res)),
      new Promise((res) => playerClient.on("connect", res))
    ]);

    const createAck = await new Promise((res) =>
      hostClient.emit(
        "create_room",
        { userId: "sv1", displayName: "Quang Huy", quizTitle: "Đề Mạng Máy Tính", questions: aiJson.data.questions },
        res
      )
    );
    assert.equal(createAck.success, true);
    assert.equal(createAck.room.roomPin.length, 6);

    const joinAck = await new Promise((res) =>
      playerClient.emit(
        "join_room",
        { roomPin: createAck.room.roomPin, userId: "sv2", displayName: "Nguyễn Thái Hùng" },
        res
      )
    );
    assert.equal(joinAck.success, true);
    assert.equal(joinAck.room.players.length, 2);

    hostClient.disconnect();
    playerClient.disconnect();
  } finally {
    process.env.GEMINI_API_KEY = previousKey;
    process.env.ALLOW_MOCK_AI_FALLBACK = previousFallback;
    io.close();
    await new Promise((resolve) => httpServer.close(resolve));
  }
});
