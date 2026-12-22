import assert from "node:assert/strict";
import { once } from "node:events";
import test from "node:test";
import { io as createClient } from "socket.io-client";
import { createQuizArenaServer } from "../src/server.js";

test("Room creation can be retried and the last player can rejoin a match", async () => {
  const { httpServer, io } = createQuizArenaServer();
  await new Promise((resolve) => httpServer.listen(0, "127.0.0.1", resolve));
  const url = `http://127.0.0.1:${httpServer.address().port}`;
  let client = createClient(url, { transports: ["websocket"] });
  const request = (event, payload) => new Promise((resolve, reject) => {
    client.timeout(4000).emit(event, payload, (error, response) => error ? reject(error) : resolve(response));
  });
  const disconnect = async () => {
    const serverSocket = io.sockets.sockets.get(client.id);
    const ended = once(serverSocket, "disconnect");
    client.disconnect();
    await ended;
  };
  const reconnect = async () => {
    client = createClient(url, { transports: ["websocket"] });
    await once(client, "connect");
  };
  try {
    await once(client, "connect");
    const payload = {
      requestId: "create-once", userId: "host", displayName: "Host", quizTitle: "Test",
      questions: [{ questionText: "1 + 1?", options: ["1", "2"], correctOption: 1, timeLimitSec: 15 }]
    };
    const created = await request("create_room", payload);
    await disconnect();
    await reconnect();
    const retried = await request("create_room", payload);
    assert.equal(retried.room.roomPin, created.room.roomPin);
    assert.equal((await request("start_match", { roomPin: created.room.roomPin })).success, true);
    await disconnect();
    await reconnect();
    const joined = await request("join_room", { roomPin: created.room.roomPin, userId: "host" });
    assert.equal(joined.success, true);
    assert.equal(joined.room.status, "IN_PROGRESS");
    assert.equal((await request("submit_answer", {
      roomPin: created.room.roomPin, questionIndex: 0, selectedOption: 1
    })).success, true);
    await request("leave_room", { roomPin: created.room.roomPin });
  } finally {
    client.disconnect();
    await new Promise((resolve) => io.close(resolve));
  }
});
