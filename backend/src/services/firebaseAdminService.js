import fs from "node:fs";
import path from "node:path";
import crypto from "node:crypto";
import { cert, getApp, getApps, initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { getFirestore } from "firebase-admin/firestore";

const COL_USERS = "users";
const COL_QUIZ_SETS = "quiz_sets";
const COL_ATTEMPTS = "attempts";
const COL_AUDIT_LOGS = "admin_audit_logs";
const SUBCOL_SAVED_QUIZZES = "saved_quizzes";

let initialized = false;
let firebaseReady = false;
let firebaseProjectId = null;
let firebaseInitError = null;
let authClient = null;
let dbClient = null;

const inMemoryAuditLogs = [];
const demoStore = createInitialDemoStore();

function createInitialDemoStore() {
  const now = Date.now();
  return {
    users: new Map([
      [
        "demo_uid_huy",
        {
          uid: "demo_uid_huy",
          displayName: "Lê Quang Huy",
          email: "lqhuy@uit.edu.vn",
          phoneNumber: "0912345678",
          authProvider: "google",
          totalScore: 4850,
          darkMode: false,
          disabled: false,
          createdAt: now - 1000 * 60 * 60 * 24 * 12,
          lastSignInAt: now - 1000 * 60 * 25
        }
      ],
      [
        "demo_uid_hung",
        {
          uid: "demo_uid_hung",
          displayName: "Nguyễn Thái Hùng",
          email: "nthung@uit.edu.vn",
          phoneNumber: "",
          authProvider: "facebook",
          totalScore: 3920,
          darkMode: true,
          disabled: false,
          createdAt: now - 1000 * 60 * 60 * 24 * 10,
          lastSignInAt: now - 1000 * 60 * 90
        }
      ],
      [
        "demo_uid_phone",
        {
          uid: "demo_uid_phone",
          displayName: "Trần Minh Anh",
          email: "",
          phoneNumber: "0987654321",
          authProvider: "phone",
          totalScore: 2150,
          darkMode: false,
          disabled: false,
          createdAt: now - 1000 * 60 * 60 * 24 * 5,
          lastSignInAt: now - 1000 * 60 * 60 * 4
        }
      ],
      [
        "demo_uid_email",
        {
          uid: "demo_uid_email",
          displayName: "Phạm Gia Bảo",
          email: "giabao.sv@gmail.com",
          phoneNumber: "",
          authProvider: "email",
          totalScore: 950,
          darkMode: false,
          disabled: true,
          createdAt: now - 1000 * 60 * 60 * 24 * 3,
          lastSignInAt: now - 1000 * 60 * 60 * 30
        }
      ]
    ]),
    quizzes: new Map([
      [
        "quiz_nt118_core",
        {
          id: "quiz_nt118_core",
          title: "Lập trình Di động Android NT118",
          description: "Tổng hợp kiến thức Activity Lifecycle, Retrofit 2, SQLite & Firebase.",
          difficulty: "medium",
          generatedBy: "gemini-4-hydrogen",
          creatorUid: "demo_uid_huy",
          creatorName: "Lê Quang Huy",
          publicQuiz: true,
          createdAt: now - 1000 * 60 * 60 * 24 * 6,
          questions: [
            {
              questionText: "Phương thức nào luôn được gọi đầu tiên khi Activity được khởi tạo?",
              options: ["onStart()", "onCreate()", "onResume()", "onRestart()"],
              correctOption: 1,
              explanation: "onCreate() là callback đầu tiên để gắn layout và khởi tạo state.",
              timeLimitSec: 15
            },
            {
              questionText: "Thư viện nào thường dùng để gọi REST API trên Android Java?",
              options: ["Retrofit 2", "SQLiteOpenHelper", "SharedPreferences", "Canvas"],
              correctOption: 0,
              explanation: "Retrofit 2 ánh xạ trực tiếp HTTP endpoint sang Java interface.",
              timeLimitSec: 15
            }
          ]
        }
      ],
      [
        "quiz_tcp_ip_ai",
        {
          id: "quiz_tcp_ip_ai",
          title: "Mạng máy tính & Giao thức TCP/IP",
          description: "Đề sinh tự động từ slide bài giảng PDF bằng Gemini AI.",
          difficulty: "hard",
          generatedBy: "gemini-4-hydrogen",
          creatorUid: "demo_uid_hung",
          creatorName: "Nguyễn Thái Hùng",
          publicQuiz: true,
          createdAt: now - 1000 * 60 * 60 * 24 * 2,
          questions: [
            {
              questionText: "Bắt tay 3 bước của TCP gồm chuỗi cờ nào?",
              options: ["SYN -> SYN-ACK -> ACK", "ACK -> FIN -> RST", "GET -> POST -> PUT", "SYN -> FIN -> ACK"],
              correctOption: 0,
              explanation: "TCP thiết lập kết nối tin cậy bằng bắt tay 3 bước SYN, SYN-ACK và ACK.",
              timeLimitSec: 15
            }
          ]
        }
      ]
    ]),
    attempts: new Map([
      [
        "att_demo_1",
        {
          id: "att_demo_1",
          userUid: "demo_uid_huy",
          userName: "Lê Quang Huy",
          quizSetId: "quiz_nt118_core",
          quizTitle: "Lập trình Di động Android NT118",
          mode: "ARENA",
          score: 1850,
          correctCount: 2,
          totalQuestions: 2,
          aiFeedback: "Xếp hạng chung cuộc: #1",
          completedAt: now - 1000 * 60 * 60 * 2
        }
      ],
      [
        "att_demo_2",
        {
          id: "att_demo_2",
          userUid: "demo_uid_hung",
          userName: "Nguyễn Thái Hùng",
          quizSetId: "quiz_tcp_ip_ai",
          quizTitle: "Mạng máy tính & Giao thức TCP/IP",
          mode: "SOLO",
          score: 920,
          correctCount: 1,
          totalQuestions: 1,
          aiFeedback: "Xuất sắc! Bạn đã nắm vững bắt tay 3 bước TCP.",
          completedAt: now - 1000 * 60 * 60 * 26
        }
      ],
      [
        "att_demo_3",
        {
          id: "att_demo_3",
          userUid: "demo_uid_phone",
          userName: "Trần Minh Anh",
          quizSetId: "quiz_nt118_core",
          quizTitle: "Lập trình Di động Android NT118",
          mode: "OFFLINE",
          score: 780,
          correctCount: 1,
          totalQuestions: 2,
          aiFeedback: "Cần ôn lại phần Retrofit 2 và vòng đời Activity.",
          completedAt: now - 1000 * 60 * 60 * 50
        }
      ]
    ])
  };
}

function parseServiceAccountFromEnv() {
  const rawJson = (process.env.FIREBASE_SERVICE_ACCOUNT_JSON || "").trim();
  if (rawJson) {
    try {
      const parsed = JSON.parse(rawJson);
      if (parsed.private_key) {
        parsed.private_key = parsed.private_key.replace(/\\n/g, "\n");
      }
      return parsed;
    } catch (err) {
      throw new Error(`FIREBASE_SERVICE_ACCOUNT_JSON không đúng định dạng JSON: ${err.message}`);
    }
  }

  const rawBase64 = (process.env.FIREBASE_SERVICE_ACCOUNT_BASE64 || "").trim();
  if (rawBase64) {
    try {
      const decoded = Buffer.from(rawBase64, "base64").toString("utf8");
      const parsed = JSON.parse(decoded);
      if (parsed.private_key) {
        parsed.private_key = parsed.private_key.replace(/\\n/g, "\n");
      }
      return parsed;
    } catch (err) {
      throw new Error(`FIREBASE_SERVICE_ACCOUNT_BASE64 giải mã thất bại: ${err.message}`);
    }
  }

  const filePath = (process.env.FIREBASE_SERVICE_ACCOUNT_PATH || process.env.GOOGLE_APPLICATION_CREDENTIALS || "").trim();
  if (filePath) {
    const resolved = path.resolve(filePath);
    if (!fs.existsSync(resolved)) {
      throw new Error(`Không tìm thấy file Service Account tại: ${resolved}`);
    }
    const content = fs.readFileSync(resolved, "utf8");
    return JSON.parse(content);
  }

  return null;
}

export function ensureFirebaseAdminInitialized() {
  if (initialized) return firebaseReady;
  initialized = true;

  try {
    const serviceAccount = parseServiceAccountFromEnv();
    if (!serviceAccount) {
      firebaseReady = false;
      firebaseInitError = null;
      return false;
    }

    const app = getApps().length > 0
      ? getApp()
      : initializeApp({
          credential: cert(serviceAccount)
        });

    authClient = getAuth(app);
    dbClient = getFirestore(app);
    firebaseProjectId = serviceAccount.project_id || app.options?.projectId || null;
    firebaseReady = true;
    firebaseInitError = null;
    return true;
  } catch (err) {
    firebaseReady = false;
    firebaseInitError = err.message;
    console.warn("[FirebaseAdmin] Không thể khởi tạo Firebase Admin SDK:", err.message);
    return false;
  }
}

export function getAdminModeInfo() {
  ensureFirebaseAdminInitialized();
  return {
    firebaseAdminConfigured: firebaseReady,
    mode: firebaseReady ? "LIVE_FIREBASE" : "DEMO_PREVIEW",
    projectId: firebaseProjectId,
    initError: firebaseInitError
  };
}

function isSyntheticPhoneEmail(email) {
  return typeof email === "string" && email.toLowerCase().endsWith("@phone.quizarena.local");
}

function extractPhoneFromSyntheticEmail(email) {
  if (!isSyntheticPhoneEmail(email)) return "";
  return email.split("@")[0].replace(/^u_/, "");
}

function resolveAuthProvider(authUser, firestoreProfile) {
  if (firestoreProfile?.authProvider) return String(firestoreProfile.authProvider);
  if (isSyntheticPhoneEmail(authUser?.email)) return "phone";
  const providers = authUser?.providerData || [];
  for (const p of providers) {
    if (p.providerId === "google.com") return "google";
    if (p.providerId === "facebook.com") return "facebook";
    if (p.providerId === "phone") return "phone";
  }
  return "email";
}

function toTimestampMs(val) {
  if (!val) return 0;
  if (typeof val === "number") return val;
  if (typeof val === "string") {
    const parsed = Date.parse(val);
    return Number.isNaN(parsed) ? 0 : parsed;
  }
  if (typeof val.toMillis === "function") return val.toMillis();
  if (typeof val._seconds === "number") return val._seconds * 1000;
  return 0;
}

async function fetchAllFirebaseAuthUsers() {
  const users = [];
  let pageToken;
  do {
    const result = await authClient.listUsers(1000, pageToken);
    users.push(...result.users);
    pageToken = result.pageToken;
  } while (pageToken && users.length < 5000);
  return users;
}

async function getRawCollections() {
  ensureFirebaseAdminInitialized();
  if (!firebaseReady) {
    return {
      users: Array.from(demoStore.users.values()),
      quizzes: Array.from(demoStore.quizzes.values()),
      attempts: Array.from(demoStore.attempts.values())
    };
  }

  const [authUsers, userSnap, quizSnap, attemptSnap] = await Promise.all([
    fetchAllFirebaseAuthUsers(),
    dbClient.collection(COL_USERS).get(),
    dbClient.collection(COL_QUIZ_SETS).get(),
    dbClient.collection(COL_ATTEMPTS).get()
  ]);

  const firestoreUsers = new Map();
  userSnap.forEach((doc) => {
    firestoreUsers.set(doc.id, { uid: doc.id, ...doc.data() });
  });

  const mergedUsersMap = new Map();
  for (const authUser of authUsers) {
    const profile = firestoreUsers.get(authUser.uid) || {};
    const syntheticPhone = extractPhoneFromSyntheticEmail(authUser.email);
    const cleanEmail = isSyntheticPhoneEmail(authUser.email) ? "" : (authUser.email || profile.email || "");
    const phone = profile.phoneNumber || syntheticPhone || authUser.phoneNumber || "";
    const provider = resolveAuthProvider(authUser, profile);

    mergedUsersMap.set(authUser.uid, {
      uid: authUser.uid,
      displayName: profile.displayName || authUser.displayName || phone || cleanEmail.split("@")[0] || "Người chơi",
      email: cleanEmail,
      phoneNumber: phone,
      avatarUrl: profile.avatarUrl || authUser.photoURL || "",
      authProvider: provider,
      totalScore: Number(profile.totalScore) || 0,
      darkMode: Boolean(profile.darkMode),
      disabled: Boolean(authUser.disabled),
      hasAuthRecord: true,
      hasFirestoreProfile: firestoreUsers.has(authUser.uid),
      createdAt: toTimestampMs(authUser.metadata?.creationTime),
      lastSignInAt: toTimestampMs(authUser.metadata?.lastSignInTime)
    });
  }

  // Gộp thêm các hồ sơ chỉ tồn tại trên Firestore (nếu có)
  for (const [uid, profile] of firestoreUsers.entries()) {
    if (!mergedUsersMap.has(uid)) {
      mergedUsersMap.set(uid, {
        uid,
        displayName: profile.displayName || "Người chơi",
        email: isSyntheticPhoneEmail(profile.email) ? "" : (profile.email || ""),
        phoneNumber: profile.phoneNumber || extractPhoneFromSyntheticEmail(profile.email) || "",
        avatarUrl: profile.avatarUrl || "",
        authProvider: profile.authProvider || "firestore_only",
        totalScore: Number(profile.totalScore) || 0,
        darkMode: Boolean(profile.darkMode),
        disabled: false,
        hasAuthRecord: false,
        hasFirestoreProfile: true,
        createdAt: toTimestampMs(profile.createdAt),
        lastSignInAt: 0
      });
    }
  }

  const quizzes = quizSnap.docs.map((doc) => {
    const data = doc.data() || {};
    return {
      id: doc.id,
      title: data.title || "Bộ đề không tên",
      description: data.description || "",
      difficulty: data.difficulty || "medium",
      generatedBy: data.generatedBy || "manual",
      creatorUid: data.creatorUid || "",
      creatorName: data.creatorName || "Quiz Arena",
      publicQuiz: data.publicQuiz !== false,
      createdAt: toTimestampMs(data.createdAt),
      questions: Array.isArray(data.questions) ? data.questions : []
    };
  });

  const attempts = attemptSnap.docs.map((doc) => {
    const data = doc.data() || {};
    return {
      id: doc.id,
      userUid: data.userUid || "",
      userName: data.userName || "Người chơi",
      quizSetId: data.quizSetId || "",
      quizTitle: data.quizTitle || "Bài thi",
      mode: data.mode || "SOLO",
      score: Number(data.score) || 0,
      correctCount: Number(data.correctCount) || 0,
      totalQuestions: Number(data.totalQuestions) || 0,
      aiFeedback: data.aiFeedback || "",
      completedAt: toTimestampMs(data.completedAt)
    };
  });

  return {
    users: Array.from(mergedUsersMap.values()),
    quizzes,
    attempts
  };
}

export async function listUsers({ search = "", provider = "ALL", status = "ALL" } = {}) {
  const { users, attempts } = await getRawCollections();
  const attemptCounts = new Map();
  for (const att of attempts) {
    if (att.userUid) {
      attemptCounts.set(att.userUid, (attemptCounts.get(att.userUid) || 0) + 1);
    }
  }

  const q = String(search || "").trim().toLowerCase();
  const pFilter = String(provider || "ALL").toLowerCase();
  const sFilter = String(status || "ALL").toLowerCase();

  return users
    .map((u) => ({
      ...u,
      attemptCount: attemptCounts.get(u.uid) || 0
    }))
    .filter((u) => {
      if (pFilter !== "all" && String(u.authProvider || "").toLowerCase() !== pFilter) return false;
      if (sFilter === "active" && u.disabled) return false;
      if (sFilter === "disabled" && !u.disabled) return false;
      if (!q) return true;
      return (
        String(u.displayName || "").toLowerCase().includes(q) ||
        String(u.email || "").toLowerCase().includes(q) ||
        String(u.phoneNumber || "").toLowerCase().includes(q) ||
        String(u.uid || "").toLowerCase().includes(q)
      );
    })
    .sort((a, b) => (b.totalScore || 0) - (a.totalScore || 0) || (b.createdAt || 0) - (a.createdAt || 0));
}

export async function updateUser(uid, updates = {}) {
  ensureFirebaseAdminInitialized();
  const cleanUid = String(uid || "").trim();
  if (!cleanUid) throw new Error("UID không hợp lệ.");

  const profilePatch = {};
  const authPatch = {};

  if (typeof updates.displayName === "string" && updates.displayName.trim()) {
    profilePatch.displayName = updates.displayName.trim();
    authPatch.displayName = updates.displayName.trim();
  }
  if (updates.totalScore !== undefined && updates.totalScore !== null && updates.totalScore !== "") {
    const score = Number(updates.totalScore);
    if (!Number.isFinite(score) || score < 0) {
      throw new Error("Tổng XP phải là số không âm.");
    }
    profilePatch.totalScore = Math.floor(score);
  }
  if (typeof updates.phoneNumber === "string") {
    profilePatch.phoneNumber = updates.phoneNumber.trim();
  }
  if (typeof updates.darkMode === "boolean") {
    profilePatch.darkMode = updates.darkMode;
  }
  if (typeof updates.disabled === "boolean") {
    authPatch.disabled = updates.disabled;
  }

  if (!firebaseReady) {
    const existing = demoStore.users.get(cleanUid);
    if (!existing) throw new Error("Không tìm thấy tài khoản trong chế độ Demo.");
    const next = { ...existing, ...profilePatch };
    if (typeof updates.disabled === "boolean") next.disabled = updates.disabled;
    demoStore.users.set(cleanUid, next);
    return next;
  }

  if (Object.keys(authPatch).length > 0) {
    try {
      await authClient.updateUser(cleanUid, authPatch);
    } catch (err) {
      if (err?.code !== "auth/user-not-found") {
        throw err;
      }
    }
  }

  if (Object.keys(profilePatch).length > 0) {
    await dbClient.collection(COL_USERS).doc(cleanUid).set(
      { uid: cleanUid, ...profilePatch },
      { merge: true }
    );
  }

  const all = await listUsers({ search: cleanUid });
  return all.find((u) => u.uid === cleanUid) || { uid: cleanUid, ...profilePatch, ...authPatch };
}

export async function resetUserPassword(uid, newPassword = "") {
  ensureFirebaseAdminInitialized();
  const cleanUid = String(uid || "").trim();
  if (!cleanUid) throw new Error("UID không hợp lệ.");

  const trimmedPass = String(newPassword || "");
  if (trimmedPass && trimmedPass.length < 6) {
    throw new Error("Mật khẩu mới phải có ít nhất 6 ký tự.");
  }

  if (!firebaseReady) {
    const existing = demoStore.users.get(cleanUid);
    if (!existing) throw new Error("Không tìm thấy tài khoản.");
    return trimmedPass
      ? { mode: "direct_password", message: "Đã đặt mật khẩu mới (Demo Mode)." }
      : {
          mode: "reset_link",
          resetLink: `https://quizarena-demo.local/reset?uid=${encodeURIComponent(cleanUid)}`,
          message: "Đã tạo liên kết đặt lại mật khẩu mẫu (Demo Mode)."
        };
  }

  if (trimmedPass) {
    await authClient.updateUser(cleanUid, { password: trimmedPass });
    return { mode: "direct_password", message: "Đã cập nhật mật khẩu mới trực tiếp trên Firebase Auth." };
  }

  const userRecord = await authClient.getUser(cleanUid);
  if (!userRecord.email || isSyntheticPhoneEmail(userRecord.email)) {
    throw new Error("Tài khoản SĐT hoặc không có email thật không tạo được link email reset — hãy nhập mật khẩu mới trực tiếp.");
  }
  const resetLink = await authClient.generatePasswordResetLink(userRecord.email);
  return { mode: "reset_link", resetLink, message: "Đã tạo liên kết đặt lại mật khẩu Firebase." };
}

async function deleteSubcollectionDocs(collectionRef) {
  const snap = await collectionRef.get();
  if (snap.empty) return 0;
  const batch = dbClient.batch();
  snap.docs.forEach((d) => batch.delete(d.ref));
  await batch.commit();
  return snap.size;
}

export async function deleteUserCascade(uid, { deleteAttempts = true } = {}) {
  ensureFirebaseAdminInitialized();
  const cleanUid = String(uid || "").trim();
  if (!cleanUid) throw new Error("UID không hợp lệ.");

  if (!firebaseReady) {
    const existed = demoStore.users.delete(cleanUid);
    if (!existed) throw new Error("Không tìm thấy tài khoản.");
    let removedAttempts = 0;
    if (deleteAttempts) {
      for (const [id, att] of demoStore.attempts.entries()) {
        if (att.userUid === cleanUid) {
          demoStore.attempts.delete(id);
          removedAttempts++;
        }
      }
    }
    return { uid: cleanUid, deletedAuth: true, deletedProfile: true, deletedSavedQuizzes: 0, deletedAttempts: removedAttempts };
  }

  let deletedAuth = false;
  try {
    await authClient.deleteUser(cleanUid);
    deletedAuth = true;
  } catch (err) {
    if (err?.code !== "auth/user-not-found") {
      throw err;
    }
  }

  const userDocRef = dbClient.collection(COL_USERS).doc(cleanUid);
  const deletedSavedQuizzes = await deleteSubcollectionDocs(userDocRef.collection(SUBCOL_SAVED_QUIZZES));
  await userDocRef.delete();

  let deletedAttempts = 0;
  if (deleteAttempts) {
    const attSnap = await dbClient.collection(COL_ATTEMPTS).where("userUid", "==", cleanUid).get();
    if (!attSnap.empty) {
      const batch = dbClient.batch();
      attSnap.docs.forEach((d) => batch.delete(d.ref));
      await batch.commit();
      deletedAttempts = attSnap.size;
    }
  }

  return { uid: cleanUid, deletedAuth, deletedProfile: true, deletedSavedQuizzes, deletedAttempts };
}

export async function listQuizSets({ search = "", difficulty = "ALL", visibility = "ALL" } = {}) {
  const { quizzes } = await getRawCollections();
  const q = String(search || "").trim().toLowerCase();
  const diff = String(difficulty || "ALL").toLowerCase();
  const vis = String(visibility || "ALL").toLowerCase();

  return quizzes
    .filter((item) => {
      if (diff !== "all" && String(item.difficulty || "").toLowerCase() !== diff) return false;
      if (vis === "public" && !item.publicQuiz) return false;
      if (vis === "private" && item.publicQuiz) return false;
      if (!q) return true;
      return (
        String(item.title || "").toLowerCase().includes(q) ||
        String(item.description || "").toLowerCase().includes(q) ||
        String(item.creatorName || "").toLowerCase().includes(q) ||
        String(item.id || "").toLowerCase().includes(q)
      );
    })
    .sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0));
}

