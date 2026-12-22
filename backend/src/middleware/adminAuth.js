import crypto from "node:crypto";

const TOKEN_TTL_MS = 1000 * 60 * 60 * 12; // 12 giờ
const revokedTokens = new Set();
const runtimeFallbackSecret = crypto.randomBytes(32).toString("hex");

function getAdminCredentials() {
  const username = (process.env.ADMIN_USERNAME || "admin").trim();
  const configuredPassword = (process.env.ADMIN_PASSWORD || "").trim();
  const usingDefaultPassword = configuredPassword.length === 0;
  const password = usingDefaultPassword ? "QuizArena@2026" : configuredPassword;
  return { username, password, usingDefaultPassword };
}

function getSigningSecret() {
  const envSecret = (process.env.ADMIN_SESSION_SECRET || "").trim();
  if (envSecret) return envSecret;
  const { password } = getAdminCredentials();
  return crypto
    .createHash("sha256")
    .update(`quizarena-admin::${password}::${runtimeFallbackSecret}`)
    .digest("hex");
}

function safeEqual(a, b) {
  const bufA = Buffer.from(String(a || ""), "utf8");
  const bufB = Buffer.from(String(b || ""), "utf8");
  if (bufA.length !== bufB.length) return false;
  return crypto.timingSafeEqual(bufA, bufB);
}

export function verifyAdminLogin(username, password) {
  const expected = getAdminCredentials();
  const ok = safeEqual(String(username || "").trim(), expected.username) && safeEqual(String(password || ""), expected.password);
  return {
    ok,
    username: expected.username,
    usingDefaultPassword: expected.usingDefaultPassword
  };
}

export function createAdminToken(username) {
  const now = Date.now();
  const payload = {
    sub: username,
    role: "admin",
    iat: now,
    exp: now + TOKEN_TTL_MS,
    jti: crypto.randomBytes(8).toString("hex")
  };
  const encodedPayload = Buffer.from(JSON.stringify(payload), "utf8").toString("base64url");
  const signature = crypto
    .createHmac("sha256", getSigningSecret())
    .update(encodedPayload)
    .digest("base64url");
  return {
    token: `${encodedPayload}.${signature}`,
    expiresAt: payload.exp
  };
}

export function verifyAdminToken(token) {
  if (!token || typeof token !== "string") return null;
  if (revokedTokens.has(token)) return null;

  const parts = token.split(".");
  if (parts.length !== 2) return null;
  const [encodedPayload, receivedSig] = parts;

  const expectedSig = crypto
    .createHmac("sha256", getSigningSecret())
    .update(encodedPayload)
    .digest("base64url");
  if (!safeEqual(receivedSig, expectedSig)) return null;

  try {
    const payload = JSON.parse(Buffer.from(encodedPayload, "base64url").toString("utf8"));
    if (!payload || payload.role !== "admin" || typeof payload.exp !== "number") return null;
    if (Date.now() > payload.exp) return null;
    return payload;
  } catch {
    return null;
  }
}

export function revokeAdminToken(token) {
  if (token) {
    revokedTokens.add(token);
    if (revokedTokens.size > 500) {
      const first = revokedTokens.values().next().value;
      revokedTokens.delete(first);
    }
  }
}

export function extractBearerToken(req) {
  const header = req.headers.authorization || "";
  if (header.startsWith("Bearer ")) {
    return header.slice(7).trim();
  }
  if (typeof req.query?.token === "string" && req.query.token.trim()) {
    return req.query.token.trim();
  }
  return "";
}

export function requireAdminAuth(req, res, next) {
  const token = extractBearerToken(req);
  const session = verifyAdminToken(token);
  if (!session) {
    return res.status(401).json({
      success: false,
      message: "Phiên quản trị không hợp lệ hoặc đã hết hạn. Vui lòng đăng nhập lại."
    });
  }
  req.adminUser = {
    username: session.sub,
    token,
    expiresAt: session.exp,
    usingDefaultPassword: getAdminCredentials().usingDefaultPassword
  };
  return next();
}
