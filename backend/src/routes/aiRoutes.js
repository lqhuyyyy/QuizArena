import { Router } from "express";
import multer from "multer";
import {
  generateQuizFromMaterial,
  generateFlashcardsFromMaterial,
  generateStudyFeedback
} from "../services/geminiService.js";
import { pushMonitorLog } from "../monitor/monitorBus.js";

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): REST Routes cho AI Quiz, Flashcards & Study Coach
 * Đường dẫn gốc: /api/ai
 * ============================================================================
 */
const router = Router();

const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: 20 * 1024 * 1024 } // Tối đa 20MB PDF/TXT
});

function extractMaterialPayload(req) {
  const rawText = String(req.body?.rawText || "");
  const file = req.file;
  let pdfBase64 = null;
  let extractedText = rawText;
  const fileName = file?.originalname || null;

  if (file) {
    const isPdf = file.mimetype === "application/pdf"
      || (fileName && fileName.toLowerCase().endsWith(".pdf"));
    if (isPdf) {
      pdfBase64 = file.buffer.toString("base64");
    } else {
      extractedText = `${rawText}\n${file.buffer.toString("utf-8")}`.trim();
    }
  }
  return { pdfBase64, extractedText, fileName, hasInput: Boolean(file || rawText.trim()) };
}

/**
 * POST /api/ai/generate-quiz
 * Hỗ trợ cả multipart/form-data (file "document") lẫn JSON { rawText, count, difficulty, questionFormat, includeFlashcards }
 */
router.post("/generate-quiz", upload.single("document"), async (req, res) => {
  try {
    const count = Math.min(Math.max(Number(req.body?.count) || 5, 1), 20);
    const difficulty = String(req.body?.difficulty || "medium").toLowerCase();
    const questionFormat = String(req.body?.questionFormat || "MCQ").toUpperCase();
    const rawIncludeFc = req.body?.includeFlashcards;
    const includeFlashcards = rawIncludeFc === undefined
      ? true
      : !(String(rawIncludeFc).toLowerCase() === "false" || rawIncludeFc === false);

    const { pdfBase64, extractedText, fileName, hasInput } = extractMaterialPayload(req);
    if (!hasInput) {
      return res.status(400).json({
        success: false,
        message: "Vui lòng tải lên file PDF/TXT hoặc nhập nội dung văn bản chủ đề."
      });
    }

    pushMonitorLog("AI_REST", "POST /api/ai/generate-quiz", {
      hasPdf: Boolean(pdfBase64),
      fileName,
      count,
      difficulty,
      questionFormat,
      includeFlashcards
    });

    const quizDraft = await generateQuizFromMaterial({
      pdfBase64,
      rawText: extractedText,
      fileName,
      count,
      difficulty,
      questionFormat,
      includeFlashcards
    });

    pushMonitorLog("AI_REST", "AI_QUIZ_GENERATED", {
      title: quizDraft.title,
      questions: quizDraft.questions?.length || 0,
      flashcards: quizDraft.studyFlashcards?.length || 0,
      model: quizDraft.generatedBy
    });

    return res.json({
      success: true,
      data: quizDraft
    });
  } catch (error) {
    pushMonitorLog("AI_REST", "AI_ERROR", error.message);
    return res.status(500).json({
      success: false,
      message: error.message || "Lỗi khi sinh bộ câu hỏi bằng AI."
    });
  }
});

/**
 * POST /api/ai/generate-flashcards
 * Tạo riêng 1 bộ Flashcard ôn tập kiến thức trọng tâm từ file PDF/TXT hoặc ghi chú bài giảng.
 */
router.post("/generate-flashcards", upload.single("document"), async (req, res) => {
  try {
    const count = Math.min(Math.max(Number(req.body?.count) || 8, 3), 15);
    const { pdfBase64, extractedText, fileName, hasInput } = extractMaterialPayload(req);

    if (!hasInput) {
      return res.status(400).json({
        success: false,
        message: "Vui lòng chọn file PDF/TXT hoặc nhập ghi chú để AI tạo bộ Flashcard."
      });
    }

    pushMonitorLog("AI_REST", "POST /api/ai/generate-flashcards", {
      hasPdf: Boolean(pdfBase64),
      fileName,
      count
    });

    const deck = await generateFlashcardsFromMaterial({
      pdfBase64,
      rawText: extractedText,
      fileName,
      count
    });

    pushMonitorLog("AI_REST", "AI_FLASHCARDS_GENERATED", {
      title: deck.title,
      flashcards: deck.flashcards?.length || 0,
      model: deck.generatedBy
    });

    return res.json({
      success: true,
      data: deck
    });
  } catch (error) {
    pushMonitorLog("AI_REST", "AI_FLASHCARDS_ERROR", error.message);
    return res.status(500).json({
      success: false,
      message: error.message || "Lỗi khi tạo bộ Flashcard ôn tập bằng AI."
    });
  }
});

/**
 * POST /api/ai/study-feedback
 * Nhận danh sách câu sai sau chế độ Solo hoặc Thi đấu để nhận xét.
 */
router.post("/study-feedback", async (req, res) => {
  try {
    const { quizTitle, correctCount = 0, totalQuestions = 0, wrongQuestions = [] } = req.body || {};

    pushMonitorLog("AI_REST", "POST /api/ai/study-feedback", {
      quizTitle,
      result: `${correctCount}/${totalQuestions}`,
      wrongCount: Array.isArray(wrongQuestions) ? wrongQuestions.length : 0
    });

    const result = await generateStudyFeedback({
      quizTitle,
      correctCount,
      totalQuestions,
      wrongQuestions: Array.isArray(wrongQuestions) ? wrongQuestions : []
    });

    return res.json({
      success: true,
      data: result
    });
  } catch (error) {
    pushMonitorLog("AI_REST", "AI_FEEDBACK_ERROR", error.message);
    return res.status(500).json({
      success: false,
      message: error.message || "Không thể tạo nhận xét AI."
    });
  }
});

export default router;