function sanitizeQuestions(questions) {
  if (!Array.isArray(questions) || questions.length === 0) {
    throw new Error("Bộ đề cần ít nhất 1 câu hỏi hợp lệ.");
  }
  return questions.map((q, idx) => {
    const questionText = String(q?.questionText || "").trim();
    const options = Array.isArray(q?.options) ? q.options.map((o) => String(o || "").trim()).filter(Boolean) : [];
    const correctOption = Number(q?.correctOption);
    const timeLimitSec = Math.max(5, Math.min(120, Number(q?.timeLimitSec) || 15));
    if (!questionText || options.length < 2 || !Number.isInteger(correctOption) || correctOption < 0 || correctOption >= options.length) {
      throw new Error(`Câu hỏi số ${idx + 1} chưa hợp lệ (cần nội dung, tối thiểu 2 lựa chọn và chỉ số đáp án đúng).`);
    }
    return {
      questionText,
      options,
      correctOption,
      explanation: String(q?.explanation || "").trim(),
      timeLimitSec
    };
  });
}

export async function createQuizSet(payload = {}, actor = "admin") {
  ensureFirebaseAdminInitialized();
  const title = String(payload.title || "").trim();
  if (!title) throw new Error("Tiêu đề bộ đề không được để trống.");

  const questions = sanitizeQuestions(payload.questions);
  const id = `quiz_${crypto.randomBytes(4).toString("hex")}`;
  const quiz = {
    id,
    title,
    description: String(payload.description || "").trim(),
    difficulty: ["easy", "medium", "hard"].includes(String(payload.difficulty || "").toLowerCase())
      ? String(payload.difficulty).toLowerCase()
      : "medium",
    generatedBy: "admin_portal",
    creatorUid: "admin_portal",
    creatorName: payload.creatorName ? String(payload.creatorName).trim() : `Admin (${actor})`,
    publicQuiz: payload.publicQuiz !== false,
    createdAt: Date.now(),
    questions
  };

  if (!firebaseReady) {
    demoStore.quizzes.set(id, quiz);
    return quiz;
  }

  await dbClient.collection(COL_QUIZ_SETS).doc(id).set(quiz);
  return quiz;
}

