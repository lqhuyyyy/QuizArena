import { GoogleGenAI } from "@google/genai";

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Dịch vụ AI đọc PDF, tạo đề đa định dạng
 * & trích xuất bộ Flashcard ôn tập kiến thức
 * - Sử dụng SDK chính thức @google/genai (Interactions API + Structured Output JSON)
 * - Hỗ trợ 3 định dạng câu hỏi thi: MCQ, TRUE_FALSE (Vuốt Đúng/Sai), ORDERING (Sắp xếp kéo thả)
 * - Hỗ trợ tự động tạo kèm hoặc tạo riêng bộ Flashcard ôn tập kiến thức từ PDF/ghi chú
 * ============================================================================
 */

const AI_REQUEST_TIMEOUT_MS = 24000;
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
          questionType: {
            type: "string",
            enum: ["MCQ", "TRUE_FALSE", "ORDERING"]
          },
          questionText: { type: "string" },
          options: {
            type: "array",
            items: { type: "string" },
            minItems: 2,
            maxItems: 7
          },
          correctOption: { type: "integer", minimum: 0, maximum: 3 },
          explanation: { type: "string" }
        },
        required: ["questionType", "questionText", "options", "correctOption", "explanation"]
      }
    },
    studyFlashcards: {
      type: "array",
      items: {
        type: "object",
        properties: {
          front: { type: "string" },
          back: { type: "string" },
          hint: { type: "string" }
        },
        required: ["front", "back", "hint"]
      }
    }
  },
  required: ["title", "description", "questions"]
};

const FLASHCARDS_RESPONSE_SCHEMA = {
  type: "object",
  properties: {
    title: { type: "string" },
    description: { type: "string" },
    flashcards: {
      type: "array",
      items: {
        type: "object",
        properties: {
          front: { type: "string" },
          back: { type: "string" },
          hint: { type: "string" }
        },
        required: ["front", "back", "hint"]
      }
    }
  },
  required: ["title", "description", "flashcards"]
};

export function isGeminiConfigured() {
  return Boolean(process.env.GEMINI_API_KEY && process.env.GEMINI_API_KEY.trim());
}

function getCandidateModels() {
  const primary = (process.env.GEMINI_MODEL || "gemini-4-hydrogen").trim();
  const secondary = (process.env.GEMINI_FALLBACK_MODEL || "gemini-3.5-flash-lite").trim();
  return Array.from(new Set([primary, secondary].filter(Boolean)));
}

function getDefaultTimeLimitSec(difficulty, questionType = "MCQ") {
  const base = difficulty === "easy" ? 15 : difficulty === "hard" ? 25 : 20;
  if (questionType === "ORDERING") return Math.max(base, 25);
  if (questionType === "TRUE_FALSE") return Math.min(base, 15);
  return base;
}

function normalizeDifficulty(difficulty) {
  const value = String(difficulty || "medium").trim().toLowerCase();
  if (value === "easy" || value === "hard") return value;
  return "medium";
}

