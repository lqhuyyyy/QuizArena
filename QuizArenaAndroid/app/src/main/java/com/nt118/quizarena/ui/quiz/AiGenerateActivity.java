package com.nt118.quizarena.ui.quiz;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.nt118.quizarena.R;
import com.nt118.quizarena.adapter.QuestionPreviewAdapter;
import com.nt118.quizarena.api.ApiClient;
import com.nt118.quizarena.auth.SocialAuthHelper;
import com.nt118.quizarena.data.FirebaseRepository;
import com.nt118.quizarena.localdb.OfflineQuizDbHelper;
import com.nt118.quizarena.model.AiGenerateRequest;
import com.nt118.quizarena.model.ApiResponse;
import com.nt118.quizarena.model.Question;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.ui.common.BottomNavHelper;
import com.nt118.quizarena.ui.common.ThemeBinder;
import com.nt118.quizarena.utils.QuizCategoryCatalog;
import com.nt118.quizarena.utils.QuizThemeCatalog;
import com.nt118.quizarena.utils.QuizValidator;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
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
 * Màn hình Tạo Đề hợp nhất:
 * - Chế độ Tạo bằng AI: tải PDF/TXT hoặc nhập chủ đề -> AI sinh bộ câu hỏi -> cho phép chỉnh sửa / thêm / xóa từng câu
 * - Chế độ Tạo thủ công: tự nhập tiêu đề, mô tả, câu hỏi & 4 đáp án (có nút "AI gợi ý đáp án" ngay trong từng câu)
 * - Chọn Chủ đề bộ đề (Category) để tìm kiếm trong trang Search
 * - Lưu bộ đề lên Kho Online (Firestore) đồng thời tự lưu về máy (SQLite) cho người tạo
 */
public class AiGenerateActivity extends AppCompatActivity {

    private static final int MAX_UPLOAD_BYTES = 20 * 1024 * 1024; // 20MB

    private Uri selectedFileUri = null;
    private String selectedFileName = null;
    private boolean manualMode = false;
    private String selectedCategory = QuizCategoryCatalog.getAllCategories().get(0);

    private MaterialButton btnModeAi;
    private MaterialButton btnModeManual;
    private TextView tvSelectedCategory;
    private View layoutAiInputSection;
    private View layoutManualDifficultyRow;

    private TextView tvSelectedFile;
    private MaterialButton btnClearSelectedFile;
    private EditText edtPromptTopic;
    private MaterialButton btnGenerateQuizAi;
    private LinearProgressIndicator progressAiGenerating;
    private TextView tvAiLoadingStatus;
    private LinearLayout layoutDraftEditorSection;
    private TextView tvDraftModelBadge;
    private EditText edtDraftQuizTitle;
    private EditText edtDraftQuizDesc;
    private MaterialSwitch switchDraftPublic;
    private TextView tvAiPreviewResult;
    private MaterialButton btnSaveQuizFirestore;
    private NestedScrollView scrollAiGenerate;

    private QuestionPreviewAdapter previewAdapter;
    private OfflineQuizDbHelper offlineDbHelper;
    private QuizSet currentDraftQuiz;
    private QuizThemeCatalog.QuizTheme activeTheme;
    private final ExecutorService ioExecutor = Executors.newSingleThreadExecutor();

