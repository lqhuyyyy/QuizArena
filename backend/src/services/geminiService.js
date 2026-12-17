import { GoogleGenAI } from "@google/genai";

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Dịch vụ Gemini AI đọc PDF & Chấm bài
 * Nhánh làm việc: feat/member1-ai-quiz-offline
 * - Sử dụng SDK chính thức @google/genai (Interactions API + Structured Output JSON)
 * - Tự động dự phòng model: gemini-4-hydrogen -> gemini-3.5-flash-lite -> Dev Fallback
 * ============================================================================
 */

const AI_REQUEST_TIMEOUT_MS = 22000;
const AI_FEEDBACK_TIMEOUT_MS = 16000;

const QUIZ_RESPONSE_SCHEMA = {
  type: "object",
  properties: {
    title: { type: "string" },
    description: { type: "string" },
    questions: {
      type: "array",
      items: {
        type: "object",
        properties: {
          questionText: { type: "string" },
          options: {
            type: "array",
            items: { type: "string" },
            minItems: 4,
            maxItems: 4
          },
          correctOption: { type: "integer", minimum: 0, maximum: 3 },
          explanation: { type: "string" }
        },
        required: ["questionText", "options", "correctOption", "explanation"]
      }
    }
  },
  required: ["title", "description", "questions"]
};

export function isGeminiConfigured() {
  return Boolean(process.env.GEMINI_API_KEY && process.env.GEMINI_API_KEY.trim());
}

function getCandidateModels() {
  const primary = (process.env.GEMINI_MODEL || "gemini-4-hydrogen").trim();
  const secondary = (process.env.GEMINI_FALLBACK_MODEL || "gemini-3.5-flash-lite").trim();
  return Array.from(new Set([primary, secondary].filter(Boolean)));
}

function getDefaultTimeLimitSec(difficulty) {
  if (difficulty === "easy") return 15;
  if (difficulty === "hard") return 25;
  return 20;
}

function normalizeDifficulty(difficulty) {
  const value = String(difficulty || "medium").trim().toLowerCase();
  if (value === "easy" || value === "hard") return value;
  return "medium";
}

async function createInteractionWithTimeout(ai, params, ms, label) {
  let timerId;
  const timeoutPromise = new Promise((_, reject) => {
    timerId = setTimeout(() => {
      reject(new Error(`${label} quá thời gian chờ (${ms}ms)`));
    }, ms + 1500);
  });
  try {
    return await Promise.race([
      ai.interactions.create(params, {
        timeout_ms: ms,
        retries: { strategy: "none" }
      }),
      timeoutPromise
    ]);
  } finally {
    clearTimeout(timerId);
  }
}

function normalizeQuizPayload(parsed, difficulty, fallbackMeta) {
  const defaultTime = getDefaultTimeLimitSec(difficulty);
  const rawQuestions = Array.isArray(parsed?.questions) ? parsed.questions : [];
  const validQuestions = [];

  for (const item of rawQuestions) {
    const questionText = String(item?.questionText || "").trim();
    const rawOptions = Array.isArray(item?.options)
      ? item.options.map((opt) => String(opt || "").trim()).filter(Boolean)
      : [];
    if (!questionText || rawOptions.length < 4) continue;

    const options = rawOptions.slice(0, 4);
    const correctIdx = Number(item?.correctOption);
    const safeCorrect = Number.isInteger(correctIdx) && correctIdx >= 0 && correctIdx <= 3 ? correctIdx : 0;
    const explanation = String(item?.explanation || "").trim()
      || `Đáp án đúng là ${String.fromCharCode(65 + safeCorrect)}. ${options[safeCorrect]}`;

    validQuestions.push({
      questionText,
      options,
      correctOption: safeCorrect,
      explanation,
      timeLimitSec: defaultTime
    });
  }

  if (validQuestions.length === 0) {
    return buildFallbackQuiz(fallbackMeta);
  }

  return {
    title: String(parsed?.title || "Bộ đề QuizArena AI").trim(),
    description: String(parsed?.description || "Bộ câu hỏi trắc nghiệm được sinh tự động bằng Gemini AI.").trim(),
    difficulty,
    questions: validQuestions
  };
}

/**
 * Sinh bộ câu hỏi trắc nghiệm từ file PDF (base64) hoặc đoạn văn bản/chủ đề.
 */