function normalizeQuestionFormat(format) {
  const value = String(format || "MCQ").trim().toUpperCase();
  if (value === "TRUE_FALSE" || value === "ORDERING" || value === "MIXED") return value;
  return "MCQ";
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

function normalizeFlashcardsList(rawList, fallbackQuestions = []) {
  const cards = [];
  if (Array.isArray(rawList)) {
    for (const item of rawList) {
      const front = String(item?.front || "").trim();
      const back = String(item?.back || "").trim();
      if (!front || !back) continue;
      const hint = String(item?.hint || "").trim()
        || "Ghi nhớ khái niệm trọng tâm này để ôn tập trước khi làm bài.";
      cards.push({ front, back, hint });
    }
  }
  if (cards.length === 0 && Array.isArray(fallbackQuestions) && fallbackQuestions.length > 0) {
    for (const q of fallbackQuestions) {
      if (!q?.questionText) continue;
      let back = "";
      if (q.questionType === "TRUE_FALSE") {
        back = q.correctOption === 0 ? "Nhận định ĐÚNG" : "Nhận định SAI";
      } else if (q.questionType === "ORDERING" && Array.isArray(q.options)) {
        back = q.options.map((s, idx) => `${idx + 1}. ${s}`).join("\n");
      } else if (Array.isArray(q.options)) {
        back = q.options[q.correctOption] || q.options[0] || "";
      }
      if (back) {
        cards.push({
          front: q.questionText,
          back,
          hint: q.explanation || "Kiến thức cốt lõi từ tài liệu."
        });
      }
    }
  }
  return cards.slice(0, 15);
}

function normalizeQuizPayload(parsed, difficulty, questionFormat, includeFlashcards, fallbackMeta) {
  const rawQuestions = Array.isArray(parsed?.questions) ? parsed.questions : [];
  const validQuestions = [];

  for (const item of rawQuestions) {
    const questionText = String(item?.questionText || "").trim();
    const rawOptions = Array.isArray(item?.options)
      ? item.options.map((opt) => String(opt || "").trim()).filter(Boolean)
      : [];
    if (!questionText) continue;

    let qType = String(item?.questionType || questionFormat || "MCQ").trim().toUpperCase();
    if (qType === "MIXED" || !["MCQ", "TRUE_FALSE", "ORDERING"].includes(qType)) {
      qType = rawOptions.length === 2 ? "TRUE_FALSE" : "MCQ";
    }
    if (questionFormat === "TRUE_FALSE") qType = "TRUE_FALSE";
    if (questionFormat === "ORDERING") qType = "ORDERING";
    if (questionFormat === "MCQ") qType = "MCQ";

    if (qType === "TRUE_FALSE") {
      const rawCorrect = Number(item?.correctOption);
      const safeCorrect = rawCorrect === 1 ? 1 : 0;
      const explanation = String(item?.explanation || "").trim()
        || `Nhận định trên là ${safeCorrect === 0 ? "ĐÚNG" : "SAI"}.`;
      validQuestions.push({
        questionType: "TRUE_FALSE",
        questionText,
        options: ["Đúng", "Sai"],
        correctOption: safeCorrect,
        explanation,
        timeLimitSec: getDefaultTimeLimitSec(difficulty, "TRUE_FALSE")
      });
    } else if (qType === "ORDERING") {
      const uniqueSteps = Array.from(new Set(rawOptions)).slice(0, 7);
      if (uniqueSteps.length < 3) continue;
      const explanation = String(item?.explanation || "").trim()
        || `Thứ tự đúng: ${uniqueSteps.join(" → ")}.`;
      validQuestions.push({
        questionType: "ORDERING",
        questionText,
        options: uniqueSteps,
        correctOption: 0,
        explanation,
        timeLimitSec: getDefaultTimeLimitSec(difficulty, "ORDERING")
      });
    } else {
      if (rawOptions.length < 4) continue;
      const options = rawOptions.slice(0, 4);
      const correctIdx = Number(item?.correctOption);
      const safeCorrect = Number.isInteger(correctIdx) && correctIdx >= 0 && correctIdx <= 3 ? correctIdx : 0;
      const explanation = String(item?.explanation || "").trim()
        || `Đáp án đúng là ${String.fromCharCode(65 + safeCorrect)}. ${options[safeCorrect]}`;
      validQuestions.push({
        questionType: "MCQ",
        questionText,
        options,
        correctOption: safeCorrect,
        explanation,
        timeLimitSec: getDefaultTimeLimitSec(difficulty, "MCQ")
      });
    }
  }

  if (validQuestions.length === 0) {
    return buildFallbackQuiz(fallbackMeta);
  }

  const studyFlashcards = includeFlashcards
    ? normalizeFlashcardsList(parsed?.studyFlashcards, validQuestions)
    : [];

  return {
    title: String(parsed?.title || "Bộ đề QuizArena AI").trim(),
    description: String(parsed?.description || "Bộ câu hỏi được biên soạn tự động bằng AI.").trim(),
    difficulty,
    questions: validQuestions,
    studyFlashcards
  };
}

/**
 * Sinh bộ câu hỏi đa định dạng (MCQ / TRUE_FALSE / ORDERING / MIXED) kèm bộ Flashcard ôn tập kiến thức
 * từ file PDF (base64) hoặc đoạn văn bản/chủ đề.
 */
export async function generateQuizFromMaterial({
  pdfBase64,
  rawText,
  fileName,
  count = 5,
  difficulty = "medium",
  questionFormat = "MCQ",
  includeFlashcards = true
}) {
  const safeCount = Math.min(Math.max(Number(count) || 5, 1), 20);
  const safeDifficulty = normalizeDifficulty(difficulty);
  const safeFormat = normalizeQuestionFormat(questionFormat);
  const wantFlashcards = Boolean(includeFlashcards);
  const fallbackMeta = {
    rawText,
    fileName,
    hasPdf: Boolean(pdfBase64),
    count: safeCount,
    difficulty: safeDifficulty,
    questionFormat: safeFormat,
    includeFlashcards: wantFlashcards
  };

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

  const formatGuide = {
    MCQ: "Tất cả câu hỏi đều có questionType = 'MCQ', đúng 4 lựa chọn (options) không trùng lặp, không ghi A./B./C./D., correctOption từ 0 đến 3.",
    TRUE_FALSE: "Tất cả câu hỏi đều có questionType = 'TRUE_FALSE': questionText là một nhận định rõ ràng (cân bằng 50% Đúng, 50% Sai), options bắt buộc là [\"Đúng\", \"Sai\"], correctOption = 0 nếu nhận định ĐÚNG hoặc 1 nếu SAI.",
    ORDERING: "Tất cả câu hỏi đều có questionType = 'ORDERING': questionText yêu cầu sắp xếp quy trình/thứ tự hợp lý theo tài liệu, options chứa 4 đến 6 bước ĐÃ XẾP ĐÚNG THỨ TỰ từ đầu đến cuối, correctOption = 0.",
    MIXED: "Kết hợp đa dạng cả 3 định dạng trong bộ đề: câu MCQ (4 đáp án, correctOption 0..3), câu TRUE_FALSE (nhận định Đúng/Sai với options=[\"Đúng\",\"Sai\"], correctOption 0 hoặc 1), và ít nhất 1-2 câu ORDERING (4-6 bước xếp đúng thứ tự từ đầu đến cuối, correctOption=0)."
  }[safeFormat];

  const flashcardGuide = wantFlashcards
    ? `Đồng thời tạo thêm mảng studyFlashcards gồm ${Math.min(10, Math.max(5, safeCount))} thẻ ghi nhớ kiến thức cốt lõi (front: khái niệm/câu hỏi mở, back: định nghĩa/kiến thức chuẩn, hint: mẹo nhớ hoặc ví dụ ngắn) để người học ôn tập kiến thức trước khi làm bài thi.`
    : "Có thể để mảng studyFlashcards rỗng [].";

  const instruction = [
    "Bạn là giảng viên đại học biên soạn đề thi và tài liệu ôn tập chất lượng cao bằng tiếng Việt.",
    `Hãy tạo đúng ${safeCount} câu hỏi ở ${difficultyGuide}, bám sát nội dung tài liệu được cung cấp.`,
    formatGuide,
    "Mỗi câu hỏi đều có explanation súc tích 1-2 câu giải thích rõ lý do đáp án đúng.",
    flashcardGuide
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
        `AI (${modelName})`
      );

      const parsed = JSON.parse(interaction.output_text);
      const normalized = normalizeQuizPayload(parsed, safeDifficulty, safeFormat, wantFlashcards, fallbackMeta);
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
      description: `${fallback.description} (Dự phòng tự động do AI tạm bận: ${lastError?.message || "timeout"})`,
      generatedBy: "fallback-auto"
    };
  }
  throw lastError || new Error("Không thể gọi AI tạo bộ câu hỏi.");
}

