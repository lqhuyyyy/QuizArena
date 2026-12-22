/**
 * Core Monitor Bus (Dùng chung - Hiển thị trực tiếp lên trang http://localhost:3000)
 * Ghi nhận gói tin REST / WebSocket và danh sách phòng đấu đang mở.
 */
const MAX_LOGS = 80;
const recentLogs = [];
let monitorNamespace = null;
let roomSnapshotProvider = () => [];
let clientCountProvider = () => 0;

export function attachMonitorNamespace(ioNamespace, { getRooms, getClientCount }) {
  monitorNamespace = ioNamespace;
  roomSnapshotProvider = getRooms;
  clientCountProvider = getClientCount;

  monitorNamespace.on("connection", (socket) => {
    socket.emit("monitor_init", {
      logs: recentLogs,
      rooms: roomSnapshotProvider(),
      connectedClients: clientCountProvider(),
      geminiConfigured: Boolean(process.env.GEMINI_API_KEY && process.env.GEMINI_API_KEY.trim())
    });
  });
}

export function pushMonitorLog(category, eventName, detail) {
  const entry = {
    id: `${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
    timestamp: new Date().toLocaleTimeString("vi-VN", { hour12: false }),
    category, // "SOCKET" | "AI_REST" | "SYSTEM"
    eventName,
    detail: typeof detail === "string" ? detail : JSON.stringify(detail)
  };

  recentLogs.unshift(entry);
  if (recentLogs.length > MAX_LOGS) {
    recentLogs.pop();
  }

  if (monitorNamespace) {
    monitorNamespace.emit("monitor_log", entry);
  }
}

export function getRecentLogs(limit = 50) {
  return recentLogs.slice(0, limit);
}

export function broadcastMonitorState() {
  if (!monitorNamespace) return;
  monitorNamespace.emit("monitor_state", {
    rooms: roomSnapshotProvider(),
    connectedClients: clientCountProvider(),
    geminiConfigured: Boolean(process.env.GEMINI_API_KEY && process.env.GEMINI_API_KEY.trim())
  });
}
