import "dotenv/config";
import http from "node:http";
import path from "node:path";
import { fileURLToPath } from "node:url";
import cors from "cors";
import express from "express";
import { Server as SocketIOServer } from "socket.io";

import { attachMonitorNamespace, pushMonitorLog } from "./monitor/monitorBus.js";
import { createAdminRouter } from "./routes/adminRoutes.js";
import aiRoutes from "./routes/aiRoutes.js";
import {
  createDemoRoomForMonitor,
  getActiveRoomsSummary,
  registerArenaSocketHandlers
} from "./socket/arenaSocket.js";
import { isGeminiConfigured } from "./services/geminiService.js";

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);

export function createQuizArenaServer() {
  const app = express();
  const httpServer = http.createServer(app);
  const io = new SocketIOServer(httpServer, {
    cors: { origin: "*" }
  });

  app.use(cors());
  app.use(express.json({ limit: "15mb" }));
  app.use(express.urlencoded({ extended: true }));

  // Phục vụ giao diện Web Live Server Monitor tại http://localhost:3000
  const publicDir = path.join(__dirname, "..", "public");
  app.use(express.static(publicDir));

  // Health Check & Thông tin trạng thái hệ thống
  app.get("/api/health", (_req, res) => {
    res.json({
      success: true,
      service: "QuizArena AI Backend",
      databaseMode: "Firebase Cloud Firestore + SQLite Offline",
      geminiConfigured: isGeminiConfigured(),
      geminiModel: process.env.GEMINI_MODEL || "gemini-4-hydrogen",
      activeRoomCount: getActiveRoomsSummary().length,
      connectedClients: io.engine.clientsCount,
      serverTime: new Date().toISOString()
    });
  });

  // Xem danh sách phòng đấu đang mở (hỗ trợ cả App lẫn Monitor)
  app.get("/api/rooms", (_req, res) => {
    res.json({
      success: true,
      rooms: getActiveRoomsSummary()
    });
  });

  // Tạo nhanh 1 phòng mẫu từ giao diện Monitor để Thành viên 2 (Nguyễn Thái Hùng) test nhập PIN trên LDPlayer
  app.post("/api/rooms/demo", (_req, res) => {
    const roomPin = createDemoRoomForMonitor();
    res.json({ success: true, roomPin });
  });

  // Mount phân hệ AI của Thành viên 1 & Cổng Quản Trị (/api/admin)
  app.use("/api/ai", aiRoutes);
  app.use("/api/admin", createAdminRouter({ io }));

  // Phục vụ trang Web Quản Trị tại /admin
  app.get(["/admin", "/admin/"], (_req, res) => {
    res.sendFile(path.join(publicDir, "admin", "index.html"));
  });

  // Đăng ký Socket.IO cho Đấu trường (Thành viên 2 - Nguyễn Thái Hùng) & Namespace riêng cho Web Monitor
  registerArenaSocketHandlers(io);
  attachMonitorNamespace(io.of("/monitor"), {
    getRooms: getActiveRoomsSummary,
    getClientCount: () => io.engine.clientsCount
  });

  pushMonitorLog("SYSTEM", "SERVER_INITIALIZED", "QuizArena AI Backend ready");

  return { app, httpServer, io };
}

// Chỉ tự động listen khi chạy trực tiếp `node src/server.js` (không listen cứng khi import trong file test)
const isDirectRun = process.argv[1] && path.resolve(process.argv[1]) === path.resolve(__filename);
if (isDirectRun) {
  const PORT = Number(process.env.PORT) || 3000;
  const HOST = process.env.HOST || "0.0.0.0";
  const { httpServer } = createQuizArenaServer();
  httpServer.listen(PORT, HOST, () => {
    console.log("==============================================================");
    console.log(`  QuizArena AI Backend dang chay tai: http://${HOST}:${PORT}`);
    console.log(`  Giao dien Live Server Monitor     : http://localhost:${PORT}`);
    console.log(`  Cong Quan Tri Admin Dashboard     : http://localhost:${PORT}/admin`);
    console.log(`  Gemini API Key da cau hinh        : ${isGeminiConfigured() ? "CO (Live AI)" : "CHUA (Che do Dev Fallback)"}`);
    console.log("==============================================================");
  });
}