/**
 * Trích xuất trực tiếp bộ Flashcard ôn tập kiến thức (khái niệm -> giải thích & ví dụ) từ PDF / ghi chú.
 */
export async function generateFlashcardsFromMaterial({ pdfBase64, rawText, fileName, count = 8 }) {
  const safeCount = Math.min(Math.max(Number(count) || 8, 3), 15);
  const fallbackMeta = { rawText, fileName, hasPdf: Boolean(pdfBase64), count: safeCount };

  if (!isGeminiConfigured()) {
    if (process.env.ALLOW_MOCK_AI_FALLBACK === "false") {
      throw new Error("Chưa cấu hình GEMINI_API_KEY trong file backend/.env");
    }
    return buildFallbackFlashcards(fallbackMeta);
  }

  const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY.trim() });
  const instruction = [
    "Bạn là trợ giảng đại học giúp sinh viên tóm tắt tài liệu học tập thành bộ Flashcard 2 mặt dễ nhớ bằng tiếng Việt.",
    `Hãy tạo đúng ${safeCount} thẻ Flashcard (flashcards) bao quát toàn bộ kiến thức trọng tâm, định nghĩa, công thức hoặc quy trình trong tài liệu.`,
    "Mỗi thẻ gồm: front (câu hỏi gợi nhớ hoặc tên khái niệm ngắn gọn), back (câu trả lời cốt lõi rõ ràng, súc tích 1-3 câu), hint (mẹo ghi nhớ nhanh hoặc ví dụ thực tế)."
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
      text: `Nội dung tài liệu / chủ đề:\n${rawText.trim().slice(0, 24000)}`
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
            schema: FLASHCARDS_RESPONSE_SCHEMA
          }
        },
        AI_REQUEST_TIMEOUT_MS,
        `AI Flashcards (${modelName})`
      );

      const parsed = JSON.parse(interaction.output_text);
      const cards = normalizeFlashcardsList(parsed?.flashcards, []);
      if (cards.length > 0) {
        return {
          title: String(parsed?.title || "Bộ Flashcard ôn tập kiến thức").trim(),
          description: String(parsed?.description || "Thẻ ghi nhớ trọng tâm được AI tổng hợp từ tài liệu.").trim(),
          flashcards: cards,
          generatedBy: modelName
        };
      }
    } catch (error) {
      lastError = error;
    }
  }

  if (process.env.ALLOW_MOCK_AI_FALLBACK !== "false") {
    return buildFallbackFlashcards(fallbackMeta);
  }
  throw lastError || new Error("Không thể gọi AI tạo bộ Flashcard.");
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
        `AI Feedback (${modelName})`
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
    feedback: `Bạn đạt ${correctCount}/${totalQuestions} câu (${ratio}%) ở đề "${quizTitle || "Ôn tập"}". Cần xem lại kỹ ${wrongQuestions.length} câu trả lời sai — đặc biệt là nội dung liên quan đến "${firstWrong.slice(0, 80)}..." rồi ôn lại bằng Flashcard trước khi làm lại nhé!`,
    generatedBy: "mock-fallback"
  };
}

