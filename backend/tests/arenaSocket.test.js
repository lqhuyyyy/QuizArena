import assert from "node:assert/strict";
import test from "node:test";
import { io as createClient } from "socket.io-client";
import { createQuizArenaServer } from "../src/server.js";

test("Arena Socket Logic: start_match, scoring >= 500, reconnect in progress, and match_finished", async () => {
  const { httpServer, io } = createQuizArenaServer();
  await new Promise((resolve) => httpServer.listen(0, "127.0.0.1", resolve));
  const { port } = httpServer.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  const questions = [
    {
      questionText: "HTTPS mặc định dùng cổng nào?",
      options: ["80", "443", "22", "21"],
      correctOption: 1,
      explanation: "HTTPS dùng cổng 443.",
      timeLimitSec: 15
    }
  ];

  const hostClient = createClient(baseUrl, { transports: ["websocket"] });
  let playerClient = createClient(baseUrl, { transports: ["websocket"] });

  try {
    await Promise.all([
      new Promise((res) => hostClient.on("connect", res)),
      new Promise((res) => playerClient.on("connect", res))
    ]);

    const createAck = await new Promise((res) =>
      hostClient.emit(
        "create_room",
        { userId: "host_1", displayName: "Host", quizTitle: "Test Arena", questions },
        res
      )
    );
    assert.equal(createAck.success, true);
    const roomPin = createAck.room.roomPin;

    const joinAck = await new Promise((res) =>
      playerClient.emit(
        "join_room",
        { roomPin, userId: "player_1", displayName: "Player 1" },
        res
      )
    );
    assert.equal(joinAck.success, true);
    assert.equal(joinAck.room.players.length, 2);

    // Non-host cannot change quiz in lobby
    const playerChangeAck = await new Promise((res) =>
      playerClient.emit(
        "update_room_quiz",
        { roomPin, quizSetId: "q_hack", quizTitle: "Hack", questions },
        res
      )
    );
    assert.equal(playerChangeAck.success, false);

    // Host can change quiz while room is WAITING
    const updatedQuestions = [
      {
        questionText: "HTTPS mặc định dùng cổng nào? (Đã đổi)",
        options: ["80", "443", "22", "21"],
        correctOption: 1,
        explanation: "HTTPS dùng cổng 443.",
        timeLimitSec: 15
      }
    ];
    const roomUpdatedForPlayer = new Promise((res) => playerClient.once("room_updated", res));
    const hostChangeAck = await new Promise((res) =>
      hostClient.emit(
        "update_room_quiz",
        { roomPin, quizSetId: "quiz_updated", quizTitle: "Đề đã đổi", questions: updatedQuestions },
        res
      )
    );
    assert.equal(hostChangeAck.success, true);
    assert.equal(hostChangeAck.room.quizTitle, "Đề đã đổi");
    assert.equal(hostChangeAck.room.questionCount, 1);
    const updatedState = await roomUpdatedForPlayer;
    assert.equal(updatedState.quizTitle, "Đề đã đổi");

    const hostFirstQuestion = new Promise((res) => hostClient.once("new_question", res));
    const playerFirstQuestion = new Promise((res) => playerClient.once("new_question", res));

    const startAck = await new Promise((res) =>
      hostClient.emit("start_match", { roomPin }, res)
    );
    assert.equal(startAck.success, true);

    const [qHost, qPlayer] = await Promise.all([hostFirstQuestion, playerFirstQuestion]);
    assert.equal(qHost.questionIndex, 0);
    assert.equal(qPlayer.correctOption, undefined);

    // Simulate player_1 reconnecting mid-question with a new socket
    playerClient.disconnect();
    playerClient = createClient(baseUrl, { transports: ["websocket"] });
    await new Promise((res) => playerClient.on("connect", res));

    const resumedQuestionPromise = new Promise((res) => playerClient.once("new_question", res));
    const reconnectAck = await new Promise((res) =>
      playerClient.emit(
        "join_room",
        { roomPin, userId: "player_1", displayName: "Player 1" },
        res
      )
    );
    assert.equal(reconnectAck.success, true);
    assert.equal(reconnectAck.reconnected, true);
    assert.equal(reconnectAck.room.players.length, 2);

    const resumedQ = await resumedQuestionPromise;
    assert.equal(resumedQ.questionIndex, 0);

    const matchFinishedPromise = new Promise((res) => hostClient.once("match_finished", res));
    const questionResultPromise = new Promise((res) => hostClient.once("question_result", res));

    const hostSubmitAck = await new Promise((res) =>
      hostClient.emit("submit_answer", { roomPin, questionIndex: 0, selectedOption: 1 }, res)
    );
    assert.equal(hostSubmitAck.success, true);
    assert.equal(hostSubmitAck.isCorrect, true);
    assert.ok(hostSubmitAck.points >= 500 && hostSubmitAck.points <= 1000);

    const playerSubmitAck = await new Promise((res) =>
      playerClient.emit("submit_answer", { roomPin, questionIndex: 0, selectedOption: 0 }, res)
    );
    assert.equal(playerSubmitAck.success, true);
    assert.equal(playerSubmitAck.isCorrect, false);
    assert.equal(playerSubmitAck.points, 0);

    const qResult = await questionResultPromise;
    assert.equal(qResult.correctOption, 1);
    assert.equal(qResult.hasNextQuestion, false);

    const finished = await matchFinishedPromise;
    assert.equal(finished.leaderboard.length, 2);
    assert.equal(finished.leaderboard[0].userId, "host_1");
    assert.equal(finished.leaderboard[0].rank, 1);
  } finally {
    hostClient.disconnect();
    playerClient.disconnect();
    io.close();
    await new Promise((resolve) => httpServer.close(resolve));
  }
});
