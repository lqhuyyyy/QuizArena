import { GoogleGenAI } from "@google/genai";

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Dịch vụ Gemini AI đọc PDF & Chấm bài
 * Nhánh làm việc: feat/member1-ai-quiz-offline
 * ============================================================================
 */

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

/**
 * Sinh bộ câu hỏi trắc nghiệm từ file PDF (base64) hoặc đoạn văn bản.
 *
 * TODO [Thành viên 1]:
 * 1. Tinh chỉnh System Prompt cho phù hợp từng mức độ khó (easy / medium / hard).
 * 2. Bổ sung kiểm tra giới hạn kích thước PDF hoặc lọc trang PDF nếu người dùng chọn trang cụ thể.
 * 3. Chuẩn hóa thời gian trả lời gợi ý (timeLimitSec) theo độ dài câu hỏi.
 */
export async function generateQuizFromMaterial({ pdfBase64, rawText, count = 5, difficulty = "medium" }) {
  const safeCount = Math.min(Math.max(Number(count) || 5, 1), 20);

  if (!isGeminiConfigured()) {
    if (process.env.ALLOW_MOCK_AI_FALLBACK === "false") {
      throw new Error("Chưa cấu hình GEMINI_API_KEY trong file backend/.env");
    }
    return buildFallbackQuiz({ rawText, hasPdf: Boolean(pdfBase64), count: safeCount, difficulty });
  }

  const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY.trim() });
  const modelName = process.env.GEMINI_MODEL || "gemini-4-hydrogen";

  const instruction = [
    `Bạn là giảng viên đại học biên soạn đề thi trắc nghiệm chất lượng cao.`,
    `Hãy tạo đúng ${safeCount} câu hỏi trắc nghiệm bằng tiếng Việt ở mức độ "${difficulty}" bám sát tài liệu được cung cấp.`,
    `Mỗi câu hỏi bắt buộc có đúng 4 lựa chọn (options), 1 chỉ số đáp án đúng (correctOption từ 0 đến 3) và lời giải thích ngắn gọn (explanation).`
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
      text: `Nội dung / Chủ đề bổ sung:\n${rawText.trim()}`
    });
  }

  const interaction = await ai.interactions.create({
    model: modelName,
    input: inputParts,
    response_format: {
      type: "text",
      mime_type: "application/json",
      schema: QUIZ_RESPONSE_SCHEMA
    }
  });

  const parsed = JSON.parse(interaction.output_text);
  return {
    ...parsed,
    generatedBy: modelName
  };
}

/**
 * Phân tích các câu trả lời sai và đưa ra lời khuyên ôn tập cá nhân hóa.
 *
 * TODO [Thành viên 1]:
 * - Nâng cấp prompt để gợi ý đúng khái niệm / từ khóa sinh viên cần đọc lại.
 */
export async function generateStudyFeedback({ quizTitle, correctCount, totalQuestions, wrongQuestions = [] }) {
  if (!isGeminiConfigured()) {
    return {
      feedback: `[Chế độ Dev Fallback] Bạn đạt ${correctCount}/${totalQuestions} câu ở đề "${quizTitle || "Ôn tập"}". Hãy xem lại kỹ phần giải thích của ${wrongQuestions.length} câu trả lời chưa chính xác trước khi bước vào phòng thi đấu!`,
      generatedBy: "mock-fallback"
    };
  }

  const ai = new GoogleGenAI({ apiKey: process.env.GEMINI_API_KEY.trim() });
  const modelName = process.env.GEMINI_MODEL || "gemini-4-hydrogen";

  const prompt = `Sinh viên vừa hoàn thành bài trắc nghiệm "${quizTitle}" với kết quả ${correctCount}/${totalQuestions} câu đúng.
Danh sách câu làm sai: ${JSON.stringify(wrongQuestions)}.
Hãy viết nhận xét ngắn gọn (3-4 câu tiếng Việt, thân thiện, khích lệ) chỉ ra lỗ hổng kiến thức chính và gợi ý hướng ôn tập.`;

  const interaction = await ai.interactions.create({
    model: modelName,
    input: prompt
  });

  return {
    feedback: interaction.output_text,
    generatedBy: modelName
  };
}

function buildFallbackQuiz({ rawText, hasPdf, count, difficulty }) {
  const topicLabel = hasPdf
    ? "Tài liệu PDF tải lên"
    : (rawText ? rawText.slice(0, 45) : "Mạng máy tính & Phát triển Di động");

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

  const questions = Array.from({ length: count }, (_, idx) => {
    const base = sampleBank[idx % sampleBank.length];
    return {
      ...base,
      timeLimitSec: 15
    };
  });

  return {
    title: `[Demo AI - ${difficulty.toUpperCase()}] ${topicLabel}`,
    description: "Bộ đề sinh từ chế độ Dev Fallback (điền GEMINI_API_KEY vào backend/.env để kích hoạt Gemini 4 Hydrogen thật).",
    questions,
    generatedBy: "mock-fallback"
  };
}