export async function generateQuizFromMaterial({ pdfBase64, rawText, fileName, count = 5, difficulty = "medium" }) {
  const safeCount = Math.min(Math.max(Number(count) || 5, 1), 20);
  const safeDifficulty = normalizeDifficulty(difficulty);
  const fallbackMeta = { rawText, fileName, hasPdf: Boolean(pdfBase64), count: safeCount, difficulty: safeDifficulty };

  if (!isGeminiConfigured()) {
    if (process.env.ALLOW_MOCK_AI_FALLBACK === "false") {
      throw new Error("Chưa cấu hình GEMINI_API_KEY trong file backend/.env");
    }
    return buildFallbackQuiz(fallbackMeta);
  }

  const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY.trim() });
  const difficultyGuide = {
    easy: "mức Dễ (nhận biết khái niệm, định nghĩa cơ bản)",
    medium: "mức Trung bình (thông hiểu, so sánh và áp dụng kiến thức)",
    hard: "mức Khó (phân tích tình huống thực tế, bẫy logic chuyên sâu)"
  }[safeDifficulty];

  const instruction = [
    "Bạn là giảng viên đại học ngành Công nghệ Thông tin biên soạn đề thi trắc nghiệm chất lượng cao.",
    `Hãy tạo đúng ${safeCount} câu hỏi trắc nghiệm bằng tiếng Việt ở ${difficultyGuide}, bám sát tài liệu được cung cấp.`,
    "Mỗi câu hỏi bắt buộc có đúng 4 lựa chọn (options) rõ ràng, không trùng lặp, không ghi tiền tố A./B./C./D. trong từng chuỗi option.",
    "Chỉ có đúng 1 chỉ số đáp án đúng (correctOption từ 0 đến 3) và lời giải thích súc tích 1-2 câu (explanation)."
  ].join(" ");

  const inputParts = [{ type: "text", text: instruction }];
  if (pdfBase64) {
    inputParts.push({
      type: "document",
      data: pdfBase64,
      mime_type: "application/pdf"
    });
  }
  if (rawText && rawText.trim()) {
    inputParts.push({
      type: "text",
      text: `Nội dung / Chủ đề bổ sung:\n${rawText.trim().slice(0, 24000)}`
    });
  }

  let lastError = null;
  for (const modelName of getCandidateModels()) {
    try {
      const interaction = await createInteractionWithTimeout(
        ai,
        {
          model: modelName,
          input: inputParts,
          response_format: {
            type: "text",
            mime_type: "application/json",
            schema: QUIZ_RESPONSE_SCHEMA
          }
        },
        AI_REQUEST_TIMEOUT_MS,
        `Gemini (${modelName})`
      );

      const parsed = JSON.parse(interaction.output_text);
      const normalized = normalizeQuizPayload(parsed, safeDifficulty, fallbackMeta);
      return {
        ...normalized,
        generatedBy: modelName
      };
    } catch (error) {
      lastError = error;
    }
  }

  if (process.env.ALLOW_MOCK_AI_FALLBACK !== "false") {
    const fallback = buildFallbackQuiz(fallbackMeta);
    return {
      ...fallback,
      description: `${fallback.description} (Dự phòng tự động do Gemini tạm bận: ${lastError?.message || "timeout"})`,
      generatedBy: "fallback-auto"
    };
  }
  throw lastError || new Error("Không thể gọi Gemini AI tạo bộ câu hỏi.");
}

/**
 * Phân tích các câu trả lời sai và đưa ra lời khuyên ôn tập cá nhân hóa.
 */
export async function generateStudyFeedback({ quizTitle, correctCount = 0, totalQuestions = 0, wrongQuestions = [] }) {
  const safeCorrect = Math.max(0, Number(correctCount) || 0);
  const safeTotal = Math.max(1, Number(totalQuestions) || 1);
  const ratio = Math.round((100 * safeCorrect) / safeTotal);

  if (!isGeminiConfigured()) {
    return buildFallbackFeedback(quizTitle, safeCorrect, safeTotal, ratio, wrongQuestions);
  }

  const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY.trim() });
  const prompt = [
    `Sinh viên vừa hoàn thành bài trắc nghiệm "${quizTitle || "Ôn tập"}" với kết quả ${safeCorrect}/${safeTotal} câu đúng (${ratio}%).`,
    wrongQuestions.length > 0
      ? `Danh sách các câu làm sai: ${JSON.stringify(wrongQuestions.slice(0, 8))}.`
      : "Sinh viên đã trả lời đúng toàn bộ câu hỏi!",
    "Hãy viết nhận xét ngắn gọn (3-4 câu tiếng Việt, thân thiện, thực tế): chỉ rõ phần kiến thức cần củng cố (nếu có câu sai) và gợi ý bước ôn tập tiếp theo."
  ].join("\n");

  let lastError = null;
  for (const modelName of getCandidateModels()) {
    try {
      const interaction = await createInteractionWithTimeout(
        ai,
        {
          model: modelName,
          input: prompt
        },
        AI_FEEDBACK_TIMEOUT_MS,
        `Gemini Feedback (${modelName})`
      );
      if (interaction.output_text && interaction.output_text.trim()) {
        return {
          feedback: interaction.output_text.trim(),
          generatedBy: modelName
        };
      }
    } catch (error) {
      lastError = error;
    }
  }

  if (process.env.ALLOW_MOCK_AI_FALLBACK !== "false") {
    return buildFallbackFeedback(quizTitle, safeCorrect, safeTotal, ratio, wrongQuestions);
  }
  throw lastError || new Error("Không thể tạo nhận xét AI.");
}