export async function updateQuizSet(id, updates = {}) {
  ensureFirebaseAdminInitialized();
  const cleanId = String(id || "").trim();
  if (!cleanId) throw new Error("ID bộ đề không hợp lệ.");

  const patch = {};
  if (typeof updates.title === "string" && updates.title.trim()) patch.title = updates.title.trim();
  if (typeof updates.description === "string") patch.description = updates.description.trim();
  if (typeof updates.difficulty === "string" && ["easy", "medium", "hard"].includes(updates.difficulty.toLowerCase())) {
    patch.difficulty = updates.difficulty.toLowerCase();
  }
  if (typeof updates.publicQuiz === "boolean") patch.publicQuiz = updates.publicQuiz;
  if (Array.isArray(updates.questions)) {
    patch.questions = sanitizeQuestions(updates.questions);
  }

  if (!firebaseReady) {
    const existing = demoStore.quizzes.get(cleanId);
    if (!existing) throw new Error("Không tìm thấy bộ đề.");
    const next = { ...existing, ...patch };
    demoStore.quizzes.set(cleanId, next);
    return next;
  }

  const ref = dbClient.collection(COL_QUIZ_SETS).doc(cleanId);
  const snap = await ref.get();
  if (!snap.exists) throw new Error("Không tìm thấy bộ đề trong Firestore.");
  await ref.set(patch, { merge: true });
  const updated = await ref.get();
  return { id: updated.id, ...updated.data() };
}

