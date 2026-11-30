import assert from "node:assert/strict";
import test from "node:test";
import { io as createClient } from "socket.io-client";
import { createQuizArenaServer } from "../src/server.js";

test("QuizArena Backend Smoke Test: Health, Monitor UI, AI Fallback & WebSocket Room PIN", async () => {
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

    // 3. Kiểm tra REST /api/ai/generate-quiz (chế độ Dev Fallback khi chưa nhập key)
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

    // 4. Kiểm tra luồng WebSocket 2 máy ảo (Host tạo phòng PIN 6 số -> Player 2 tham gia)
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
    io.close();
    await new Promise((resolve) => httpServer.close(resolve));
  }
});
