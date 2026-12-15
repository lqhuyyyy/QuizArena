package com.nt118.quizarena.ui.quiz;

import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.QuestionPreviewAdapter;
import com.nt118.quizarena.api.ApiClient;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.model.AiGenerateRequest;
import com.nt118.quizarena.model.ApiResponse;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.common.BottomNavHelper;
import com.nt118.quizarena.utils.QuizValidator;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import okhttp3.MediaType;
import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

/**
 * ============================================================================
 * PHÂN HỆ THÀNH VIÊN 1 (Lê Quang Huy): Màn hình Tạo đề bằng Gemini AI
 * - Hỗ trợ tải lên file PDF/TXT (Multipart upload <= 20MB) hoặc nhập chủ đề văn bản
 * - Gọi Node.js Backend -> Gemini AI (Structured JSON Output + dự phòng an toàn)
 * - Cho phép sửa tiêu đề, bật/tắt Công khai, xóa câu hỏi không ưng ý trước khi lưu Firestore
 * ============================================================================
 */
public class AiGenerateActivity extends AppCompatActivity {

    private static final int MAX_UPLOAD_BYTES = 20 * 1024 * 1024; // 20MB

    private Uri selectedFileUri = null;
    private String selectedFileName = null;

    private TextView tvSelectedFile;
    private MaterialButton btnClearSelectedFile;
    private EditText edtPromptTopic;
    private MaterialButton btnGenerateQuizAi;
    private LinearProgressIndicator progressAiGenerating;
    private TextView tvAiLoadingStatus;
    private LinearLayout layoutDraftEditorSection;
    private TextView tvDraftModelBadge;
    private EditText edtDraftQuizTitle;
    private MaterialSwitch switchDraftPublic;
    private TextView tvAiPreviewResult;
    private MaterialButton btnSaveQuizFirestore;
    private NestedScrollView scrollAiGenerate;