export async function deleteQuizSet(id) {
  ensureFirebaseAdminInitialized();
  const cleanId = String(id || "").trim();
  if (!cleanId) throw new Error("ID bộ đề không hợp lệ.");

  if (!firebaseReady) {
    const existed = demoStore.quizzes.delete(cleanId);
    if (!existed) throw new Error("Không tìm thấy bộ đề.");
    return { id: cleanId, deleted: true };
  }

  await dbClient.collection(COL_QUIZ_SETS).doc(cleanId).delete();
  return { id: cleanId, deleted: true };
}

export async function listAttempts({ search = "", mode = "ALL" } = {}) {
  const { attempts } = await getRawCollections();
  const q = String(search || "").trim().toLowerCase();
  const mFilter = String(mode || "ALL").toUpperCase();

  return attempts
    .filter((item) => {
      if (mFilter !== "ALL" && String(item.mode || "SOLO").toUpperCase() !== mFilter) return false;
      if (!q) return true;
      return (
        String(item.userName || "").toLowerCase().includes(q) ||
        String(item.quizTitle || "").toLowerCase().includes(q) ||
        String(item.userUid || "").toLowerCase().includes(q) ||
        String(item.id || "").toLowerCase().includes(q)
      );
    })
    .sort((a, b) => (b.completedAt || 0) - (a.completedAt || 0));
}

