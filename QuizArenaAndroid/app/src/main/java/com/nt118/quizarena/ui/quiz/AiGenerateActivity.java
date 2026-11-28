package com.nt118.quizarena.ui.quiz;

import android.net.Uri;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.nt118.quizarena.R;
import com.nt118.quizarena.api.ApiClient;
import com.nt118.quizarena.model.AiGenerateRequest;
import com.nt118.quizarena.model.ApiResponse;
import com.nt118.quizarena.model.QuizSet;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Màn hình Tạo đề bằng Gemini AI
 * Nhánh làm việc: feat/member1-ai-quiz-offline
 * ============================================================================
 *
 * TODO [Thành viên 1]:
 * 1. Đọc byte[] từ selectedFileUri qua getContentResolver().openInputStream(uri) và tạo MultipartBody.Part
 *    gọi ApiClient.getService(this).generateQuizFromFile(...) khi người dùng chọn file PDF.
 * 2. Bổ sung RadioGroup / ChipGroup chọn Độ khó (Dễ / Trung bình / Khó).
 * 3. Hiển thị danh sách câu hỏi vừa sinh lên RecyclerView để chỉnh sửa trước khi gọi
 *    FirebaseRepository.getInstance().saveQuizSet(...) lưu lên Cloud Firestore.
 */
public class AiGenerateActivity extends AppCompatActivity {

    private Uri selectedFileUri = null;
    private TextView tvSelectedFile;
    private TextView tvAiPreviewResult;

    private final ActivityResultLauncher<String[]> pickDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    selectedFileUri = uri;
                    tvSelectedFile.setText("Đã chọn file: " + uri.getLastPathSegment());
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_generate);

        tvSelectedFile = findViewById(R.id.tvSelectedFile);
        tvAiPreviewResult = findViewById(R.id.tvAiPreviewResult);
        EditText edtTopic = findViewById(R.id.edtPromptTopic);
        EditText edtCount = findViewById(R.id.edtQuestionCount);

        findViewById(R.id.btnPickPdf).setOnClickListener(v ->
                pickDocumentLauncher.launch(new String[]{"application/pdf", "text/plain"}));

        findViewById(R.id.btnGenerateQuizAi).setOnClickListener(v -> {
            String rawText = edtTopic.getText().toString().trim();
            int count = 5;
            try {
                count = Integer.parseInt(edtCount.getText().toString().trim());
            } catch (NumberFormatException ignored) {}

            if (selectedFileUri == null && rawText.isEmpty()) {
                edtTopic.setError("Hãy chọn file PDF hoặc nhập nội dung chủ đề");
                return;
            }

            // Luồng mẫu gọi API sinh đề bằng văn bản (TODO [TV1]: bổ sung nhánh upload Multipart khi có selectedFileUri)
            tvAiPreviewResult.setText("⏳ Đang gửi yêu cầu tới Backend AI...");
            ApiClient.getService(this)
                    .generateQuizFromText(new AiGenerateRequest(
                            rawText.isEmpty() ? "Tài liệu đã chọn: " + selectedFileUri : rawText,
                            count,
                            "medium"
                    ))
                    .enqueue(new Callback<ApiResponse<QuizSet>>() {
                        @Override
                        public void onResponse(Call<ApiResponse<QuizSet>> call, Response<ApiResponse<QuizSet>> response) {
                            if (response.isSuccessful() && response.body() != null && response.body().getData() != null) {
                                QuizSet draft = response.body().getData();
                                tvAiPreviewResult.setText("✅ Đã sinh bộ đề: " + draft.getTitle()
                                        + "\nSố câu hỏi: " + draft.getQuestions().size()
                                        + "\n(TODO [TV1]: Gắn nút Lưu bộ đề này lên Cloud Firestore)");
                            } else {
                                tvAiPreviewResult.setText("⚠️ Phản hồi lỗi từ Server: " + response.code());
                            }
                        }

                        @Override
                        public void onFailure(Call<ApiResponse<QuizSet>> call, Throwable t) {
                            Toast.makeText(AiGenerateActivity.this, "Lỗi kết nối Backend: " + t.getMessage(), Toast.LENGTH_LONG).show();
                            tvAiPreviewResult.setText("❌ Chưa kết nối được Backend cổng 3000.");
                        }
                    });
        });
    }
}
