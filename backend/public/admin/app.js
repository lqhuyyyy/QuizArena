(() => {
  const STORAGE_TOKEN_KEY = "quizarena_admin_token";
  const STORAGE_THEME_KEY = "quizarena_admin_theme";

  const state = {
    token: localStorage.getItem(STORAGE_TOKEN_KEY) || "",
    activeTab: "overview",
    adminUsername: "admin",
    usingDefaultPassword: false,
    modeInfo: { firebaseAdminConfigured: false, mode: "DEMO_PREVIEW" },
    users: [],
    quizzes: [],
    attempts: [],
    rooms: [],
    liveLogs: [],
    connectedClients: 0,
    auditLogs: [],
    attemptModeFilter: "ALL",
    charts: { trend: null, mode: null },
    monitorSocket: null
  };

  const TAB_META = {
    overview: ["Tổng quan hệ thống", "Thống kê KPI, biểu đồ lượt thi & bảng xếp hạng XP"],
    users: ["Quản lý tài khoản", "Tra cứu, khóa/mở khóa, đặt lại mật khẩu và xóa đồng bộ Firebase Auth + Firestore"],
    quizzes: ["Ngân hàng bộ đề", "Duyệt công khai/riêng tư, biên tập câu hỏi và tạo bộ đề mới"],
    attempts: ["Lịch sử làm bài", "Theo dõi kết quả Đấu trường PIN, Solo, Offline & nhận xét AI"],
    rooms: ["Đấu trường Live (PIN 6 số)", "Giám sát phòng đang chạy theo thời gian thực và đóng phòng cưỡng bức"],
    audit: ["Nhật ký & Kết nối Firebase", "Theo dõi Audit Log quản trị và cấu hình Firebase Admin SDK"]
  };

  // =========================================================================
  // DOM REFERENCES
  // =========================================================================
  const $ = (id) => document.getElementById(id);
  const loginGate = $("loginGate");
  const adminShell = $("adminShell");
  const loginForm = $("adminLoginForm");
  const loginErrorBox = $("loginErrorBox");
  const sidebarNav = $("sidebarNav");
  const navScrim = $("navScrim");
  const btnOpenSidebar = $("btnOpenSidebar");
  const inspectorDrawer = $("inspectorDrawer");
  const inspectorScrim = $("inspectorScrim");
  const inspectorBody = $("inspectorBody");
  const confirmDialog = $("confirmDialog");

  // =========================================================================
  // THEME INIT
  // =========================================================================
  function applyTheme(theme) {
    document.documentElement.setAttribute("data-theme", theme);
    localStorage.setItem(STORAGE_THEME_KEY, theme);
    const btn = $("btnToggleTheme");
    if (btn) btn.textContent = theme === "dark" ? "☀️ Giao diện sáng" : "🌙 Giao diện tối";
  }
  applyTheme(localStorage.getItem(STORAGE_THEME_KEY) || "light");

  // =========================================================================
  // HELPERS
  // =========================================================================
  function escapeHtml(str) {
    return String(str ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function formatNumber(n) {
    return new Intl.NumberFormat("en-US").format(Number(n) || 0);
  }

  function formatDateTime(ts) {
    if (!ts) return "—";
    const d = new Date(Number(ts));
    if (Number.isNaN(d.getTime())) return "—";
    return d.toLocaleString("vi-VN", { hour12: false });
  }

  function showToast(message, type = "success") {
    const viewport = $("toastViewport");
    const el = document.createElement("div");
    el.className = `toast ${type}`;
    el.innerHTML = `<span>${escapeHtml(message)}</span>`;
    viewport.appendChild(el);

    let timer = setTimeout(dismiss, 3600);
    function dismiss() {
      el.remove();
    }
    el.addEventListener("mouseenter", () => clearTimeout(timer));
    el.addEventListener("mouseleave", () => {
      timer = setTimeout(dismiss, 1800);
    });
  }

  async function apiFetch(url, options = {}) {
    const headers = {
      ...(options.body ? { "Content-Type": "application/json" } : {}),
      ...(state.token ? { Authorization: `Bearer ${state.token}` } : {}),
      ...(options.headers || {})
    };
    const res = await fetch(url, { ...options, headers });
    const json = await res.json().catch(() => ({}));
    if (res.status === 401) {
      handleSessionExpired();
      throw new Error(json.message || "Phiên đăng nhập đã hết hạn.");
    }
    if (!res.ok || json.success === false) {
      throw new Error(json.message || `Lỗi máy chủ (${res.status})`);
    }
    return json.data;
  }

  function triggerExport(collection, format = "csv") {
    const url = `/api/admin/export/${encodeURIComponent(collection)}?format=${encodeURIComponent(format)}&token=${encodeURIComponent(state.token)}`;
    window.open(url, "_blank", "noopener");
    showToast(`Đang tải file quizarena_${collection}.${format}...`);
  }

  // =========================================================================
  // NATIVE <dialog> CONFIRMATION
  // =========================================================================
  function openConfirm({ title, message, okLabel = "Xác nhận xóa", showExtraToggle = false, extraLabel = "" }) {
    return new Promise((resolve) => {
      $("confirmDialogTitle").textContent = title;
      $("confirmDialogMessage").textContent = message;
      $("btnConfirmOk").textContent = okLabel;
      const extraWrap = $("confirmExtraToggleWrap");
      const extraCb = $("confirmExtraCheckbox");
      if (showExtraToggle) {
        extraWrap.classList.remove("hidden");
        $("confirmExtraLabel").textContent = extraLabel;
        extraCb.checked = true;
      } else {
        extraWrap.classList.add("hidden");
      }

      const onCancel = () => cleanup({ confirmed: false, extraChecked: false });
      const onOk = () => cleanup({ confirmed: true, extraChecked: extraCb.checked });
      const onDialogClose = () => cleanup({ confirmed: false, extraChecked: false });

      function cleanup(result) {
        $("btnConfirmCancel").removeEventListener("click", onCancel);
        $("btnConfirmOk").removeEventListener("click", onOk);
        confirmDialog.removeEventListener("cancel", onDialogClose);
        if (confirmDialog.open) confirmDialog.close();
        resolve(result);
      }

      $("btnConfirmCancel").addEventListener("click", onCancel);
      $("btnConfirmOk").addEventListener("click", onOk);
      confirmDialog.addEventListener("cancel", onDialogClose);
      confirmDialog.showModal();
    });
  }

  // =========================================================================
  // RIGHT INSPECTOR DRAWER & MOBILE NAV DRAWER
  // =========================================================================
  function openInspector(eyebrow, title, htmlContent) {
    $("inspectorEyebrow").textContent = eyebrow;
    $("inspectorTitle").textContent = title;
    inspectorBody.innerHTML = htmlContent;
    inspectorScrim.classList.remove("hidden");
    inspectorDrawer.classList.add("open");
    inspectorDrawer.setAttribute("aria-hidden", "false");
  }

  function closeInspector() {
    inspectorDrawer.classList.remove("open");
    inspectorDrawer.setAttribute("aria-hidden", "true");
    inspectorScrim.classList.add("hidden");
  }

  function setSidebarOpen(open) {
    sidebarNav.classList.toggle("open", open);
    navScrim.classList.toggle("hidden", !open);
    btnOpenSidebar.setAttribute("aria-expanded", String(open));
    document.body.style.overflow = open ? "hidden" : "";
  }

  // =========================================================================
  // AUTH & SESSION
  // =========================================================================
  function showLoginScreen() {
    adminShell.classList.add("hidden");
    loginGate.classList.remove("hidden");
    if (state.monitorSocket) {
      state.monitorSocket.disconnect();
      state.monitorSocket = null;
    }
  }

  function showAdminShell() {
    loginGate.classList.add("hidden");
    adminShell.classList.remove("hidden");
    $("adminDisplayName").textContent = state.adminUsername;
    $("adminAvatarInitial").textContent = (state.adminUsername[0] || "A").toUpperCase();
    renderModeIndicators();
    connectLiveMonitorSocket();
    switchTab(state.activeTab || "overview");
  }

  function handleSessionExpired() {
    state.token = "";
    localStorage.removeItem(STORAGE_TOKEN_KEY);
    showLoginScreen();
  }

  function renderModeIndicators() {
    const isLive = Boolean(state.modeInfo?.firebaseAdminConfigured);
    const topBadge = $("topModeBadge");
    const sidePill = $("sidebarDbPill");
    const fbPill = $("firebaseStatusPill");
    const banner = $("setupBanner");

    if (isLive) {
      topBadge.className = "pill pill-green";
      topBadge.textContent = `● Live Firebase (${state.modeInfo.projectId || "Connected"})`;
      sidePill.textContent = "Firebase Admin: LIVE";
      if (fbPill) {
        fbPill.className = "pill pill-green";
        fbPill.textContent = `● Đã kết nối (${state.modeInfo.projectId || "Firebase"})`;
      }
    } else {
      topBadge.className = "pill pill-amber";
      topBadge.textContent = "● Chế độ Demo (Chưa nạp Service Account)";
      sidePill.textContent = "Chế độ Demo Preview";
      if (fbPill) {
        fbPill.className = "pill pill-amber";
        fbPill.textContent = "Chưa cấu hình FIREBASE_SERVICE_ACCOUNT_JSON";
      }
    }

    if (!isLive || state.usingDefaultPassword) {
      banner.classList.remove("hidden");
      if (!isLive) {
        $("setupBannerTitle").textContent = "Đang chạy dữ liệu Demo Preview (Phòng đấu Socket.IO vẫn là dữ liệu thật)";
        $("setupBannerDesc").textContent = state.modeInfo?.initError
          ? `Lỗi khởi tạo Firebase Admin: ${state.modeInfo.initError}`
          : "Để quản lý toàn bộ tài khoản & database thật trên Cloud Firestore, hãy thêm biến FIREBASE_SERVICE_ACCOUNT_JSON trên Render.";
      } else {
        $("setupBannerTitle").textContent = "Cảnh báo bảo mật: đang dùng mật khẩu Admin mặc định";
        $("setupBannerDesc").textContent = "Hãy đặt biến môi trường ADMIN_PASSWORD trên Render Dashboard để bảo vệ cổng quản trị.";
      }
    } else {
      banner.classList.add("hidden");
    }
  }

  async function bootstrap() {
    if (!state.token) {
      showLoginScreen();
      return;
    }
    try {
      const me = await apiFetch("/api/admin/auth/me");
      state.adminUsername = me.admin?.username || "admin";
      state.usingDefaultPassword = Boolean(me.usingDefaultPassword);
      state.modeInfo = me.modeInfo || state.modeInfo;
      showAdminShell();
    } catch {
      showLoginScreen();
    }
  }

  // =========================================================================
  // TAB ROUTING
  // =========================================================================
  function switchTab(tabName) {
    state.activeTab = tabName;
    document.querySelectorAll(".nav-item[data-tab]").forEach((btn) => {
      const isActive = btn.dataset.tab === tabName;
      btn.classList.toggle("active", isActive);
      btn.setAttribute("aria-selected", String(isActive));
    });
    document.querySelectorAll(".tab-panel").forEach((panel) => {
      panel.classList.toggle("active", panel.id === `panel-${tabName}`);
    });
    const [title, sub] = TAB_META[tabName] || ["Admin Console", ""];
    $("pageTitle").textContent = title;
    $("pageSubtitle").textContent = sub;
    setSidebarOpen(false);
    refreshTab(tabName);
  }

  async function refreshTab(tabName) {
    try {
      if (tabName === "overview") await loadOverview();
      else if (tabName === "users") await loadUsers();
      else if (tabName === "quizzes") await loadQuizzes();
      else if (tabName === "attempts") await loadAttempts();
      else if (tabName === "rooms") await loadRooms();
      else if (tabName === "audit") await loadAuditLogs();
    } catch (err) {
      showToast(err.message, "error");
    }
  }

  // =========================================================================
  // TAB 1: OVERVIEW (BENTO GRID + CHARTS)
  // =========================================================================
  async function loadOverview() {
    const data = await apiFetch("/api/admin/overview");
    state.modeInfo = data.modeInfo || state.modeInfo;
    renderModeIndicators();

    const k = data.kpis;
    $("kpiTotalUsers").textContent = formatNumber(k.totalUsers);
    $("kpiUsersSub").textContent = `${k.activeUsers} hoạt động • ${k.disabledUsers} bị khóa`;
    $("kpiTotalQuizzes").textContent = formatNumber(k.totalQuizzes);
    $("kpiQuizzesSub").textContent = `${k.aiQuizzes} đề Gemini AI • ${k.publicQuizzes} công khai`;
    $("kpiTotalAttempts").textContent = formatNumber(k.totalAttempts);
    $("kpiAttemptsSub").textContent = `Tỉ lệ chính xác TB: ${k.avgAccuracy}%`;
    $("kpiActiveRooms").textContent = formatNumber(k.activeRoomCount);
    $("kpiClientsSub").textContent = `${k.connectedClients} thiết bị đang nối Socket.IO`;

    $("badgeUsersCount").textContent = k.totalUsers;
    $("badgeQuizzesCount").textContent = k.totalQuizzes;
    $("badgeAttemptsCount").textContent = k.totalAttempts;
    $("badgeRoomsCount").textContent = k.activeRoomCount;

    renderCharts(data.charts);
    renderProviderBreakdown(data.charts.providerCounts, k.totalUsers);
    renderOverviewLeaderboard(data.topLeaderboard || []);
    renderOverviewAudit(data.recentAuditLogs || []);
  }

  function renderCharts(charts) {
    if (typeof window.Chart === "undefined") return;
    const isDark = document.documentElement.getAttribute("data-theme") === "dark";
    const gridColor = isDark ? "rgba(255,255,255,0.08)" : "rgba(17,17,17,0.07)";
    const textColor = isDark ? "#b4b4c0" : "#52525b";

    const trendCtx = $("trendChart").getContext("2d");
    if (state.charts.trend) state.charts.trend.destroy();
    state.charts.trend = new Chart(trendCtx, {
      type: "bar",
      data: {
        labels: (charts.dailyTrend || []).map((d) => d.label),
        datasets: [
          {
            label: "Lượt làm bài",
            data: (charts.dailyTrend || []).map((d) => d.count),
            backgroundColor: "#ff4d24",
            borderRadius: 10,
            maxBarThickness: 34
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { display: false } },
        scales: {
          x: { grid: { display: false }, ticks: { color: textColor } },
          y: { beginAtZero: true, ticks: { precision: 0, color: textColor }, grid: { color: gridColor } }
        }
      }
    });

    const mc = charts.modeCounts || { ARENA: 0, SOLO: 0, OFFLINE: 0 };
    const modeCtx = $("modeChart").getContext("2d");
    if (state.charts.mode) state.charts.mode.destroy();
    state.charts.mode = new Chart(modeCtx, {
      type: "doughnut",
      data: {
        labels: ["Đấu trường PIN", "Tự luyện Solo", "Offline SQLite"],
        datasets: [
          {
            data: [mc.ARENA, mc.SOLO, mc.OFFLINE],
            backgroundColor: ["#111111", "#ff4d24", "#16a34a"],
            borderWidth: 0
          }
        ]
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        cutout: "66%",
        plugins: {
          legend: {
            position: "bottom",
            labels: { color: textColor, boxWidth: 10, font: { size: 11 } }
          }
        }
      }
    });
  }

  function renderProviderBreakdown(counts = {}, totalUsers = 0) {
    const items = [
      { label: "Google Sign-In", count: counts.google || 0 },
      { label: "Facebook Login", count: counts.facebook || 0 },
      { label: "Email / Password", count: counts.email || 0 },
      { label: "Số điện thoại", count: counts.phone || 0 }
    ];
    const denom = Math.max(1, totalUsers);
    $("providerBreakdown").innerHTML = items
      .map((item) => {
        const pct = Math.round((100 * item.count) / denom);
        return `
          <div class="breakdown-row">
            <div class="breakdown-meta">
              <span>${escapeHtml(item.label)}</span>
              <span>${item.count} (${pct}%)</span>
            </div>
            <div class="progress-track">
              <div class="progress-fill" style="width:${pct}%"></div>
            </div>
          </div>
        `;
      })
      .join("");
  }

  function renderOverviewLeaderboard(list) {
    if (!list.length) {
      $("overviewLeaderboard").innerHTML = `<div class="empty-cell">Chưa có người chơi nào.</div>`;
      return;
    }
    $("overviewLeaderboard").innerHTML = list
      .map((u) => {
        const rankCls = u.rank === 1 ? "top1" : u.rank === 2 ? "top2" : u.rank === 3 ? "top3" : "";
        return `
          <div class="rank-row">
            <div class="rank-left">
              <span class="rank-num ${rankCls}">${u.rank}</span>
              <div>
                <div class="cell-primary">${escapeHtml(u.displayName)} ${u.disabled ? '<span class="pill pill-danger">Khóa</span>' : ""}</div>
                <div class="cell-sub">${escapeHtml(u.authProvider || "email")}</div>
              </div>
            </div>
            <span class="rank-score">${formatNumber(u.totalScore)} XP</span>
          </div>
        `;
      })
      .join("");
  }

  function renderOverviewAudit(logs) {
    if (!logs.length) {
      $("overviewAuditList").innerHTML = `<div class="empty-cell">Chưa ghi nhận thao tác quản trị nào.</div>`;
      return;
    }
    $("overviewAuditList").innerHTML = logs
      .map(
        (log) => `
        <div class="audit-mini-row">
          <div>
            <div class="cell-primary">${escapeHtml(log.action)} <span class="cell-sub">• ${escapeHtml(log.target)}</span></div>
            <div class="cell-sub">${escapeHtml(log.actor)} — ${formatDateTime(log.timestamp)}</div>
          </div>
        </div>
      `
      )
      .join("");
  }

  // =========================================================================
  // TAB 2: USERS MANAGEMENT
  // =========================================================================
  async function loadUsers() {
    const params = new URLSearchParams({
      search: $("userSearchInput").value.trim(),
      provider: $("userProviderFilter").value,
      status: $("userStatusFilter").value
    });
    const data = await apiFetch(`/api/admin/users?${params}`);
    state.users = data.users || [];
    $("badgeUsersCount").textContent = state.users.length;
    renderUsersTable();
  }

  function providerPill(provider) {
    const p = String(provider || "email").toLowerCase();
    if (p === "google") return `<span class="pill pill-coral">Google</span>`;
    if (p === "facebook") return `<span class="pill pill-dark">Facebook</span>`;
    if (p === "phone") return `<span class="pill pill-green">SĐT</span>`;
    return `<span class="pill pill-neutral">${escapeHtml(p)}</span>`;
  }

  function renderUsersTable() {
    const tbody = $("usersTableBody");
    if (!state.users.length) {
      tbody.innerHTML = `<tr><td colspan="7" class="empty-cell">Không tìm thấy tài khoản nào khớp bộ lọc.</td></tr>`;
      return;
    }
    tbody.innerHTML = state.users
      .map((u) => {
        const initial = escapeHtml((u.displayName || "U").trim()[0]?.toUpperCase() || "U");
        const contact = u.email || u.phoneNumber || "—";
        const statusHtml = u.disabled
          ? `<span class="pill pill-danger">Đã khóa</span>`
          : `<span class="pill pill-green">Hoạt động</span>`;
        return `
          <tr>
            <td>
              <div class="user-cell">
                <span class="user-avatar-sm">${initial}</span>
                <div>
                  <div class="cell-primary">${escapeHtml(u.displayName)}</div>
                  <div class="cell-sub">${escapeHtml(u.uid)}</div>
                </div>
              </div>
            </td>
            <td>
              <div>${escapeHtml(contact)}</div>
              ${u.email && u.phoneNumber ? `<div class="cell-sub">${escapeHtml(u.phoneNumber)}</div>` : ""}
            </td>
            <td>${providerPill(u.authProvider)}</td>
            <td class="num"><strong>${formatNumber(u.totalScore)}</strong></td>
            <td class="num">${formatNumber(u.attemptCount || 0)}</td>
            <td>${statusHtml}</td>
            <td class="actions-col">
              <div class="row-actions">
                <button class="btn btn-outline btn-xs" data-action="edit-user" data-uid="${escapeHtml(u.uid)}">Sửa</button>
                <button class="btn ${u.disabled ? "btn-jet" : "btn-ghost"} btn-xs" data-action="toggle-user" data-uid="${escapeHtml(u.uid)}">
                  ${u.disabled ? "Mở khóa" : "Khóa"}
                </button>
                <button class="btn btn-danger-soft btn-xs" data-action="delete-user" data-uid="${escapeHtml(u.uid)}">Xóa</button>
              </div>
            </td>
          </tr>
        `;
      })
      .join("");
  }

  function openUserInspector(uid) {
    const user = state.users.find((u) => u.uid === uid);
    if (!user) return;
    openInspector(
      "TÀI KHOẢN NGƯỜI DÙNG",
      user.displayName,
      `
      <form id="formEditUser" class="inspector-section">
        <h4>Thông tin hồ sơ &amp; điểm XP</h4>
        <div class="field">
          <label>UID Firebase</label>
          <input type="text" value="${escapeHtml(user.uid)}" disabled />
        </div>
        <div class="field">
          <label for="editUserName">Tên hiển thị</label>
          <input id="editUserName" type="text" value="${escapeHtml(user.displayName)}" required />
        </div>
        <div class="field">
          <label for="editUserPhone">Số điện thoại</label>
          <input id="editUserPhone" type="text" value="${escapeHtml(user.phoneNumber || "")}" placeholder="09xxxxxxxx" />
        </div>
        <div class="field">
          <label for="editUserXp">Tổng điểm XP</label>
          <input id="editUserXp" type="number" min="0" value="${Number(user.totalScore) || 0}" required />
        </div>
        <label class="switch-row">
          <span><strong>Khóa tài khoản (Disable Auth)</strong></span>
          <input id="editUserDisabled" type="checkbox" ${user.disabled ? "checked" : ""} />
        </label>
        <button type="submit" class="btn btn-coral btn-full">Lưu thay đổi tài khoản</button>
      </form>

      <form id="formResetPass" class="inspector-section">
        <h4>Đặt lại mật khẩu nhanh</h4>
        <div class="field">
          <label for="resetNewPass">Mật khẩu mới (để trống nếu muốn tạo link email reset)</label>
          <input id="resetNewPass" type="password" placeholder="Tối thiểu 6 ký tự..." />
        </div>
        <button type="submit" class="btn btn-outline btn-full">🔑 Cập nhật / Tạo link đặt lại mật khẩu</button>
        <div id="resetPassResult" class="cell-sub"></div>
      </form>

      <div class="inspector-section">
        <h4>Vùng nguy hiểm</h4>
        <p class="tile-desc">Xóa đồng bộ tài khoản khỏi Firebase Authentication, hồ sơ Firestore và bộ đề đã lưu.</p>
        <button id="btnInspectorDeleteUser" type="button" class="btn btn-danger btn-full">Xóa vĩnh viễn tài khoản này</button>
      </div>
      `
    );

    $("formEditUser").addEventListener("submit", async (e) => {
      e.preventDefault();
      try {
        await apiFetch(`/api/admin/users/${encodeURIComponent(uid)}`, {
          method: "PATCH",
          body: JSON.stringify({
            displayName: $("editUserName").value.trim(),
            phoneNumber: $("editUserPhone").value.trim(),
            totalScore: Number($("editUserXp").value),
            disabled: $("editUserDisabled").checked
          })
        });
        showToast("Đã cập nhật tài khoản thành công.");
        closeInspector();
        loadUsers();
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    $("formResetPass").addEventListener("submit", async (e) => {
      e.preventDefault();
      try {
        const res = await apiFetch(`/api/admin/users/${encodeURIComponent(uid)}/reset-password`, {
          method: "POST",
          body: JSON.stringify({ newPassword: $("resetNewPass").value })
        });
        $("resetPassResult").innerHTML = res.resetLink
          ? `Link reset: <a href="${escapeHtml(res.resetLink)}" target="_blank" rel="noopener">${escapeHtml(res.resetLink)}</a>`
          : escapeHtml(res.message);
        showToast(res.message || "Đã xử lý đặt lại mật khẩu.");
      } catch (err) {
        showToast(err.message, "error");
      }
    });

    $("btnInspectorDeleteUser").addEventListener("click", () => confirmDeleteUser(uid));
  }

  async function toggleUserDisabled(uid) {
    const user = state.users.find((u) => u.uid === uid);
    if (!user) return;
    try {
      await apiFetch(`/api/admin/users/${encodeURIComponent(uid)}`, {
        method: "PATCH",
        body: JSON.stringify({ disabled: !user.disabled })
      });
      showToast(user.disabled ? `Đã mở khóa ${user.displayName}.` : `Đã khóa tài khoản ${user.displayName}.`);
      loadUsers();
    } catch (err) {
      showToast(err.message, "error");
    }
  }

  async function confirmDeleteUser(uid) {
    const user = state.users.find((u) => u.uid === uid);
    const { confirmed, extraChecked } = await openConfirm({
      title: "Xóa tài khoản người dùng?",
      message: `Tài khoản "${user?.displayName || uid}" sẽ bị xóa khỏi Firebase Authentication và Firestore.`,
      okLabel: "Xóa vĩnh viễn",
      showExtraToggle: true,
      extraLabel: "Xóa kèm toàn bộ lịch sử làm bài (attempts) của tài khoản này"
    });
    if (!confirmed) return;
    try {
      await apiFetch(`/api/admin/users/${encodeURIComponent(uid)}?deleteAttempts=${extraChecked}`, {
        method: "DELETE"
      });
      showToast("Đã xóa tài khoản đồng bộ thành công.");
      closeInspector();
      loadUsers();
    } catch (err) {
      showToast(err.message, "error");
    }
  }

  // =========================================================================
  // TAB 3: QUIZ SETS MANAGEMENT
  // =========================================================================
  async function loadQuizzes() {
    const params = new URLSearchParams({
      search: $("quizSearchInput").value.trim(),
      difficulty: $("quizDifficultyFilter").value,
      visibility: $("quizVisibilityFilter").value
    });
    const data = await apiFetch(`/api/admin/quizzes?${params}`);
    state.quizzes = data.quizzes || [];
    $("badgeQuizzesCount").textContent = state.quizzes.length;
    renderQuizzesTable();
  }

  function renderQuizzesTable() {
    const tbody = $("quizzesTableBody");
    if (!state.quizzes.length) {
      tbody.innerHTML = `<tr><td colspan="6" class="empty-cell">Không có bộ đề nào khớp bộ lọc.</td></tr>`;
      return;
    }
    tbody.innerHTML = state.quizzes
      .map((q) => {
        const isAi = String(q.generatedBy || "").toLowerCase().includes("gemini");
        const diffPill =
          q.difficulty === "hard"
            ? `<span class="pill pill-danger">Khó</span>`
            : q.difficulty === "easy"
            ? `<span class="pill pill-green">Dễ</span>`
            : `<span class="pill pill-amber">Trung bình</span>`;
        const visPill = q.publicQuiz
          ? `<span class="pill pill-green">Công khai</span>`
          : `<span class="pill pill-neutral">Riêng tư</span>`;
        return `
          <tr>
            <td>
              <div class="cell-primary">${escapeHtml(q.title)}</div>
              <div class="cell-sub">${escapeHtml(q.id)}</div>
            </td>
            <td>
              <div>${escapeHtml(q.creatorName || "Quiz Arena")}</div>
              <div class="cell-sub">${isAi ? "✨ Gemini AI" : escapeHtml(q.generatedBy || "Thủ công")}</div>
            </td>
            <td>${diffPill}</td>
            <td class="num"><strong>${(q.questions || []).length}</strong></td>
            <td>${visPill}</td>
            <td class="actions-col">
              <div class="row-actions">
                <button class="btn btn-outline btn-xs" data-action="edit-quiz" data-id="${escapeHtml(q.id)}">Sửa đề</button>
                <button class="btn btn-ghost btn-xs" data-action="toggle-quiz-vis" data-id="${escapeHtml(q.id)}">${q.publicQuiz ? "Ẩn" : "Công khai"}</button>
                <button class="btn btn-danger-soft btn-xs" data-action="delete-quiz" data-id="${escapeHtml(q.id)}">Xóa</button>
              </div>
            </td>
          </tr>
        `;
      })
      .join("");
  }

  function buildQuestionCardHtml(q, index) {
    const opts = Array.isArray(q.options) ? q.options : ["", "", "", ""];
    return `
      <div class="question-editor-card" data-q-idx="${index}">
        <div class="question-editor-head">
          <span class="pill pill-coral">Câu ${index + 1}</span>
          <button type="button" class="btn btn-ghost btn-xs danger-text" data-remove-q="${index}">✕ Xóa câu</button>
        </div>
        <div class="field">
          <input type="text" class="q-text" placeholder="Nội dung câu hỏi..." value="${escapeHtml(q.questionText || "")}" required />
        </div>
        <div class="options-2col">
          <input type="text" class="q-opt" data-opt="0" placeholder="Đáp án A" value="${escapeHtml(opts[0] || "")}" required />
          <input type="text" class="q-opt" data-opt="1" placeholder="Đáp án B" value="${escapeHtml(opts[1] || "")}" required />
          <input type="text" class="q-opt" data-opt="2" placeholder="Đáp án C" value="${escapeHtml(opts[2] || "")}" />
          <input type="text" class="q-opt" data-opt="3" placeholder="Đáp án D" value="${escapeHtml(opts[3] || "")}" />
        </div>
        <div class="options-2col">
          <div class="field">
            <label>Đáp án đúng</label>
            <select class="q-correct">
              <option value="0" ${Number(q.correctOption) === 0 ? "selected" : ""}>A (0)</option>
              <option value="1" ${Number(q.correctOption) === 1 ? "selected" : ""}>B (1)</option>
              <option value="2" ${Number(q.correctOption) === 2 ? "selected" : ""}>C (2)</option>
              <option value="3" ${Number(q.correctOption) === 3 ? "selected" : ""}>D (3)</option>
            </select>
          </div>
          <div class="field">
            <label>Thời gian (giây)</label>
            <input type="number" class="q-time" min="5" max="120" value="${Number(q.timeLimitSec) || 15}" />
          </div>
        </div>
        <div class="field">
          <input type="text" class="q-explain" placeholder="Giải thích đáp án (tùy chọn)..." value="${escapeHtml(q.explanation || "")}" />
        </div>
      </div>
    `;
  }

  function openQuizInspector(existingQuiz = null) {
    const isNew = !existingQuiz;
    const quiz = existingQuiz || {
      title: "",
      description: "",
      difficulty: "medium",
      publicQuiz: true,
      questions: [{ questionText: "", options: ["", "", "", ""], correctOption: 0, explanation: "", timeLimitSec: 15 }]
    };

    openInspector(
      isNew ? "TẠO BỘ ĐỀ MỚI" : "BIÊN TẬP BỘ ĐỀ",
      isNew ? "Thêm bộ đề vào Firestore" : quiz.title,
      `
      <form id="formQuizEditor" class="inspector-section">
        <h4>Thông tin chung</h4>
        <div class="field">
          <label for="qzTitle">Tiêu đề bộ đề</label>
          <input id="qzTitle" type="text" value="${escapeHtml(quiz.title)}" placeholder="Ví dụ: Lập trình Android NT118..." required />
        </div>
        <div class="field">
          <label for="qzDesc">Mô tả ngắn</label>
          <textarea id="qzDesc" rows="2" placeholder="Mô tả nội dung bộ đề...">${escapeHtml(quiz.description || "")}</textarea>
        </div>
        <div class="options-2col">
          <div class="field">
            <label for="qzDiff">Độ khó</label>
            <select id="qzDiff">
              <option value="easy" ${quiz.difficulty === "easy" ? "selected" : ""}>Dễ</option>
              <option value="medium" ${quiz.difficulty === "medium" ? "selected" : ""}>Trung bình</option>
              <option value="hard" ${quiz.difficulty === "hard" ? "selected" : ""}>Khó</option>
            </select>
          </div>
          <label class="switch-row" style="align-self:end;">
            <span>Công khai</span>
            <input id="qzPublic" type="checkbox" ${quiz.publicQuiz !== false ? "checked" : ""} />
          </label>
        </div>

        <div class="tile-head" style="margin-top:6px;">
          <h4>Danh sách câu hỏi</h4>
          <button id="btnAddQuestionRow" type="button" class="btn btn-outline btn-xs">+ Thêm câu hỏi</button>
        </div>
        <div id="questionsEditorContainer" style="display:flex;flex-direction:column;gap:10px;">
          ${(quiz.questions || []).map((q, idx) => buildQuestionCardHtml(q, idx)).join("")}
        </div>

        <button type="submit" class="btn btn-coral btn-full" style="margin-top:8px;">
          ${isNew ? "☁️ Lưu bộ đề mới lên Firestore" : "Lưu thay đổi bộ đề"}
        </button>
      </form>
      `
    );

    const container = $("questionsEditorContainer");
    const reindex = () => {
      container.querySelectorAll(".question-editor-card").forEach((card, i) => {
        card.dataset.qIdx = String(i);
        const pill = card.querySelector(".pill");
        if (pill) pill.textContent = `Câu ${i + 1}`;
      });
    };

    $("btnAddQuestionRow").addEventListener("click", () => {
      const idx = container.querySelectorAll(".question-editor-card").length;
      container.insertAdjacentHTML(
        "beforeend",
        buildQuestionCardHtml({ questionText: "", options: ["", "", "", ""], correctOption: 0, explanation: "", timeLimitSec: 15 }, idx)
      );
    });

    container.addEventListener("click", (e) => {
      const btn = e.target.closest("[data-remove-q]");
      if (!btn) return;
      if (container.querySelectorAll(".question-editor-card").length <= 1) {
        showToast("Bộ đề cần ít nhất 1 câu hỏi.", "error");
        return;
      }
      btn.closest(".question-editor-card")?.remove();
      reindex();
    });

    $("formQuizEditor").addEventListener("submit", async (e) => {
      e.preventDefault();
      const questions = Array.from(container.querySelectorAll(".question-editor-card")).map((card) => {
        const opts = Array.from(card.querySelectorAll(".q-opt"))
          .map((input) => input.value.trim())
          .filter(Boolean);
        return {
          questionText: card.querySelector(".q-text").value.trim(),
          options: opts,
          correctOption: Number(card.querySelector(".q-correct").value),
          timeLimitSec: Number(card.querySelector(".q-time").value) || 15,
          explanation: card.querySelector(".q-explain").value.trim()
        };
      });

      const payload = {
        title: $("qzTitle").value.trim(),
        description: $("qzDesc").value.trim(),
        difficulty: $("qzDiff").value,
        publicQuiz: $("qzPublic").checked,
        questions
      };

      try {
        if (isNew) {
          await apiFetch("/api/admin/quizzes", { method: "POST", body: JSON.stringify(payload) });
          showToast("Đã tạo bộ đề mới thành công.");
        } else {
          await apiFetch(`/api/admin/quizzes/${encodeURIComponent(quiz.id)}`, {
            method: "PATCH",
            body: JSON.stringify(payload)
          });
          showToast("Đã cập nhật bộ đề thành công.");
        }
        closeInspector();
        loadQuizzes();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
  }

  async function toggleQuizVisibility(id) {
    const q = state.quizzes.find((item) => item.id === id);
    if (!q) return;
    try {
      await apiFetch(`/api/admin/quizzes/${encodeURIComponent(id)}`, {
        method: "PATCH",
        body: JSON.stringify({ publicQuiz: !q.publicQuiz })
      });
      showToast(q.publicQuiz ? "Đã chuyển bộ đề sang Riêng tư." : "Đã công khai bộ đề.");
      loadQuizzes();
    } catch (err) {
      showToast(err.message, "error");
    }
  }

  async function confirmDeleteQuiz(id) {
    const q = state.quizzes.find((item) => item.id === id);
    const { confirmed } = await openConfirm({
      title: "Xóa bộ đề khỏi Firestore?",
      message: `Bộ đề "${q?.title || id}" sẽ bị xóa vĩnh viễn khỏi ngân hàng đề chung.`
    });
    if (!confirmed) return;
    try {
      await apiFetch(`/api/admin/quizzes/${encodeURIComponent(id)}`, { method: "DELETE" });
      showToast("Đã xóa bộ đề.");
      loadQuizzes();
    } catch (err) {
      showToast(err.message, "error");
    }
  }

  // =========================================================================
  // TAB 4: ATTEMPTS
  // =========================================================================
  async function loadAttempts() {
    const params = new URLSearchParams({
      search: $("attemptSearchInput").value.trim(),
      mode: state.attemptModeFilter
    });
    const data = await apiFetch(`/api/admin/attempts?${params}`);
    state.attempts = data.attempts || [];
    $("badgeAttemptsCount").textContent = state.attempts.length;
    renderAttemptsTable();
  }

  function renderAttemptsTable() {
    const tbody = $("attemptsTableBody");
    if (!state.attempts.length) {
      tbody.innerHTML = `<tr><td colspan="7" class="empty-cell">Chưa có lượt làm bài nào khớp bộ lọc.</td></tr>`;
      return;
    }
    tbody.innerHTML = state.attempts
      .map((a) => {
        const total = Math.max(1, Number(a.totalQuestions) || 0);
        const correct = Math.max(0, Number(a.correctCount) || 0);
        const pct = Math.round((100 * correct) / total);
        const mode = String(a.mode || "SOLO").toUpperCase();
        const modePill =
          mode === "ARENA"
            ? `<span class="pill pill-dark">⚔ Đấu trường</span>`
            : mode === "OFFLINE"
            ? `<span class="pill pill-green">Offline</span>`
            : `<span class="pill pill-coral">Solo</span>`;
        return `
          <tr>
            <td>
              <div class="cell-primary">${escapeHtml(a.userName || "Người chơi")}</div>
              <div class="cell-sub">${escapeHtml(a.userUid)}</div>
            </td>
            <td>
              <div class="cell-primary">${escapeHtml(a.quizTitle || "Bài thi")}</div>
              ${a.aiFeedback ? `<div class="cell-sub">${escapeHtml(a.aiFeedback.slice(0, 68))}${a.aiFeedback.length > 68 ? "…" : ""}</div>` : ""}
            </td>
            <td>${modePill}</td>
            <td class="num"><strong style="color:var(--coral)">+${formatNumber(a.score)}</strong></td>
            <td>
              <div><strong>${correct}/${total}</strong> (${pct}%)</div>
              <div class="progress-track" style="margin-top:4px;max-width:110px;">
                <div class="progress-fill" style="width:${pct}%;background:${pct >= 70 ? "#16a34a" : "#ff4d24"};"></div>
              </div>
            </td>
            <td class="cell-sub">${formatDateTime(a.completedAt)}</td>
            <td class="actions-col">
              <button class="btn btn-danger-soft btn-xs" data-action="delete-attempt" data-id="${escapeHtml(a.id)}">Xóa</button>
            </td>
          </tr>
        `;
      })
      .join("");
  }

  async function confirmDeleteAttempt(id) {
    const { confirmed } = await openConfirm({
      title: "Xóa lượt làm bài?",
      message: `Bản ghi kết quả "${id}" sẽ bị xóa khỏi collection attempts.`
    });
    if (!confirmed) return;
    try {
      await apiFetch(`/api/admin/attempts/${encodeURIComponent(id)}`, { method: "DELETE" });
      showToast("Đã xóa bản ghi lượt thi.");
      loadAttempts();
    } catch (err) {
      showToast(err.message, "error");
    }
  }

  // =========================================================================
  // TAB 5: LIVE ROOMS (REAL-TIME SOCKET.IO /monitor)
  // =========================================================================
  function connectLiveMonitorSocket() {
    if (state.monitorSocket || typeof window.io === "undefined") return;
    const sock = window.io("/monitor");
    state.monitorSocket = sock;

    sock.on("connect", () => {
      $("roomsLiveStatus").textContent = "● Socket.IO Monitor Connected";
    });
    sock.on("disconnect", () => {
      $("roomsLiveStatus").textContent = "● Đang kết nối lại...";
    });
    sock.on("monitor_init", (payload) => {
      state.rooms = payload.rooms || [];
      state.connectedClients = payload.connectedClients || 0;
      state.liveLogs = payload.logs || [];
      renderLiveRooms();
      renderLiveLogs();
    });
    sock.on("monitor_state", (payload) => {
      state.rooms = payload.rooms || [];
      state.connectedClients = payload.connectedClients || 0;
      renderLiveRooms();
    });
    sock.on("monitor_log", (entry) => {
      state.liveLogs.unshift(entry);
      if (state.liveLogs.length > 60) state.liveLogs.pop();
      renderLiveLogs();
    });
  }

  async function loadRooms() {
    const data = await apiFetch("/api/admin/rooms");
    state.rooms = data.rooms || [];
    state.connectedClients = data.connectedClients || 0;
    state.liveLogs = data.logs || [];
    renderLiveRooms();
    renderLiveLogs();
  }

  function renderLiveRooms() {
    $("badgeRoomsCount").textContent = state.rooms.length;
    $("roomsClientSummary").textContent = `${state.connectedClients} thiết bị đang nối WebSocket`;
    if (state.activeTab === "overview") {
      $("kpiActiveRooms").textContent = formatNumber(state.rooms.length);
      $("kpiClientsSub").textContent = `${state.connectedClients} thiết bị đang nối Socket.IO`;
    }

    const container = $("liveRoomsList");
    if (!state.rooms.length) {
      container.innerHTML = `<div class="empty-cell">Hiện không có phòng PIN 6 số nào đang mở.</div>`;
      return;
    }
    container.innerHTML = state.rooms
      .map((r) => {
        const players = (r.players || []).map((p) => escapeHtml(p.displayName || "Người chơi")).join(", ");
        return `
          <div class="room-card">
            <div class="room-card-top">
              <span class="pin-code">PIN ${escapeHtml(r.roomPin)}</span>
              <div class="row-actions">
                <span class="pill ${r.status === "IN_PROGRESS" ? "pill-coral" : "pill-dark"}">${escapeHtml(r.status)}</span>
                <button class="btn btn-danger-soft btn-xs" data-action="close-room" data-pin="${escapeHtml(r.roomPin)}">Đóng phòng</button>
              </div>
            </div>
            <div class="cell-primary">${escapeHtml(r.quizTitle)}</div>
            <div class="cell-sub">${r.totalQuestions || 0} câu hỏi • ${(r.players || []).length} người chơi: ${players || "Trống"}</div>
          </div>
        `;
      })
      .join("");
  }

  function renderLiveLogs() {
    const feed = $("liveLogsFeed");
    if (!state.liveLogs.length) {
      feed.innerHTML = `<div class="empty-cell">Chưa có sự kiện nào.</div>`;
      return;
    }
    feed.innerHTML = state.liveLogs
      .map(
        (log) => `
        <div class="log-item ${escapeHtml(log.category)}">
          <span class="cell-sub">[${escapeHtml(log.timestamp)}]</span>
          <strong>[${escapeHtml(log.category)}] ${escapeHtml(log.eventName)}</strong> — ${escapeHtml(log.detail)}
        </div>
      `
      )
      .join("");
  }

  async function confirmForceCloseRoom(pin) {
    const { confirmed } = await openConfirm({
      title: `Đóng phòng PIN ${pin}?`,
      message: "Tất cả người chơi trong phòng sẽ nhận thông báo dừng trận và phòng sẽ bị hủy ngay lập tức.",
      okLabel: "Đóng phòng ngay"
    });
    if (!confirmed) return;
    try {
      await apiFetch(`/api/admin/rooms/${encodeURIComponent(pin)}`, { method: "DELETE" });
      showToast(`Đã đóng phòng PIN ${pin}.`);
      loadRooms();
    } catch (err) {
      showToast(err.message, "error");
    }
  }

  // =========================================================================
  // TAB 6: AUDIT LOGS
  // =========================================================================
  async function loadAuditLogs() {
    const data = await apiFetch("/api/admin/audit-logs");
    state.auditLogs = data.logs || [];
    const tbody = $("auditTableBody");
    if (!state.auditLogs.length) {
      tbody.innerHTML = `<tr><td colspan="5" class="empty-cell">Chưa có nhật ký thao tác nào.</td></tr>`;
      return;
    }
    tbody.innerHTML = state.auditLogs
      .map(
        (l) => `
        <tr>
          <td class="cell-sub">${formatDateTime(l.timestamp)}</td>
          <td><strong>${escapeHtml(l.actor)}</strong></td>
          <td><span class="pill pill-neutral">${escapeHtml(l.action)}</span></td>
          <td class="cell-sub">${escapeHtml(l.target || "—")}</td>
          <td>${escapeHtml(l.detail || "")}</td>
        </tr>
      `
      )
      .join("");
  }

  // =========================================================================
  // EVENT LISTENERS
  // =========================================================================
  loginForm.addEventListener("submit", async (e) => {
    e.preventDefault();
    loginErrorBox.classList.add("hidden");
    const btn = $("btnAdminLoginSubmit");
    btn.disabled = true;
    btn.textContent = "Đang xác thực...";

    try {
      const data = await apiFetch("/api/admin/auth/login", {
        method: "POST",
        body: JSON.stringify({
          username: $("loginUsername").value.trim(),
          password: $("loginPassword").value
        })
      });
      state.token = data.token;
      state.adminUsername = data.admin?.username || "admin";
      state.usingDefaultPassword = Boolean(data.usingDefaultPassword);
      state.modeInfo = data.modeInfo || state.modeInfo;
      localStorage.setItem(STORAGE_TOKEN_KEY, state.token);
      showToast(`Chào mừng trở lại, ${state.adminUsername}!`);
      showAdminShell();
    } catch (err) {
      loginErrorBox.textContent = err.message;
      loginErrorBox.classList.remove("hidden");
    } finally {
      btn.disabled = false;
      btn.textContent = "Đăng Nhập Cổng Quản Trị";
    }
  });

  $("toggleLoginPass").addEventListener("click", () => {
    const input = $("loginPassword");
    input.type = input.type === "password" ? "text" : "password";
  });

  $("btnAdminLogout").addEventListener("click", async () => {
    try {
      await apiFetch("/api/admin/auth/logout", { method: "POST" });
    } catch {
      // ignore
    }
    handleSessionExpired();
    showToast("Đã đăng xuất khỏi cổng quản trị.");
  });

  $("btnToggleTheme").addEventListener("click", () => {
    const current = document.documentElement.getAttribute("data-theme") || "light";
    applyTheme(current === "dark" ? "light" : "dark");
    if (state.activeTab === "overview") loadOverview();
  });

  $("btnRefreshCurrent").addEventListener("click", () => {
    refreshTab(state.activeTab);
    showToast("Đã làm mới dữ liệu.");
  });

  $("btnOpenSetupGuide").addEventListener("click", () => switchTab("audit"));

  document.querySelectorAll(".nav-item[data-tab]").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });

  document.querySelectorAll("[data-jump-tab]").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.jumpTab));
  });

  btnOpenSidebar.addEventListener("click", () => setSidebarOpen(true));
  $("btnCloseSidebar").addEventListener("click", () => setSidebarOpen(false));
  navScrim.addEventListener("click", () => setSidebarOpen(false));

  $("btnCloseInspector").addEventListener("click", closeInspector);
  inspectorScrim.addEventListener("click", closeInspector);
  document.addEventListener("keydown", (e) => {
    if (e.key === "Escape") {
      if (inspectorDrawer.classList.contains("open")) closeInspector();
      if (sidebarNav.classList.contains("open")) setSidebarOpen(false);
    }
  });

  // Search & filter listeners (debounced)
  let searchTimer = null;
  const debounce = (fn) => {
    clearTimeout(searchTimer);
    searchTimer = setTimeout(fn, 240);
  };

  $("userSearchInput").addEventListener("input", () => debounce(loadUsers));
  $("userProviderFilter").addEventListener("change", loadUsers);
  $("userStatusFilter").addEventListener("change", loadUsers);
  $("btnExportUsersCsv").addEventListener("click", () => triggerExport("users", "csv"));
  $("btnExportUsersJson").addEventListener("click", () => triggerExport("users", "json"));

  $("quizSearchInput").addEventListener("input", () => debounce(loadQuizzes));
  $("quizDifficultyFilter").addEventListener("change", loadQuizzes);
  $("quizVisibilityFilter").addEventListener("change", loadQuizzes);
  $("btnExportQuizzesCsv").addEventListener("click", () => triggerExport("quizzes", "csv"));
  $("btnNewQuiz").addEventListener("click", () => openQuizInspector(null));

  $("attemptSearchInput").addEventListener("input", () => debounce(loadAttempts));
  $("btnExportAttemptsCsv").addEventListener("click", () => triggerExport("attempts", "csv"));
  $("attemptModeChips").addEventListener("click", (e) => {
    const chip = e.target.closest(".chip");
    if (!chip) return;
    state.attemptModeFilter = chip.dataset.mode;
    $("attemptModeChips").querySelectorAll(".chip").forEach((c) => {
      const active = c === chip;
      c.classList.toggle("active", active);
      c.setAttribute("aria-pressed", String(active));
    });
    loadAttempts();
  });

  $("btnCreateDemoRoom").addEventListener("click", async () => {
    try {
      const res = await apiFetch("/api/admin/rooms/demo", { method: "POST" });
      showToast(`Đã tạo phòng PIN mẫu: ${res.roomPin}`);
      loadRooms();
    } catch (err) {
      showToast(err.message, "error");
    }
  });

  $("btnClearLiveLogs").addEventListener("click", () => {
    state.liveLogs = [];
    renderLiveLogs();
  });

  // Table & room delegated actions
  $("usersTableBody").addEventListener("click", (e) => {
    const btn = e.target.closest("[data-action]");
    if (!btn) return;
    const { action, uid } = btn.dataset;
    if (action === "edit-user") openUserInspector(uid);
    else if (action === "toggle-user") toggleUserDisabled(uid);
    else if (action === "delete-user") confirmDeleteUser(uid);
  });

  $("quizzesTableBody").addEventListener("click", (e) => {
    const btn = e.target.closest("[data-action]");
    if (!btn) return;
    const { action, id } = btn.dataset;
    if (action === "edit-quiz") openQuizInspector(state.quizzes.find((q) => q.id === id));
    else if (action === "toggle-quiz-vis") toggleQuizVisibility(id);
    else if (action === "delete-quiz") confirmDeleteQuiz(id);
  });

  $("attemptsTableBody").addEventListener("click", (e) => {
    const btn = e.target.closest("[data-action]");
    if (!btn) return;
    if (btn.dataset.action === "delete-attempt") confirmDeleteAttempt(btn.dataset.id);
  });

  $("liveRoomsList").addEventListener("click", (e) => {
    const btn = e.target.closest("[data-action]");
    if (!btn) return;
    if (btn.dataset.action === "close-room") confirmForceCloseRoom(btn.dataset.pin);
  });

  bootstrap();
})();