export async function deleteAttempt(id) {
  ensureFirebaseAdminInitialized();
  const cleanId = String(id || "").trim();
  if (!cleanId) throw new Error("ID lượt làm bài không hợp lệ.");

  if (!firebaseReady) {
    const existed = demoStore.attempts.delete(cleanId);
    if (!existed) throw new Error("Không tìm thấy lượt làm bài.");
    return { id: cleanId, deleted: true };
  }

  await dbClient.collection(COL_ATTEMPTS).doc(cleanId).delete();
  return { id: cleanId, deleted: true };
}

export async function recordAuditLog({ actor = "admin", action, target = "", detail = "" }) {
  ensureFirebaseAdminInitialized();
  const entry = {
    id: `log_${Date.now()}_${crypto.randomBytes(2).toString("hex")}`,
    timestamp: Date.now(),
    actor,
    action,
    target,
    detail: typeof detail === "string" ? detail : JSON.stringify(detail)
  };
  inMemoryAuditLogs.unshift(entry);
  if (inMemoryAuditLogs.length > 100) inMemoryAuditLogs.pop();

  if (firebaseReady && dbClient) {
    dbClient.collection(COL_AUDIT_LOGS).doc(entry.id).set(entry).catch((err) => {
      console.warn("[FirebaseAdmin] Không ghi được audit log lên Firestore:", err.message);
    });
  }
  return entry;
}