function buildFallbackFlashcards({ rawText, fileName, hasPdf, count }) {
  const topicLabel = fileName
    ? fileName.replace(/\.(pdf|txt)$/i, "")
    : hasPdf
      ? "Tài liệu PDF tải lên"
      : (rawText ? rawText.trim().slice(0, 48) : "Mạng máy tính & Phát triển Di động");

  const bank = [
    {
      front: "Mô hình OSI gồm mấy tầng và thứ tự từ thấp lên cao?",
      back: "Gồm 7 tầng: 1. Physical → 2. Data Link → 3. Network → 4. Transport → 5. Session → 6. Presentation → 7. Application.",
      hint: "Mẹo nhớ tiếng Anh: Please Do Not Throw Sausage Pizza Away."
    },
    {
      front: "Quy trình bắt tay 3 bước TCP (3-Way Handshake) hoạt động ra sao?",
      back: "Client gửi SYN → Server phản hồi SYN-ACK → Client gửi ACK xác nhận, sau đó hai bên chuyển sang trạng thái ESTABLISHED.",
      hint: "Giúp đồng bộ Sequence Number ở cả hai chiều trước khi truyền dữ liệu tin cậy."
    },
    {
      front: "Vòng đời chuẩn của một Activity trong Android gồm các callback nào?",
      back: "onCreate() → onStart() → onResume() → (đang chạy) → onPause() → onStop() → onDestroy().",
      hint: "Các hàm đi theo 3 cặp đối xứng: Create/Destroy, Start/Stop và Resume/Pause."
    },
    {
      front: "Vì sao WebSocket phù hợp cho phòng thi đấu thời gian thực hơn HTTP Polling?",
      back: "WebSocket duy trì kết nối song công (full-duplex) độ trễ thấp, cho phép máy chủ đẩy sự kiện tức thời tới mọi người chơi.",
      hint: "Không phải gửi lặp lại các HTTP request tốn băng thông và gây trễ."
    },
    {
      front: "Vai trò của SQLite trong ứng dụng Android có chế độ Offline?",
      back: "Lưu trữ dữ liệu có cấu trúc cục bộ ngay trên thiết bị, giúp người dùng xem và làm bài tập ngay cả khi không có mạng Internet.",
      hint: "Kết hợp cùng Cloud Firestore để đồng bộ hai chiều khi có mạng trở lại."
    },
    {
      front: "Structured Outputs (JSON Schema) mang lại lợi ích gì khi gọi AI?",
      back: "Ràng buộc phản hồi của mô hình AI phải khớp chính xác cấu trúc JSON mong muốn, giảm lỗi parse dữ liệu trên ứng dụng di động.",
      hint: "Rất quan trọng khi đổ dữ liệu tự động lên RecyclerView và các câu hỏi đa định dạng."
    }
  ];

  return {
    title: `Flashcard ôn tập: ${topicLabel}`,
    description: "Bộ thẻ ghi nhớ kiến thức cốt lõi trích xuất tự động để học trước khi làm bài.",
    flashcards: bank.slice(0, Math.min(count, bank.length)),
    generatedBy: "mock-fallback"
  };
}

