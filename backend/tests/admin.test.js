import assert from "node:assert/strict";
import test from "node:test";
import { createQuizArenaServer } from "../src/server.js";

test("Admin Console Portal: Auth, Overview, Users CRUD, Quizzes CRUD, Live Room Force-Close & CSV Export", async () => {
  const prevAdminUser = process.env.ADMIN_USERNAME;
  const prevAdminPass = process.env.ADMIN_PASSWORD;
  process.env.ADMIN_USERNAME = "admin_test";
  process.env.ADMIN_PASSWORD = "TestPassword#2026";

  const { httpServer, io } = createQuizArenaServer();
  await new Promise((resolve) => httpServer.listen(0, "127.0.0.1", resolve));
  const { port } = httpServer.address();
  const baseUrl = `http://127.0.0.1:${port}`;

  try {
    // 1. Trang HTML /admin phục vụ đúng
    const pageRes = await fetch(`${baseUrl}/admin`);
    assert.equal(pageRes.status, 200);
    const pageHtml = await pageRes.text();
    assert.match(pageHtml, /Quiz Arena — Admin Console/);

    // 2. Chặn truy cập chưa đăng nhập
    const unauthRes = await fetch(`${baseUrl}/api/admin/overview`);
    assert.equal(unauthRes.status, 401);

    // 3. Từ chối sai mật khẩu
    const badLoginRes = await fetch(`${baseUrl}/api/admin/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username: "admin_test", password: "wrong" })
    });
    assert.equal(badLoginRes.status, 401);

    // 4. Đăng nhập hợp lệ
    const loginRes = await fetch(`${baseUrl}/api/admin/auth/login`, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ username: "admin_test", password: "TestPassword#2026" })
    });
    assert.equal(loginRes.status, 200);
    const loginJson = await loginRes.json();
    assert.equal(loginJson.success, true);
    const token = loginJson.data.token;
    assert.ok(token.length > 20);
    const authHeaders = { Authorization: `Bearer ${token}`, "Content-Type": "application/json" };

    // 5. Tổng quan KPI & Charts
    const overviewRes = await fetch(`${baseUrl}/api/admin/overview`, { headers: authHeaders });
    assert.equal(overviewRes.status, 200);
    const overviewJson = await overviewRes.json();
    assert.equal(overviewJson.success, true);
    assert.ok(overviewJson.data.kpis.totalUsers >= 1);
    assert.equal(overviewJson.data.charts.dailyTrend.length, 7);

    // 6. Quản lý Users: liệt kê, cập nhật XP + khóa tài khoản, reset password
    const usersRes = await fetch(`${baseUrl}/api/admin/users`, { headers: authHeaders });
    const usersJson = await usersRes.json();
    assert.equal(usersJson.success, true);
    const firstUid = usersJson.data.users[0].uid;

    const patchUserRes = await fetch(`${baseUrl}/api/admin/users/${firstUid}`, {
      method: "PATCH",
      headers: authHeaders,
      body: JSON.stringify({ totalScore: 9999, disabled: true })
    });
    const patchUserJson = await patchUserRes.json();
    assert.equal(patchUserJson.success, true);
    assert.equal(patchUserJson.data.totalScore, 9999);
    assert.equal(patchUserJson.data.disabled, true);

    const resetRes = await fetch(`${baseUrl}/api/admin/users/${firstUid}/reset-password`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify({ newPassword: "NewSecret123" })
    });
    const resetJson = await resetRes.json();
    assert.equal(resetJson.success, true);

    // 7. Quản lý Quiz Sets: Tạo mới -> Sửa -> Xóa
    const createQuizRes = await fetch(`${baseUrl}/api/admin/quizzes`, {
      method: "POST",
      headers: authHeaders,
      body: JSON.stringify({
        title: "Bộ đề Kiểm thử Admin",
        description: "Sinh từ test tự động",
        difficulty: "easy",
        publicQuiz: true,
        questions: [
          {
            questionText: "1 + 1 bằng mấy?",
            options: ["1", "2", "3", "4"],
            correctOption: 1,
            explanation: "1 + 1 = 2",
            timeLimitSec: 15
          }
        ]
      })
    });
    assert.equal(createQuizRes.status, 201);
    const createdQuiz = (await createQuizRes.json()).data;

    const patchQuizRes = await fetch(`${baseUrl}/api/admin/quizzes/${createdQuiz.id}`, {
      method: "PATCH",
      headers: authHeaders,
      body: JSON.stringify({ publicQuiz: false })
    });
    assert.equal((await patchQuizRes.json()).data.publicQuiz, false);

    const delQuizRes = await fetch(`${baseUrl}/api/admin/quizzes/${createdQuiz.id}`, {
      method: "DELETE",
      headers: authHeaders
    });
    assert.equal((await delQuizRes.json()).success, true);

    // 8. Quản lý Live Room: Tạo phòng mẫu -> Đóng cưỡng bức
    const demoRoomRes = await fetch(`${baseUrl}/api/admin/rooms/demo`, {
      method: "POST",
      headers: authHeaders
    });
    const pin = (await demoRoomRes.json()).data.roomPin;
    assert.equal(pin.length, 6);

    const closeRoomRes = await fetch(`${baseUrl}/api/admin/rooms/${pin}`, {
      method: "DELETE",
      headers: authHeaders
    });
    assert.equal(closeRoomRes.status, 200);
    assert.equal((await closeRoomRes.json()).success, true);

    // 9. Xuất CSV có UTF-8 BOM
    const csvRes = await fetch(`${baseUrl}/api/admin/export/users?format=csv`, { headers: authHeaders });
    assert.equal(csvRes.status, 200);
    const csvText = await csvRes.text();
    assert.match(csvText, /UID,TenHienThi,Email/);

    // 10. Đăng xuất thu hồi token
    const logoutRes = await fetch(`${baseUrl}/api/admin/auth/logout`, {
      method: "POST",
      headers: authHeaders
    });
    assert.equal(logoutRes.status, 200);

    const afterLogoutRes = await fetch(`${baseUrl}/api/admin/auth/me`, { headers: authHeaders });
    assert.equal(afterLogoutRes.status, 401);
  } finally {
    if (prevAdminUser === undefined) delete process.env.ADMIN_USERNAME;
    else process.env.ADMIN_USERNAME = prevAdminUser;
    if (prevAdminPass === undefined) delete process.env.ADMIN_PASSWORD;
    else process.env.ADMIN_PASSWORD = prevAdminPass;
    io.close();
    await new Promise((resolve) => httpServer.close(resolve));
  }
});