function buildFallbackFeedback(quizTitle, correctCount, totalQuestions, ratio, wrongQuestions) {
  if (!wrongQuestions || wrongQuestions.length === 0) {
    return {
      feedback: `Xuất sắc! Bạn đạt trọn vẹn ${correctCount}/${totalQuestions} câu (${ratio}%) ở đề "${quizTitle || "Ôn tập"}". Hãy mở phòng đấu PIN 6 số để thử thách tốc độ cùng bạn bè ngay!`,
      generatedBy: "mock-fallback"
    };
  }
  const firstWrong = wrongQuestions[0]?.questionText || "các câu chưa chính xác";
  return {
    feedback: `Bạn đạt ${correctCount}/${totalQuestions} câu (${ratio}%) ở đề "${quizTitle || "Ôn tập"}". Cần xem lại kỹ ${wrongQuestions.length} câu trả lời sai — đặc biệt là nội dung liên quan đến "${firstWrong.slice(0, 80)}..." rồi làm lại chế độ Solo để đạt 100% nhé!`,
    generatedBy: "mock-fallback"
  };
}

function buildFallbackQuiz({ rawText, fileName, hasPdf, count, difficulty }) {
  const defaultTime = getDefaultTimeLimitSec(difficulty);
  const topicLabel = fileName
    ? fileName.replace(/\.(pdf|txt)$/i, "")
    : hasPdf
      ? "Tài liệu PDF tải lên"
      : (rawText ? rawText.trim().slice(0, 48) : "Mạng máy tính & Phát triển Di động");

  const sampleBank = [
    {
      questionText: "Trong phát triển ứng dụng Android kết nối Backend cục bộ qua ADB reverse, địa chỉ loopback nào được sử dụng?",
      options: ["http://127.0.0.1:3000", "http://192.0.2.99:80", "ftp://localhost:21", "ws://255.255.255.0"],
      correctOption: 0,
      explanation: "Khi thiết lập adb reverse tcp:3000 tcp:3000, cổng 3000 trên máy ảo ánh xạ thẳng về localhost:3000 của máy chủ."
    },
    {
      questionText: "Giao thức nào phù hợp nhất để đồng bộ bảng xếp hạng và bộ đếm ngược thời gian thực trong phòng thi đấu?",
      options: ["POP3", "WebSocket (Socket.IO)", "SMTP", "FTP"],
      correctOption: 1,
      explanation: "WebSocket duy trì kết nối song công (full-duplex) độ trễ thấp, cho phép Server chủ động đẩy sự kiện tức thời tới mọi người chơi."
    },
    {
      questionText: "Cơ sở dữ liệu cục bộ nào được tích hợp sẵn trong nhân hệ điều hành Android để lưu trữ bộ đề Offline?",
      options: ["Oracle DB", "SQLite", "Microsoft SQL Server", "Cassandra"],
      correctOption: 1,
      explanation: "Android cung cấp sẵn SQLite và lớp SQLiteOpenHelper để quản lý dữ liệu có cấu trúc cục bộ không cần mạng."
    },
    {
      questionText: "Khi sử dụng Gemini API để sinh bộ câu hỏi trắc nghiệm gắn trực tiếp lên RecyclerView, kỹ thuật nào giúp tránh lỗi sai định dạng?",
      options: ["Structured Outputs (JSON Schema)", "Chỉ nối chuỗi ngẫu nhiên", "Tắt kiểm tra cú pháp", "Gửi qua giao thức UDP"],
      correctOption: 0,
      explanation: "Structured Outputs ép mô hình trả về JSON tuân thủ chặt chẽ schema đã khai báo (questionText, options, correctOption, explanation)."
    },
    {
      questionText: "Trong Firebase, dịch vụ nào đảm nhiệm việc xác thực người dùng qua Google Sign-In và Facebook Login?",
      options: ["Firebase Hosting", "Firebase Authentication", "Firebase Crashlytics", "Firebase Test Lab"],
      correctOption: 1,
      explanation: "Firebase Authentication cung cấp cổng xác thực đa phương thức (Email, GoogleAuthProvider, FacebookAuthProvider)."
    }
  ];

  // Keep fallback questions unique. The bundled sample bank is intentionally
  // small, so never repeat the same question to satisfy a larger request.
  const fallbackCount = Math.min(count, sampleBank.length);
  const questions = Array.from({ length: fallbackCount }, (_, idx) => ({
    ...sampleBank[idx % sampleBank.length],
    timeLimitSec: defaultTime
  }));

  return {
    title: `[AI ${difficulty.toUpperCase()}] ${topicLabel}`,
    description: `Bộ đề mẫu dự phòng khi Gemini không khả dụng; hiện có tối đa ${sampleBank.length} câu khác nhau.`,
    difficulty,
    questions,
    generatedBy: "mock-fallback"
  };
}