function buildFallbackQuiz({ rawText, fileName, hasPdf, count, difficulty, questionFormat = "MCQ", includeFlashcards = true }) {
  const topicLabel = fileName
    ? fileName.replace(/\.(pdf|txt)$/i, "")
    : hasPdf
      ? "Tài liệu PDF tải lên"
      : (rawText ? rawText.trim().slice(0, 48) : "Mạng máy tính & Phát triển Di động");

  const mcqBank = [
    {
      questionType: "MCQ",
      questionText: "Trong phát triển ứng dụng Android kết nối Backend cục bộ qua ADB reverse, địa chỉ loopback nào được sử dụng?",
      options: ["http://127.0.0.1:3000", "http://192.0.2.99:80", "ftp://localhost:21", "ws://255.255.255.0"],
      correctOption: 0,
      explanation: "Khi thiết lập adb reverse tcp:3000 tcp:3000, cổng 3000 trên máy ảo ánh xạ thẳng về localhost:3000 của máy chủ."
    },
    {
      questionType: "MCQ",
      questionText: "Giao thức nào phù hợp nhất để đồng bộ bảng xếp hạng và bộ đếm ngược thời gian thực trong phòng thi đấu?",
      options: ["POP3", "WebSocket (Socket.IO)", "SMTP", "FTP"],
      correctOption: 1,
      explanation: "WebSocket duy trì kết nối song công độ trễ thấp, cho phép Server chủ động đẩy sự kiện tức thời tới mọi người chơi."
    },
    {
      questionType: "MCQ",
      questionText: "Cơ sở dữ liệu cục bộ nào được tích hợp sẵn trong nhân hệ điều hành Android để lưu trữ bộ đề Offline?",
      options: ["Oracle DB", "SQLite", "Microsoft SQL Server", "Cassandra"],
      correctOption: 1,
      explanation: "Android cung cấp sẵn SQLite và lớp SQLiteOpenHelper để quản lý dữ liệu cục bộ không cần mạng."
    },
    {
      questionType: "MCQ",
      questionText: "Kỹ thuật nào giúp ép phản hồi AI luôn khớp chặt cấu trúc JSON câu hỏi trên RecyclerView?",
      options: ["Structured Outputs (JSON Schema)", "Chỉ nối chuỗi ngẫu nhiên", "Tắt kiểm tra cú pháp", "Gửi qua giao thức UDP"],
      correctOption: 0,
      explanation: "Structured Outputs ép mô hình trả về JSON tuân thủ chặt chẽ schema đã khai báo."
    },
    {
      questionType: "MCQ",
      questionText: "Trong Firebase, dịch vụ nào đảm nhiệm xác thực người dùng qua Google Sign-In và Facebook Login?",
      options: ["Firebase Hosting", "Firebase Authentication", "Firebase Crashlytics", "Firebase Test Lab"],
      correctOption: 1,
      explanation: "Firebase Authentication cung cấp cổng xác thực đa phương thức an toàn."
    }
  ];

  const tfBank = [
    {
      questionType: "TRUE_FALSE",
      questionText: "Giao thức UDP đảm bảo thứ tự gói tin và tự động gửi lại gói bị mất tương tự TCP.",
      options: ["Đúng", "Sai"],
      correctOption: 1,
      explanation: "Sai — UDP là giao thức phi kết nối, không đảm bảo thứ tự hay gửi lại gói tin bị mất; đó là đặc tính của TCP."
    },
    {
      questionType: "TRUE_FALSE",
      questionText: "Trong Android, phương thức onCreate() luôn được gọi trước onStart() và onResume() khi khởi tạo Activity mới.",
      options: ["Đúng", "Sai"],
      correctOption: 0,
      explanation: "Đúng — chuỗi khởi tạo chuẩn của Activity là onCreate() → onStart() → onResume()."
    },
    {
      questionType: "TRUE_FALSE",
      questionText: "HTTPS sử dụng cổng mặc định là 443 và mã hóa dữ liệu truyền tải bằng TLS.",
      options: ["Đúng", "Sai"],
      correctOption: 0,
      explanation: "Đúng — HTTP dùng cổng 80 còn HTTPS dùng cổng 443 với lớp mã hóa TLS."
    },
    {
      questionType: "TRUE_FALSE",
      questionText: "Bộ nhớ RAM là bộ nhớ bất khả biến (non-volatile), vẫn giữ nguyên dữ liệu sau khi tắt nguồn hoàn toàn.",
      options: ["Đúng", "Sai"],
      correctOption: 1,
      explanation: "Sai — RAM là bộ nhớ khả biến (volatile), dữ liệu sẽ mất khi ngắt nguồn điện."
    },
    {
      questionType: "TRUE_FALSE",
      questionText: "WebSocket cho phép giao tiếp hai chiều (full-duplex) trên cùng một kết nối TCP duy trì liên tục.",
      options: ["Đúng", "Sai"],
      correctOption: 0,
      explanation: "Đúng — sau bắt tay nâng cấp HTTP, WebSocket giữ kết nối TCP mở để Client và Server gửi nhận tức thời."
    }
  ];

  const orderingBank = [
    {
      questionType: "ORDERING",
      questionText: "Sắp xếp 5 bước của quy trình bắt tay 3 bước TCP (3-Way Handshake)",
      options: [
        "Client gửi gói SYN yêu cầu thiết lập kết nối",
        "Server nhận SYN và chuyển trạng thái SYN-RECEIVED",
        "Server phản hồi gói SYN-ACK cho Client",
        "Client gửi gói ACK xác nhận lại với Server",
        "Hai bên chuyển sang trạng thái ESTABLISHED"
      ],
      correctOption: 0,
      explanation: "Bắt tay 3 bước đi theo đúng trình tự SYN → SYN-ACK → ACK trước khi truyền dữ liệu."
    },
    {
      questionType: "ORDERING",
      questionText: "Sắp xếp đúng thứ tự vòng đời Activity trong Android từ lúc tạo đến khi hủy",
      options: [
        "onCreate() — Khởi tạo giao diện và biến",
        "onStart() — Activity bắt đầu hiển thị",
        "onResume() — Lên tiền cảnh, nhận tương tác",
        "onPause() — Tạm dừng khi mất tiêu điểm",
        "onStop() — Không còn hiển thị trên màn hình",
        "onDestroy() — Giải phóng tài nguyên và hủy"
      ],
      correctOption: 0,
      explanation: "Vòng đời chuẩn Activity: onCreate → onStart → onResume → onPause → onStop → onDestroy."
    },
    {
      questionType: "ORDERING",
      questionText: "Sắp xếp 7 tầng mô hình OSI từ Tầng 1 (thấp nhất) đến Tầng 7 (cao nhất)",
      options: [
        "Physical — Tầng Vật lý",
        "Data Link — Liên kết dữ liệu",
        "Network — Tầng Mạng (IP)",
        "Transport — Tầng Giao vận (TCP/UDP)",
        "Session — Tầng Phiên",
        "Presentation — Tầng Trình diễn",
        "Application — Tầng Ứng dụng"
      ],
      correctOption: 0,
      explanation: "Thứ tự 7 tầng OSI từ dưới lên: Physical → Data Link → Network → Transport → Session → Presentation → Application."
    }
  ];

  let pool;
  if (questionFormat === "TRUE_FALSE") {
    pool = tfBank;
  } else if (questionFormat === "ORDERING") {
    pool = orderingBank;
  } else if (questionFormat === "MIXED") {
    pool = [mcqBank[0], tfBank[0], orderingBank[0], mcqBank[1], tfBank[1], orderingBank[1], mcqBank[2], tfBank[2]];
  } else {
    pool = mcqBank;
  }

  const fallbackCount = Math.min(count, pool.length);
  const questions = Array.from({ length: fallbackCount }, (_, idx) => ({
    ...pool[idx],
    timeLimitSec: getDefaultTimeLimitSec(difficulty, pool[idx].questionType)
  }));

  const studyFlashcards = includeFlashcards
    ? buildFallbackFlashcards({ rawText, fileName, hasPdf, count: Math.max(5, fallbackCount) }).flashcards
    : [];

  return {
    title: `[AI ${difficulty.toUpperCase()}] ${topicLabel}`,
    description: `Bộ đề dự phòng tự động (${questionFormat}) kèm Flashcard ôn tập kiến thức.`,
    difficulty,
    questions,
    studyFlashcards,
    generatedBy: "mock-fallback"
  };
}