    private QuestionPreviewAdapter previewAdapter;
    private QuizSet currentDraftQuiz;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String[]> pickDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    selectedFileUri = uri;
                    selectedFileName = resolveDisplayName(uri);
                    tvSelectedFile.setText("📄 Đã chọn: " + selectedFileName);
                    btnClearSelectedFile.setVisibility(View.VISIBLE);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_generate);

        bindViews();
        setupPreviewList();
        setupActions();

        BottomNavigationView bottomNav = findViewById(R.id.bottomNavView);
        BottomNavHelper.setup(this, bottomNav, R.id.nav_ai);
    }

    @Override
    protected void onResume() {
        super.onResume();
        BottomNavigationView bottomNav = findViewById(R.id.bottomNavView);
        if (bottomNav != null) {
            bottomNav.setSelectedItemId(R.id.nav_ai);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ioExecutor.shutdownNow();
    }

    private void bindViews() {
        scrollAiGenerate = findViewById(R.id.scrollAiGenerate);
        tvSelectedFile = findViewById(R.id.tvSelectedFile);
        btnClearSelectedFile = findViewById(R.id.btnClearSelectedFile);
        edtPromptTopic = findViewById(R.id.edtPromptTopic);
        btnGenerateQuizAi = findViewById(R.id.btnGenerateQuizAi);
        progressAiGenerating = findViewById(R.id.progressAiGenerating);
        tvAiLoadingStatus = findViewById(R.id.tvAiLoadingStatus);
        layoutDraftEditorSection = findViewById(R.id.layoutDraftEditorSection);
        tvDraftModelBadge = findViewById(R.id.tvDraftModelBadge);
        edtDraftQuizTitle = findViewById(R.id.edtDraftQuizTitle);
        switchDraftPublic = findViewById(R.id.switchDraftPublic);
        tvAiPreviewResult = findViewById(R.id.tvAiPreviewResult);
        btnSaveQuizFirestore = findViewById(R.id.btnSaveQuizFirestore);
    }

    private void setupPreviewList() {
        RecyclerView rvPreview = findViewById(R.id.rvAiPreviewQuestions);
        rvPreview.setLayoutManager(new LinearLayoutManager(this));
        previewAdapter = new QuestionPreviewAdapter(true);
        previewAdapter.setOnQuestionRemoveListener((position, question) -> {
            if (currentDraftQuiz == null || currentDraftQuiz.getQuestions() == null) return;
            List<Question> list = currentDraftQuiz.getQuestions();
            if (list.size() <= 1) {
                Toast.makeText(this, "Bộ đề cần có ít nhất 1 câu hỏi.", Toast.LENGTH_SHORT).show();
                return;
            }
            if (position >= 0 && position < list.size()) {
                list.remove(position);
                previewAdapter.submitList(list);
                updatePreviewCountHeader();
            }
        });
        rvPreview.setAdapter(previewAdapter);
    }

    private void setupActions() {
        View.OnClickListener pickClick = v ->
                pickDocumentLauncher.launch(new String[]{"application/pdf", "text/plain"});
        findViewById(R.id.btnPickPdf).setOnClickListener(pickClick);
        findViewById(R.id.layoutDropzonePdf).setOnClickListener(pickClick);

        btnClearSelectedFile.setOnClickListener(v -> {
            selectedFileUri = null;
            selectedFileName = null;
            tvSelectedFile.setText("Chưa chọn tài liệu đính kèm");
            btnClearSelectedFile.setVisibility(View.GONE);
        });

        btnGenerateQuizAi.setOnClickListener(v -> startAiGeneration());
        btnSaveQuizFirestore.setOnClickListener(v -> saveDraftToFirestore());
    }

    private void startAiGeneration() {
        int count = getSelectedQuestionCount();
        String difficulty = getSelectedDifficulty();
        String topic = edtPromptTopic.getText().toString().trim();

        if (selectedFileUri == null && topic.isEmpty()) {
            edtPromptTopic.setError("Vui lòng chọn file PDF/TXT hoặc nhập nội dung chủ đề");
            edtPromptTopic.requestFocus();
            return;
        }
        edtPromptTopic.setError(null);

        if (selectedFileUri != null) {
            setGeneratingState(true, "📄 Đang đọc tài liệu \"" + selectedFileName + "\" và gửi lên Gemini AI...");
            final Uri fileUriSnapshot = selectedFileUri;
            final String fileNameSnapshot = selectedFileName != null ? selectedFileName : "document.pdf";
            ioExecutor.execute(() -> {
                try {
                    byte[] bytes = readBytesFromUri(fileUriSnapshot);
                    String mimeType = resolveMimeType(fileUriSnapshot, fileNameSnapshot);
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        callGenerateFromFileApi(bytes, fileNameSnapshot, mimeType, topic, count, difficulty);
                    });
                } catch (IOException e) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        setGeneratingState(false, null);
                        Toast.makeText(this, "Không đọc được file: " + e.getMessage(), Toast.LENGTH_LONG).show();
                    });
                }
            });
        } else {
            setGeneratingState(true, "🤖 Gemini AI đang biên soạn " + count + " câu hỏi trắc nghiệm...");
            AiGenerateRequest req = new AiGenerateRequest(topic, count, difficulty);
            ApiClient.getService(this).generateQuizFromText(req).enqueue(createAiResponseCallback(difficulty));
        }
    }

    private void callGenerateFromFileApi(byte[] bytes, String fileName, String mimeType,
                                         String rawText, int count, String difficulty) {
        MediaType fileMediaType = MediaType.parse(mimeType);
        RequestBody fileBody = RequestBody.create(bytes, fileMediaType);
        MultipartBody.Part filePart = MultipartBody.Part.createFormData("document", fileName, fileBody);

        MediaType textPlain = MediaType.parse("text/plain");
        RequestBody rawTextBody = RequestBody.create(rawText, textPlain);
        RequestBody countBody = RequestBody.create(String.valueOf(count), textPlain);
        RequestBody difficultyBody = RequestBody.create(difficulty, textPlain);

        ApiClient.getService(this)
                .generateQuizFromFile(filePart, rawTextBody, countBody, difficultyBody)
                .enqueue(createAiResponseCallback(difficulty));
    }

    private Callback<ApiResponse<QuizSet>> createAiResponseCallback(String requestedDifficulty) {
        return new Callback<ApiResponse<QuizSet>>() {
            @Override
            public void onResponse(@NonNull Call<ApiResponse<QuizSet>> call,
                                   @NonNull Response<ApiResponse<QuizSet>> response) {
                if (isFinishing() || isDestroyed()) return;
                setGeneratingState(false, null);

                if (!response.isSuccessful() || response.body() == null) {
                    Toast.makeText(AiGenerateActivity.this,
                            "Server trả về lỗi (HTTP " + response.code() + "). Kiểm tra Node.js Backend đang chạy chưa!",
                            Toast.LENGTH_LONG).show();
                    return;
                }

                ApiResponse<QuizSet> body = response.body();
                if (!body.isSuccess() || body.getData() == null) {
                    String err = body.getMessage() != null ? body.getMessage() : "Không sinh được bộ câu hỏi.";
                    Toast.makeText(AiGenerateActivity.this, err, Toast.LENGTH_LONG).show();
                    return;
                }

                QuizSet draft = body.getData();
                List<Question> mutableQuestions = draft.getQuestions() != null
                        ? new ArrayList<>(draft.getQuestions())
                        : new ArrayList<>();
                draft.setQuestions(mutableQuestions);
                if (draft.getDifficulty() == null || draft.getDifficulty().isEmpty()) {
                    draft.setDifficulty(requestedDifficulty);
                }

                currentDraftQuiz = draft;
                bindDraftPreview(draft);
                Toast.makeText(AiGenerateActivity.this,
                        "✨ Đã sinh xong " + mutableQuestions.size() + " câu hỏi!",
                        Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onFailure(@NonNull Call<ApiResponse<QuizSet>> call, @NonNull Throwable t) {
                if (isFinishing() || isDestroyed()) return;
                setGeneratingState(false, null);
                Toast.makeText(AiGenerateActivity.this,
                        "Lỗi kết nối Backend AI: " + t.getMessage(),
                        Toast.LENGTH_LONG).show();
            }
        };
    }

    private void bindDraftPreview(QuizSet draft) {
        layoutDraftEditorSection.setVisibility(View.VISIBLE);
        edtDraftQuizTitle.setText(draft.getTitle() != null ? draft.getTitle() : "Bộ đề QuizArena AI");
        switchDraftPublic.setChecked(true);

        String model = draft.getGeneratedBy() != null && !draft.getGeneratedBy().isEmpty()
                ? draft.getGeneratedBy() : "Gemini AI";
        tvDraftModelBadge.setText("✨ " + model);

        previewAdapter.submitList(draft.getQuestions());
        updatePreviewCountHeader();

        scrollAiGenerate.post(() -> scrollAiGenerate.smoothScrollTo(0, layoutDraftEditorSection.getTop()));
    }

    private void updatePreviewCountHeader() {
        if (currentDraftQuiz == null || currentDraftQuiz.getQuestions() == null) return;
        int count = currentDraftQuiz.getQuestions().size();
        tvAiPreviewResult.setText("Xem trước câu hỏi vừa tạo (" + count + " câu — có thể bấm ✕ Xóa)");
    }

    private void saveDraftToFirestore() {
        if (currentDraftQuiz == null) {
            Toast.makeText(this, "Hãy bấm Gọi Gemini AI sinh câu hỏi trước khi lưu.", Toast.LENGTH_SHORT).show();
            return;
        }

        String editedTitle = edtDraftQuizTitle.getText().toString().trim();
        if (editedTitle.isEmpty()) {
            edtDraftQuizTitle.setError("Vui lòng nhập tiêu đề bộ đề");
            edtDraftQuizTitle.requestFocus();
            return;
        }

        currentDraftQuiz.setTitle(editedTitle);
        currentDraftQuiz.setPublicQuiz(switchDraftPublic.isChecked());
        currentDraftQuiz.setCreatorUid(SocialAuthHelper.resolvePlayerUid(this));
        currentDraftQuiz.setCreatorName(SocialAuthHelper.resolveDisplayName(this));
        currentDraftQuiz.setCreatedAt(System.currentTimeMillis());

        if (!QuizValidator.isValidQuizSet(currentDraftQuiz)) {
            Toast.makeText(this, "Bộ đề chưa hợp lệ (cần tiêu đề và ít nhất 1 câu đủ 4 đáp án).", Toast.LENGTH_LONG).show();
            return;
        }

        btnSaveQuizFirestore.setEnabled(false);
        btnSaveQuizFirestore.setText("⏳ Đang lưu lên Cloud Firestore...");

        FirebaseRepository.getInstance().saveQuizSet(this, currentDraftQuiz,
                new FirebaseRepository.DataCallback<QuizSet>() {
                    @Override
                    public void onSuccess(QuizSet savedQuiz) {
                        if (isFinishing() || isDestroyed()) return;
                        Toast.makeText(AiGenerateActivity.this,
                                "☁️ Đã lưu bộ đề thành công!",
                                Toast.LENGTH_SHORT).show();
                        Intent intent = new Intent(AiGenerateActivity.this, QuizDetailActivity.class);
                        intent.putExtra("EXTRA_QUIZ_SET", savedQuiz);
                        startActivity(intent);
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        btnSaveQuizFirestore.setEnabled(true);
                        btnSaveQuizFirestore.setText("☁️ Lưu vào Ngân hàng đề & Mở chi tiết");
                        Toast.makeText(AiGenerateActivity.this,
                                "Lỗi lưu Firestore: " + message,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void setGeneratingState(boolean generating, String statusMessage) {
        btnGenerateQuizAi.setEnabled(!generating);
        btnSaveQuizFirestore.setEnabled(!generating);
        btnGenerateQuizAi.setText(generating
                ? "⏳ Đang gọi Gemini AI..."
                : "✨ Gọi Gemini AI Sinh Bộ Câu Hỏi");
        progressAiGenerating.setVisibility(generating ? View.VISIBLE : View.GONE);
        if (generating && statusMessage != null) {
            tvAiLoadingStatus.setText(statusMessage);
            tvAiLoadingStatus.setVisibility(View.VISIBLE);
        } else {
            tvAiLoadingStatus.setVisibility(View.GONE);
        }
    }

    private String resolveDisplayName(Uri uri) {
        String name = null;
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    name = cursor.getString(idx);
                }
            }
        } catch (Exception ignored) {
        }
        if (name == null || name.trim().isEmpty()) {
            name = uri.getLastPathSegment();
        }
        return (name == null || name.trim().isEmpty()) ? "tai_lieu.pdf" : name.trim();
    }

    private String resolveMimeType(Uri uri, String fileName) {
        String detected = getContentResolver().getType(uri);
        if (detected != null && !detected.trim().isEmpty()) {
            return detected;
        }
        if (fileName != null && fileName.toLowerCase(Locale.US).endsWith(".pdf")) {
            return "application/pdf";
        }
        return "text/plain";
    }

    private byte[] readBytesFromUri(Uri uri) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) {
                throw new IOException("Không mở được luồng dữ liệu file.");
            }
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(chunk)) != -1) {
                total += read;
                if (total > MAX_UPLOAD_BYTES) {
                    throw new IOException("File vượt quá giới hạn tối đa 20MB.");
                }
                buffer.write(chunk, 0, read);
            }
            if (total == 0) {
                throw new IOException("File rỗng, không có nội dung.");
            }
            return buffer.toByteArray();
        }
    }

    private int getSelectedQuestionCount() {
        ChipGroup group = findViewById(R.id.chipGroupQuestionCount);
        int id = group.getCheckedChipId();
        if (id == R.id.chipCount10) return 10;
        if (id == R.id.chipCount15) return 15;
        return 5;
    }

    private String getSelectedDifficulty() {
        ChipGroup group = findViewById(R.id.chipGroupDifficulty);
        int id = group.getCheckedChipId();
        if (id == R.id.chipDiffEasy) return "easy";
        if (id == R.id.chipDiffHard) return "hard";
        return "medium";
    }
}
