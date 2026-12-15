import { Router } from "express";
import multer from "multer";
import { generateQuizFromMaterial, generateStudyFeedback } from "../services/geminiService.js";
import { pushMonitorLog } from "../monitor/monitorBus.js";

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): REST Routes cho AI Quiz & Study Coach
 * Đường dẫn gốc: /api/ai
 * ============================================================================
 */
const router = Router();

const upload = multer({
  storage: multer.memoryStorage(),
  limits: { fileSize: 20 * 1024 * 1024 } // Tối đa 20MB PDF/TXT
});

/**
 * POST /api/ai/generate-quiz
 * Hỗ trợ cả multipart/form-data (file trường "document") lẫn JSON { rawText, count, difficulty }
 */
router.post("/generate-quiz", upload.single("document"), async (req, res) => {
  try {
    const rawText = String(req.body?.rawText || "");
    const count = Math.min(Math.max(Number(req.body?.count) || 5, 1), 20);
    const difficulty = String(req.body?.difficulty || "medium").toLowerCase();
    const file = req.file;

    if (!file && !rawText.trim()) {
      return res.status(400).json({
        success: false,
        message: "Vui lòng tải lên file PDF/TXT hoặc nhập nội dung văn bản chủ đề."
      });
    }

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

    pushMonitorLog("AI_REST", "POST /api/ai/generate-quiz", {
      hasPdf: Boolean(pdfBase64),
      fileName,
      count,
      difficulty
    });

    const quizDraft = await generateQuizFromMaterial({
      pdfBase64,
      rawText: extractedText,
      fileName,
      count,
      difficulty
    });

    pushMonitorLog("AI_REST", "AI_QUIZ_GENERATED", {
      title: quizDraft.title,
      questions: quizDraft.questions?.length || 0,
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