export async function listAuditLogs(limit = 50) {
  ensureFirebaseAdminInitialized();
  if (!firebaseReady) {
    return inMemoryAuditLogs.slice(0, limit);
  }
  try {
    const snap = await dbClient
      .collection(COL_AUDIT_LOGS)
      .orderBy("timestamp", "desc")
      .limit(limit)
      .get();
    if (!snap.empty) {
      return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
    }
  } catch (err) {
    console.warn("[FirebaseAdmin] Lỗi đọc audit logs:", err.message);
  }
  return inMemoryAuditLogs.slice(0, limit);
}

export async function getOverviewStats({ activeRooms = [], connectedClients = 0 } = {}) {
  const { users, quizzes, attempts } = await getRawCollections();

  const disabledUsers = users.filter((u) => u.disabled).length;
  const aiQuizzes = quizzes.filter((q) => String(q.generatedBy || "").toLowerCase().includes("gemini")).length;
  const publicQuizzes = quizzes.filter((q) => q.publicQuiz).length;

  let totalCorrect = 0;
  let totalQuestions = 0;
  const modeCounts = { ARENA: 0, SOLO: 0, OFFLINE: 0 };
  for (const att of attempts) {
    totalCorrect += Math.max(0, Number(att.correctCount) || 0);
    totalQuestions += Math.max(0, Number(att.totalQuestions) || 0);
    const m = String(att.mode || "SOLO").toUpperCase();
    if (m === "ARENA") modeCounts.ARENA++;
    else if (m === "OFFLINE") modeCounts.OFFLINE++;
    else modeCounts.SOLO++;
  }
  const avgAccuracy = totalQuestions > 0 ? Math.round((100 * totalCorrect) / totalQuestions) : 0;

  const providerCounts = { google: 0, facebook: 0, email: 0, phone: 0, other: 0 };
  for (const u of users) {
    const p = String(u.authProvider || "").toLowerCase();
    if (p === "google") providerCounts.google++;
    else if (p === "facebook") providerCounts.facebook++;
    else if (p === "email") providerCounts.email++;
    else if (p === "phone") providerCounts.phone++;
    else providerCounts.other++;
  }

  // Xu hướng lượt thi 7 ngày gần nhất
  const dailyTrend = [];
  const today = new Date();
  today.setHours(0, 0, 0, 0);
  for (let offset = 6; offset >= 0; offset--) {
    const dayStart = today.getTime() - offset * 86400000;
    const dayEnd = dayStart + 86400000;
    const labelDate = new Date(dayStart);
    const label = `${String(labelDate.getDate()).padStart(2, "0")}/${String(labelDate.getMonth() + 1).padStart(2, "0")}`;
    const count = attempts.filter((a) => a.completedAt >= dayStart && a.completedAt < dayEnd).length;
    dailyTrend.push({ label, count });
  }

  const topLeaderboard = [...users]
    .sort((a, b) => (b.totalScore || 0) - (a.totalScore || 0))
    .slice(0, 8)
    .map((u, idx) => ({
      rank: idx + 1,
      uid: u.uid,
      displayName: u.displayName,
      authProvider: u.authProvider,
      totalScore: u.totalScore || 0,
      disabled: Boolean(u.disabled)
    }));

  const auditLogs = await listAuditLogs(8);

  return {
    modeInfo: getAdminModeInfo(),
    kpis: {
      totalUsers: users.length,
      activeUsers: users.length - disabledUsers,
      disabledUsers,
      totalQuizzes: quizzes.length,
      aiQuizzes,
      publicQuizzes,
      totalAttempts: attempts.length,
      avgAccuracy,
      activeRoomCount: activeRooms.length,
      connectedClients
    },
    charts: {
      modeCounts,
      providerCounts,
      dailyTrend
    },
    topLeaderboard,
    recentAuditLogs: auditLogs
  };
}
