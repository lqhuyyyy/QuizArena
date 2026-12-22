import express from "express";
import {
  createAdminToken,
  requireAdminAuth,
  revokeAdminToken,
  verifyAdminLogin
} from "../middleware/adminAuth.js";
import {
  createQuizSet,
  deleteAttempt,
  deleteQuizSet,
  deleteUserCascade,
  getAdminModeInfo,
  getOverviewStats,
  listAttempts,
  listAuditLogs,
  listQuizSets,
  listUsers,
  recordAuditLog,
  resetUserPassword,
  updateQuizSet,
  updateUser
} from "../services/firebaseAdminService.js";
import { getRecentLogs, pushMonitorLog } from "../monitor/monitorBus.js";
import {
  createDemoRoomForMonitor,
  forceCloseRoomByAdmin,
  getActiveRoomsSummary
} from "../socket/arenaSocket.js";

function toCsv(rows, columns) {
  const escapeCell = (val) => {
    const str = val === null || val === undefined ? "" : String(val);
    if (/[",\r\n]/.test(str)) {
      return `"${str.replace(/"/g, '""')}"`;
    }
    return str;
  };
  const header = columns.map((c) => escapeCell(c.label)).join(",");
  const lines = rows.map((row) => columns.map((c) => escapeCell(c.get(row))).join(","));
  return `\uFEFF${header}\r\n${lines.join("\r\n")}`;
}

export function createAdminRouter({ io }) {
  const router = express.Router();

  // 1. Đăng nhập Admin
  router.post("/auth/login", async (req, res) => {
    const { username, password } = req.body || {};
    const result = verifyAdminLogin(username, password);
    if (!result.ok) {
      return res.status(401).json({
        success: false,
        message: "Sai tên đăng nhập hoặc mật khẩu quản trị."
      });
    }

    const { token, expiresAt } = createAdminToken(result.username);
    await recordAuditLog({
      actor: result.username,
      action: "ADMIN_LOGIN",
      target: "portal",
      detail: "Đăng nhập cổng quản trị thành công"
    });
    pushMonitorLog("SYSTEM", "ADMIN_LOGIN", { username: result.username });

    return res.json({
      success: true,
      data: {
        token,
        expiresAt,
        admin: { username: result.username },
        usingDefaultPassword: result.usingDefaultPassword,
        modeInfo: getAdminModeInfo()
      }
    });
  });

  // Tất cả endpoint bên dưới bắt buộc xác thực Admin Bearer Token
  router.use(requireAdminAuth);

  router.get("/auth/me", (req, res) => {
    res.json({
      success: true,
      data: {
        admin: { username: req.adminUser.username },
        expiresAt: req.adminUser.expiresAt,
        usingDefaultPassword: req.adminUser.usingDefaultPassword,
        modeInfo: getAdminModeInfo()
      }
    });
  });

  router.post("/auth/logout", async (req, res) => {
    revokeAdminToken(req.adminUser.token);
    await recordAuditLog({
      actor: req.adminUser.username,
      action: "ADMIN_LOGOUT",
      target: "portal",
      detail: "Đăng xuất khỏi cổng quản trị"
    });
    res.json({ success: true });
  });

  // 2. Tổng quan & Biểu đồ KPI
  router.get("/overview", async (_req, res) => {
    try {
      const data = await getOverviewStats({
        activeRooms: getActiveRoomsSummary(),
        connectedClients: io?.engine?.clientsCount || 0
      });
      res.json({ success: true, data });
    } catch (err) {
      res.status(500).json({ success: false, message: err.message });
    }
  });

  // 3. Quản lý Tài khoản Người dùng
  router.get("/users", async (req, res) => {
    try {
      const users = await listUsers({
        search: req.query.search,
        provider: req.query.provider,
        status: req.query.status
      });
      res.json({ success: true, data: { users, modeInfo: getAdminModeInfo() } });
    } catch (err) {
      res.status(500).json({ success: false, message: err.message });
    }
  });

  router.patch("/users/:uid", async (req, res) => {
    try {
      const updated = await updateUser(req.params.uid, req.body || {});
      await recordAuditLog({
        actor: req.adminUser.username,
        action: typeof req.body?.disabled === "boolean"
          ? (req.body.disabled ? "USER_DISABLED" : "USER_ENABLED")
          : "USER_UPDATED",
        target: req.params.uid,
        detail: req.body || {}
      });
      res.json({ success: true, data: updated });
    } catch (err) {
      res.status(400).json({ success: false, message: err.message });
    }
  });

  router.post("/users/:uid/reset-password", async (req, res) => {
    try {
      const result = await resetUserPassword(req.params.uid, req.body?.newPassword || "");
      await recordAuditLog({
        actor: req.adminUser.username,
        action: "USER_PASSWORD_RESET",
        target: req.params.uid,
        detail: result.mode
      });
      res.json({ success: true, data: result });
    } catch (err) {
      res.status(400).json({ success: false, message: err.message });
    }
  });

  router.delete("/users/:uid", async (req, res) => {
    try {
      const deleteAttempts = req.query.deleteAttempts !== "false";
      const result = await deleteUserCascade(req.params.uid, { deleteAttempts });
      await recordAuditLog({
        actor: req.adminUser.username,
        action: "USER_DELETED",
        target: req.params.uid,
        detail: result
      });
      res.json({ success: true, data: result });
    } catch (err) {
      res.status(400).json({ success: false, message: err.message });
    }
  });

  // 4. Quản lý Ngân hàng đề (quiz_sets)
  router.get("/quizzes", async (req, res) => {
    try {
      const quizzes = await listQuizSets({
        search: req.query.search,
        difficulty: req.query.difficulty,
        visibility: req.query.visibility
      });
      res.json({ success: true, data: { quizzes, modeInfo: getAdminModeInfo() } });
    } catch (err) {
      res.status(500).json({ success: false, message: err.message });
    }
  });

  router.post("/quizzes", async (req, res) => {
    try {
      const created = await createQuizSet(req.body || {}, req.adminUser.username);
      await recordAuditLog({
        actor: req.adminUser.username,
        action: "QUIZ_CREATED",
        target: created.id,
        detail: created.title
      });
      res.status(201).json({ success: true, data: created });
    } catch (err) {
      res.status(400).json({ success: false, message: err.message });
    }
  });

  router.patch("/quizzes/:id", async (req, res) => {
    try {
      const updated = await updateQuizSet(req.params.id, req.body || {});
      await recordAuditLog({
        actor: req.adminUser.username,
        action: "QUIZ_UPDATED",
        target: req.params.id,
        detail: updated.title || req.params.id
      });
      res.json({ success: true, data: updated });
    } catch (err) {
      res.status(400).json({ success: false, message: err.message });
    }
  });

  router.delete("/quizzes/:id", async (req, res) => {
    try {
      const result = await deleteQuizSet(req.params.id);
      await recordAuditLog({
        actor: req.adminUser.username,
        action: "QUIZ_DELETED",
        target: req.params.id,
        detail: "Xóa bộ đề khỏi Firestore"
      });
      res.json({ success: true, data: result });
    } catch (err) {
      res.status(400).json({ success: false, message: err.message });
    }
  });

  // 5. Quản lý Lịch sử Làm bài (attempts)
  router.get("/attempts", async (req, res) => {
    try {
      const attempts = await listAttempts({
        search: req.query.search,
        mode: req.query.mode
      });
      res.json({ success: true, data: { attempts, modeInfo: getAdminModeInfo() } });
    } catch (err) {
      res.status(500).json({ success: false, message: err.message });
    }
  });

  router.delete("/attempts/:id", async (req, res) => {
    try {
      const result = await deleteAttempt(req.params.id);
      await recordAuditLog({
        actor: req.adminUser.username,
        action: "ATTEMPT_DELETED",
        target: req.params.id,
        detail: "Xóa bản ghi lượt thi"
      });
      res.json({ success: true, data: result });
    } catch (err) {
      res.status(400).json({ success: false, message: err.message });
    }
  });

  // 6. Quản lý Phòng Đấu Trực Tiếp (Socket.IO)
  router.get("/rooms", (_req, res) => {
    res.json({
      success: true,
      data: {
        rooms: getActiveRoomsSummary(),
        connectedClients: io?.engine?.clientsCount || 0,
        logs: getRecentLogs(40)
      }
    });
  });

  router.post("/rooms/demo", async (req, res) => {
    const roomPin = createDemoRoomForMonitor();
    await recordAuditLog({
      actor: req.adminUser.username,
      action: "ROOM_DEMO_CREATED",
      target: roomPin,
      detail: "Tạo phòng PIN mẫu từ trang Admin"
    });
    res.json({ success: true, data: { roomPin } });
  });

  router.delete("/rooms/:roomPin", async (req, res) => {
    const closed = forceCloseRoomByAdmin(io, req.params.roomPin);
    if (!closed) {
      return res.status(404).json({ success: false, message: `Không tìm thấy phòng PIN ${req.params.roomPin}.` });
    }
    await recordAuditLog({
      actor: req.adminUser.username,
      action: "ROOM_FORCE_CLOSED",
      target: req.params.roomPin,
      detail: `Đóng cưỡng bức phòng đấu (${closed.quizTitle})`
    });
    return res.json({ success: true, data: closed });
  });

  // 7. Nhật ký thao tác Admin (Audit Logs)
  router.get("/audit-logs", async (_req, res) => {
    try {
      const logs = await listAuditLogs(60);
      res.json({ success: true, data: { logs } });
    } catch (err) {
      res.status(500).json({ success: false, message: err.message });
    }
  });

  // 8. Xuất dữ liệu CSV / JSON phục vụ báo cáo
  router.get("/export/:collection", async (req, res) => {
    try {
      const col = String(req.params.collection || "").toLowerCase();
      const format = String(req.query.format || "csv").toLowerCase();
      let rows = [];
      let columns = [];

      if (col === "users") {
        rows = await listUsers();
        columns = [
          { label: "UID", get: (r) => r.uid },
          { label: "TenHienThi", get: (r) => r.displayName },
          { label: "Email", get: (r) => r.email },
          { label: "SoDienThoai", get: (r) => r.phoneNumber },
          { label: "NguonDangNhap", get: (r) => r.authProvider },
          { label: "TongXP", get: (r) => r.totalScore },
          { label: "SoLuotThi", get: (r) => r.attemptCount },
          { label: "TrangThai", get: (r) => (r.disabled ? "Khoa" : "HoatDong") }
        ];
      } else if (col === "quizzes") {
        rows = await listQuizSets();
        columns = [
          { label: "ID", get: (r) => r.id },
          { label: "TieuDe", get: (r) => r.title },
          { label: "DoKho", get: (r) => r.difficulty },
          { label: "SoCauHoi", get: (r) => (r.questions || []).length },
          { label: "NguoiTao", get: (r) => r.creatorName },
          { label: "NguonTao", get: (r) => r.generatedBy },
          { label: "CongKhai", get: (r) => (r.publicQuiz ? "Public" : "Private") }
        ];
      } else if (col === "attempts") {
        rows = await listAttempts();
        columns = [
          { label: "ID", get: (r) => r.id },
          { label: "UserUID", get: (r) => r.userUid },
          { label: "NguoiChoi", get: (r) => r.userName },
          { label: "BoDe", get: (r) => r.quizTitle },
          { label: "CheDo", get: (r) => r.mode },
          { label: "Diem", get: (r) => r.score },
          { label: "Dung", get: (r) => r.correctCount },
          { label: "TongCau", get: (r) => r.totalQuestions },
          { label: "ThoiGian", get: (r) => (r.completedAt ? new Date(r.completedAt).toISOString() : "") }
        ];
      } else {
        return res.status(400).json({ success: false, message: "Collection xuất không hợp lệ (users | quizzes | attempts)." });
      }

      if (format === "json") {
        res.setHeader("Content-Type", "application/json; charset=utf-8");
        res.setHeader("Content-Disposition", `attachment; filename="quizarena_${col}.json"`);
        return res.send(JSON.stringify(rows, null, 2));
      }

      const csv = toCsv(rows, columns);
      res.setHeader("Content-Type", "text/csv; charset=utf-8");
      res.setHeader("Content-Disposition", `attachment; filename="quizarena_${col}.csv"`);
      return res.send(csv);
    } catch (err) {
      return res.status(500).json({ success: false, message: err.message });
    }
  });

  return router;
}