    private final ActivityResultLauncher<String[]> pickDocumentLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) {
                    selectedFileUri = uri;
                    selectedFileName = resolveDisplayName(uri);
                    tvSelectedFile.setText("Đã chọn: " + selectedFileName);
                    btnClearSelectedFile.setVisibility(View.VISIBLE);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_ai_generate);

        offlineDbHelper = new OfflineQuizDbHelper(this);
        bindViews();
        setupPreviewList();
        setupActions();
        switchAuthorMode(false);

        View bottomNav = findViewById(R.id.bottomNavView);
        BottomNavHelper.setup(this, bottomNav, R.id.nav_ai);
    }

    @Override
    protected void onResume() {
        super.onResume();
        View bottomNav = findViewById(R.id.bottomNavView);
        BottomNavHelper.select(bottomNav, R.id.nav_ai);
        activeTheme = ThemeBinder.applyOrRecreateIfChanged(this);
        applyAuthorModeStyle();
        if (previewAdapter != null) {
            previewAdapter.setActiveTheme(activeTheme);
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        ioExecutor.shutdownNow();
    }

    private void bindViews() {
        scrollAiGenerate = findViewById(R.id.scrollAiGenerate);
        btnModeAi = findViewById(R.id.btnModeAi);
        btnModeManual = findViewById(R.id.btnModeManual);
        tvSelectedCategory = findViewById(R.id.tvSelectedQuizCategory);
        layoutAiInputSection = findViewById(R.id.layoutAiInputSection);
        layoutManualDifficultyRow = findViewById(R.id.layoutManualDifficultyRow);

        tvSelectedFile = findViewById(R.id.tvSelectedFile);
        btnClearSelectedFile = findViewById(R.id.btnClearSelectedFile);
        edtPromptTopic = findViewById(R.id.edtPromptTopic);
        btnGenerateQuizAi = findViewById(R.id.btnGenerateQuizAi);
        progressAiGenerating = findViewById(R.id.progressAiGenerating);
        tvAiLoadingStatus = findViewById(R.id.tvAiLoadingStatus);
        layoutDraftEditorSection = findViewById(R.id.layoutDraftEditorSection);
        tvDraftModelBadge = findViewById(R.id.tvDraftModelBadge);
        edtDraftQuizTitle = findViewById(R.id.edtDraftQuizTitle);
        edtDraftQuizDesc = findViewById(R.id.edtDraftQuizDesc);
        switchDraftPublic = findViewById(R.id.switchDraftPublic);
        tvAiPreviewResult = findViewById(R.id.tvAiPreviewResult);
        btnSaveQuizFirestore = findViewById(R.id.btnSaveQuizFirestore);

        tvSelectedCategory.setText(selectedCategory);
    }

    private void setupPreviewList() {
        RecyclerView rvPreview = findViewById(R.id.rvAiPreviewQuestions);
        rvPreview.setLayoutManager(new LinearLayoutManager(this));
        previewAdapter = new QuestionPreviewAdapter(true);
        previewAdapter.setOnQuestionEditListener((position, question) -> showQuestionEditorDialog(question, position));
        previewAdapter.setOnQuestionRemoveListener((position, question) -> {
            if (currentDraftQuiz == null || currentDraftQuiz.getQuestions() == null) return;
            List<Question> list = currentDraftQuiz.getQuestions();
            if (position >= 0 && position < list.size()) {
                list.remove(position);
                previewAdapter.submitList(list);
                updatePreviewCountHeader();
            }
        });
        rvPreview.setAdapter(previewAdapter);
    }

    private void setupActions() {
        btnModeAi.setOnClickListener(v -> switchAuthorMode(false));
        btnModeManual.setOnClickListener(v -> switchAuthorMode(true));

        findViewById(R.id.cardSelectQuizCategory).setOnClickListener(v -> showCategoryPickerDialog());

        View.OnClickListener pickClick = v ->
                pickDocumentLauncher.launch(new String[]{"application/pdf", "text/plain"});
        findViewById(R.id.btnPickPdf).setOnClickListener(pickClick);
        findViewById(R.id.layoutDropzonePdf).setOnClickListener(pickClick);

        btnClearSelectedFile.setOnClickListener(v -> {
            selectedFileUri = null;
            selectedFileName = null;
            tvSelectedFile.setText("Chưa chọn tài liệu");
            btnClearSelectedFile.setVisibility(View.GONE);
        });

        btnGenerateQuizAi.setOnClickListener(v -> startAiGeneration());
        findViewById(R.id.btnAddManualQuestion).setOnClickListener(v -> {
            ensureDraftInitialized();
            showQuestionEditorDialog(null, -1);
        });
        btnSaveQuizFirestore.setOnClickListener(v -> saveDraftToFirestore());
    }

    private void switchAuthorMode(boolean isManual) {
        this.manualMode = isManual;
        applyAuthorModeStyle();

        if (isManual) {
            layoutAiInputSection.setVisibility(View.GONE);
            layoutManualDifficultyRow.setVisibility(View.VISIBLE);
            ensureDraftInitialized();
            layoutDraftEditorSection.setVisibility(View.VISIBLE);
            tvDraftModelBadge.setText("Thủ công");
            previewAdapter.submitList(currentDraftQuiz.getQuestions());
            updatePreviewCountHeader();
        } else {
            layoutAiInputSection.setVisibility(View.VISIBLE);
            layoutManualDifficultyRow.setVisibility(View.GONE);
            boolean hasQuestions = currentDraftQuiz != null
                    && currentDraftQuiz.getQuestions() != null
                    && !currentDraftQuiz.getQuestions().isEmpty();
            layoutDraftEditorSection.setVisibility(hasQuestions ? View.VISIBLE : View.GONE);
            tvDraftModelBadge.setText("AI");
        }
    }

    private void applyAuthorModeStyle() {
        boolean atmo = activeTheme != null && activeTheme.atmospheric;
        int activeBg = atmo ? activeTheme.accentColor : ContextCompat.getColor(this, R.color.cta_jet_bg);
        int activeInk = atmo ? activeTheme.accentTextColor : ContextCompat.getColor(this, R.color.cta_jet_text);
        int idleInk = atmo ? activeTheme.textPrimaryColor : ContextCompat.getColor(this, R.color.ink_secondary);

        MaterialButton activeBtn = manualMode ? btnModeManual : btnModeAi;
        MaterialButton idleBtn = manualMode ? btnModeAi : btnModeManual;

        activeBtn.setBackgroundTintList(ColorStateList.valueOf(activeBg));
        activeBtn.setStrokeWidth(0);
        activeBtn.setTextColor(activeInk);
        activeBtn.setIconTint(ColorStateList.valueOf(activeInk));

        idleBtn.setBackgroundTintList(ColorStateList.valueOf(0x00000000));
        idleBtn.setStrokeWidth(0);
        idleBtn.setTextColor(idleInk);
        idleBtn.setIconTint(ColorStateList.valueOf(idleInk));
    }

    private void ensureDraftInitialized() {
        if (currentDraftQuiz == null) {
            currentDraftQuiz = new QuizSet();
            currentDraftQuiz.setQuestions(new ArrayList<>());
            currentDraftQuiz.setCategory(selectedCategory);
            currentDraftQuiz.setDifficulty(manualMode ? getSelectedManualDifficulty() : getSelectedDifficulty());
            currentDraftQuiz.setGeneratedBy(manualMode ? "Thủ công" : "AI");
            currentDraftQuiz.setPublicQuiz(true);
        } else if (currentDraftQuiz.getQuestions() == null) {
            currentDraftQuiz.setQuestions(new ArrayList<>());
        }
    }

    private void showCategoryPickerDialog() {
        List<String> categories = QuizCategoryCatalog.getAllCategories();
        String[] arr = categories.toArray(new String[0]);
        int checked = Math.max(0, categories.indexOf(selectedCategory));
        new AlertDialog.Builder(this)
                .setTitle("Chọn chủ đề bộ đề")
                .setSingleChoiceItems(arr, checked, (dialog, which) -> {
                    selectedCategory = arr[which];
                    tvSelectedCategory.setText(selectedCategory);
                    if (currentDraftQuiz != null) {
                        currentDraftQuiz.setCategory(selectedCategory);
                    }
                    dialog.dismiss();
                })
                .setNegativeButton("Đóng", null)
                .show();
    }

    /**
     * Hộp thoại Thêm / Sửa một câu hỏi (dùng chung cho cả bộ đề Thủ công và bộ đề do AI tạo).
     * Tích hợp nút "AI gợi ý đáp án & giải thích" ngay trong hộp thoại khi người dùng nhập câu hỏi.
     */
    private void showQuestionEditorDialog(Question existing, int editIndex) {
        View view = LayoutInflater.from(this).inflate(R.layout.dialog_question_editor, null);
        EditText edtQuestion = view.findViewById(R.id.edtDialogQuestionText);
        EditText edtA = view.findViewById(R.id.edtDialogOptA);
        EditText edtB = view.findViewById(R.id.edtDialogOptB);
        EditText edtC = view.findViewById(R.id.edtDialogOptC);
        EditText edtD = view.findViewById(R.id.edtDialogOptD);
        EditText edtExp = view.findViewById(R.id.edtDialogExplanation);
        ChipGroup chipCorrect = view.findViewById(R.id.chipGroupDialogCorrect);
        ChipGroup chipTime = view.findViewById(R.id.chipGroupDialogTime);
        MaterialButton btnAiSuggest = view.findViewById(R.id.btnDialogAiSuggestOptions);

        if (existing != null) {
            edtQuestion.setText(existing.getQuestionText());
            List<String> opts = existing.getOptions();
            if (opts != null) {
                if (opts.size() > 0) edtA.setText(opts.get(0));
                if (opts.size() > 1) edtB.setText(opts.get(1));
                if (opts.size() > 2) edtC.setText(opts.get(2));
                if (opts.size() > 3) edtD.setText(opts.get(3));
            }
            int c = existing.getCorrectOption();
            chipCorrect.check(c == 1 ? R.id.chipCorrectB : (c == 2 ? R.id.chipCorrectC : (c == 3 ? R.id.chipCorrectD : R.id.chipCorrectA)));
            int t = existing.getTimeLimitSec();
            chipTime.check(t <= 10 ? R.id.chipTime10 : (t <= 15 ? R.id.chipTime15 : (t <= 20 ? R.id.chipTime20 : R.id.chipTime30)));
            if (existing.getExplanation() != null) edtExp.setText(existing.getExplanation());
        }

        btnAiSuggest.setOnClickListener(v -> {
            String qPrompt = edtQuestion.getText().toString().trim();
            if (qPrompt.isEmpty()) {
                edtQuestion.setError("Nhập câu hỏi trước để AI gợi ý đáp án");
                edtQuestion.requestFocus();
                return;
            }
            if (!FirebaseRepository.getInstance().isNetworkAvailable(this)) {
                Toast.makeText(this, "Cần kết nối mạng để dùng AI gợi ý đáp án.", Toast.LENGTH_SHORT).show();
                return;
            }
            btnAiSuggest.setEnabled(false);
            btnAiSuggest.setText("AI đang tạo đáp án...");
            String prompt = "Hãy giữ nguyên câu hỏi sau và sinh 4 phương án A, B, C, D rõ ràng cùng đáp án đúng và giải thích ngắn gọn bằng tiếng Việt: " + qPrompt;
            AiGenerateRequest req = new AiGenerateRequest(prompt, 1, getSelectedManualDifficulty());
            ApiClient.getService(this).generateQuizFromText(req).enqueue(new Callback<ApiResponse<QuizSet>>() {
                @Override
                public void onResponse(@NonNull Call<ApiResponse<QuizSet>> call,
                                       @NonNull Response<ApiResponse<QuizSet>> response) {
                    if (isFinishing() || isDestroyed()) return;
                    btnAiSuggest.setEnabled(true);
                    btnAiSuggest.setText("AI gợi ý đáp án & giải thích");
                    if (response.isSuccessful() && response.body() != null
                            && response.body().isSuccess()
                            && response.body().getData() != null
                            && response.body().getData().getQuestions() != null
                            && !response.body().getData().getQuestions().isEmpty()) {
                        Question aiQ = response.body().getData().getQuestions().get(0);
                        List<String> aiOpts = aiQ.getOptions();
                        if (aiOpts != null && aiOpts.size() >= 4) {
                            edtA.setText(aiOpts.get(0));
                            edtB.setText(aiOpts.get(1));
                            edtC.setText(aiOpts.get(2));
                            edtD.setText(aiOpts.get(3));
                            int cIdx = aiQ.getCorrectOption();
                            chipCorrect.check(cIdx == 1 ? R.id.chipCorrectB
                                    : (cIdx == 2 ? R.id.chipCorrectC : (cIdx == 3 ? R.id.chipCorrectD : R.id.chipCorrectA)));
                        }
                        if (aiQ.getExplanation() != null && !aiQ.getExplanation().trim().isEmpty()) {
                            edtExp.setText(aiQ.getExplanation().trim());
                        }
                        Toast.makeText(AiGenerateActivity.this, "AI đã điền đáp án — bạn có thể sửa lại trước khi lưu.", Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(AiGenerateActivity.this, "AI chưa phản hồi đáp án, vui lòng thử lại.", Toast.LENGTH_SHORT).show();
                    }
                }

                @Override
                public void onFailure(@NonNull Call<ApiResponse<QuizSet>> call, @NonNull Throwable t) {
                    if (isFinishing() || isDestroyed()) return;
                    btnAiSuggest.setEnabled(true);
                    btnAiSuggest.setText("AI gợi ý đáp án & giải thích");
                    Toast.makeText(AiGenerateActivity.this, "Lỗi kết nối AI: " + t.getMessage(), Toast.LENGTH_SHORT).show();
                }
            });
        });

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(existing == null ? "Thêm câu hỏi mới" : "Chỉnh sửa câu hỏi")
                .setView(view)
                .setNegativeButton("Hủy", null)
                .setPositiveButton("Lưu câu hỏi", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String qText = edtQuestion.getText().toString().trim();
            String a = edtA.getText().toString().trim();
            String b = edtB.getText().toString().trim();
            String c = edtC.getText().toString().trim();
            String dOpt = edtD.getText().toString().trim();

            if (qText.isEmpty()) {
                edtQuestion.setError("Vui lòng nhập nội dung câu hỏi");
                return;
            }
            if (a.isEmpty() || b.isEmpty() || c.isEmpty() || dOpt.isEmpty()) {
                Toast.makeText(this, "Vui lòng nhập đủ 4 phương án A, B, C, D.", Toast.LENGTH_SHORT).show();
                return;
            }

            int correctId = chipCorrect.getCheckedChipId();
            int correctIdx = correctId == R.id.chipCorrectB ? 1
                    : (correctId == R.id.chipCorrectC ? 2 : (correctId == R.id.chipCorrectD ? 3 : 0));

            int timeId = chipTime.getCheckedChipId();
            int timeSec = timeId == R.id.chipTime10 ? 10
                    : (timeId == R.id.chipTime20 ? 20 : (timeId == R.id.chipTime30 ? 30 : 15));

            Question updated = new Question(
                    qText,
                    Arrays.asList(a, b, c, dOpt),
                    correctIdx,
                    edtExp.getText().toString().trim(),
                    timeSec
            );

            ensureDraftInitialized();
            List<Question> list = currentDraftQuiz.getQuestions();
            if (editIndex >= 0 && editIndex < list.size()) {
                list.set(editIndex, updated);
            } else {
                list.add(updated);
            }
            layoutDraftEditorSection.setVisibility(View.VISIBLE);
            previewAdapter.submitList(list);
            updatePreviewCountHeader();
            dialog.dismiss();
        }));
        dialog.show();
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
        if (!FirebaseRepository.getInstance().isNetworkAvailable(this)) {
            Toast.makeText(this, "Đang ngoại tuyến — hãy chuyển sang \"Tạo thủ công\" hoặc bật mạng để dùng AI.", Toast.LENGTH_LONG).show();
            return;
        }
        edtPromptTopic.setError(null);

        if (selectedFileUri != null) {
            setGeneratingState(true, "Đang đọc \"" + selectedFileName + "\" và gửi lên AI...");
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
            setGeneratingState(true, "AI đang biên soạn " + count + " câu hỏi...");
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
                            "Server trả về lỗi (HTTP " + response.code() + ").",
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
                draft.setCategory(selectedCategory);
                if (draft.getDifficulty() == null || draft.getDifficulty().isEmpty()) {
                    draft.setDifficulty(requestedDifficulty);
                }
                draft.setGeneratedBy("AI");

                currentDraftQuiz = draft;
                bindDraftPreview(draft);
                Toast.makeText(AiGenerateActivity.this,
                        "Đã sinh xong " + mutableQuestions.size() + " câu hỏi — bạn có thể bấm Sửa từng câu.",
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
        edtDraftQuizTitle.setText(draft.getTitle() != null ? draft.getTitle() : "Bộ đề Quiz Arena");
        edtDraftQuizDesc.setText(draft.getDescription() != null ? draft.getDescription() : "");
        switchDraftPublic.setChecked(true);
        tvDraftModelBadge.setText(manualMode ? "Thủ công" : "AI");

        previewAdapter.submitList(draft.getQuestions());
        updatePreviewCountHeader();

        scrollAiGenerate.post(() -> scrollAiGenerate.smoothScrollTo(0, layoutDraftEditorSection.getTop()));
    }

    private void updatePreviewCountHeader() {
        int count = (currentDraftQuiz != null && currentDraftQuiz.getQuestions() != null)
                ? currentDraftQuiz.getQuestions().size() : 0;
        tvAiPreviewResult.setText("Danh sách câu hỏi (" + count + ")");
    }

    private void saveDraftToFirestore() {
        ensureDraftInitialized();
        String editedTitle = edtDraftQuizTitle.getText().toString().trim();
        if (editedTitle.isEmpty()) {
            edtDraftQuizTitle.setError("Vui lòng nhập tiêu đề bộ đề");
            edtDraftQuizTitle.requestFocus();
            return;
        }
        if (currentDraftQuiz.getQuestions() == null || currentDraftQuiz.getQuestions().isEmpty()) {
            Toast.makeText(this, "Vui lòng thêm ít nhất 1 câu hỏi trước khi lưu.", Toast.LENGTH_SHORT).show();
            return;
        }

        String uid = SocialAuthHelper.resolvePlayerUid(this);
        currentDraftQuiz.setTitle(editedTitle);
        currentDraftQuiz.setDescription(edtDraftQuizDesc.getText().toString().trim());
        currentDraftQuiz.setCategory(selectedCategory);
        currentDraftQuiz.setDifficulty(manualMode ? getSelectedManualDifficulty() : getSelectedDifficulty());
        currentDraftQuiz.setGeneratedBy(manualMode ? "Thủ công" : "AI");
        currentDraftQuiz.setPublicQuiz(switchDraftPublic.isChecked());
        currentDraftQuiz.setCreatorUid(uid);
        currentDraftQuiz.setCreatorName(SocialAuthHelper.resolveDisplayName(this));
        currentDraftQuiz.setCreatedAt(System.currentTimeMillis());

        if (!QuizValidator.isValidQuizSet(currentDraftQuiz)) {
            Toast.makeText(this, "Bộ đề chưa hợp lệ (cần tiêu đề và câu hỏi đủ 4 đáp án).", Toast.LENGTH_LONG).show();
            return;
        }

        btnSaveQuizFirestore.setEnabled(false);
        btnSaveQuizFirestore.setText("Đang lưu bộ đề...");

        if (!FirebaseRepository.getInstance().isNetworkAvailable(this)) {
            // Cho phép lưu trực tiếp về máy khi người dùng tạo thủ công lúc tắt mạng
            offlineDbHelper.saveQuizOffline(uid, currentDraftQuiz);
            Toast.makeText(this, "Đã lưu bộ đề về máy (Offline).", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(this, QuizDetailActivity.class);
            intent.putExtra("EXTRA_QUIZ_SET", currentDraftQuiz);
            intent.putExtra(QuizDetailActivity.EXTRA_OFFLINE_MODE, true);
            startActivity(intent);
            finish();
            return;
        }

        FirebaseRepository.getInstance().saveQuizSet(this, currentDraftQuiz,
                new FirebaseRepository.DataCallback<QuizSet>() {
                    @Override
                    public void onSuccess(QuizSet savedQuiz) {
                        if (isFinishing() || isDestroyed()) return;
                        // Tự động lưu về thiết bị cho người tạo để có thể học Offline & mở phòng ngay
                        offlineDbHelper.saveQuizOffline(uid, savedQuiz);
                        FirebaseRepository.getInstance().saveUserSavedQuiz(AiGenerateActivity.this, uid, savedQuiz, null);
                        Toast.makeText(AiGenerateActivity.this,
                                "Đã lưu bộ đề lên Kho Online & máy của bạn.",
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
                        btnSaveQuizFirestore.setText("Lưu bộ đề & Mở chi tiết");
                        Toast.makeText(AiGenerateActivity.this,
                                "Lỗi lưu Cloud: " + message,
                                Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void setGeneratingState(boolean generating, String statusMessage) {
        btnGenerateQuizAi.setEnabled(!generating);
        btnSaveQuizFirestore.setEnabled(!generating);
        btnGenerateQuizAi.setText(generating ? "AI đang tạo câu hỏi..." : "Tạo câu hỏi bằng AI");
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
                if (idx >= 0) name = cursor.getString(idx);
            }
        } catch (Exception ignored) {}
        if (name == null || name.trim().isEmpty()) name = uri.getLastPathSegment();
        return (name == null || name.trim().isEmpty()) ? "tai_lieu.pdf" : name.trim();
    }

    private String resolveMimeType(Uri uri, String fileName) {
        String detected = getContentResolver().getType(uri);
        if (detected != null && !detected.trim().isEmpty()) return detected;
        if (fileName != null && fileName.toLowerCase(Locale.US).endsWith(".pdf")) return "application/pdf";
        return "text/plain";
    }

    private byte[] readBytesFromUri(Uri uri) throws IOException {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) throw new IOException("Không mở được luồng dữ liệu file.");
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int total = 0;
            int read;
            while ((read = in.read(chunk)) != -1) {
                total += read;
                if (total > MAX_UPLOAD_BYTES) throw new IOException("File vượt quá giới hạn tối đa 20MB.");
                buffer.write(chunk, 0, read);
            }
            if (total == 0) throw new IOException("File rỗng, không có nội dung.");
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

    private String getSelectedManualDifficulty() {
        ChipGroup group = findViewById(R.id.chipGroupManualDifficulty);
        int id = group.getCheckedChipId();
        if (id == R.id.chipManualEasy) return "easy";
        if (id == R.id.chipManualHard) return "hard";
        return "medium";
    }
}
