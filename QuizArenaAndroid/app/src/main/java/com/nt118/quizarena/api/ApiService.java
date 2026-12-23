package com.nt118.quizarena.api;

import com.nt118.quizarena.model.AiFeedbackRequest;
import com.nt118.quizarena.model.AiFeedbackResponse;
import com.nt118.quizarena.model.AiFlashcardsResponse;
import com.nt118.quizarena.model.AiGenerateRequest;
import com.nt118.quizarena.model.ApiResponse;
import com.nt118.quizarena.model.QuizSet;
import com.nt118.quizarena.model.ServerHealth;

import okhttp3.MultipartBody;
import okhttp3.RequestBody;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Multipart;
import retrofit2.http.POST;
import retrofit2.http.Part;

/**
 * Tầng Core Dùng Chung: Giao diện các API gọi sang Node.js Backend.
 */
public interface ApiService {

    @GET("api/health")
    Call<ServerHealth> checkHealth();

    // 1. Sinh đề đa định dạng (+ Flashcard ôn tập kiến thức) từ nội dung văn bản / chủ đề (JSON)
    @POST("api/ai/generate-quiz")
    Call<ApiResponse<QuizSet>> generateQuizFromText(@Body AiGenerateRequest request);

    // 2. Sinh đề đa định dạng (+ Flashcard ôn tập kiến thức) từ file PDF / TXT (Multipart)
    @Multipart
    @POST("api/ai/generate-quiz")
    Call<ApiResponse<QuizSet>> generateQuizFromFile(
            @Part MultipartBody.Part document,
            @Part("rawText") RequestBody rawText,
            @Part("count") RequestBody count,
            @Part("difficulty") RequestBody difficulty,
            @Part("questionFormat") RequestBody questionFormat,
            @Part("includeFlashcards") RequestBody includeFlashcards
    );

    // 3. Sinh riêng bộ Flashcard ôn tập kiến thức từ nội dung văn bản (JSON)
    @POST("api/ai/generate-flashcards")
    Call<ApiResponse<AiFlashcardsResponse>> generateFlashcardsFromText(@Body AiGenerateRequest request);

    // 4. Sinh riêng bộ Flashcard ôn tập kiến thức từ file PDF / TXT (Multipart)
    @Multipart
    @POST("api/ai/generate-flashcards")
    Call<ApiResponse<AiFlashcardsResponse>> generateFlashcardsFromFile(
            @Part MultipartBody.Part document,
            @Part("rawText") RequestBody rawText,
            @Part("count") RequestBody count
    );

    // 5. Nhận xét kết quả học tập bằng AI sau bài làm
    @POST("api/ai/study-feedback")
    Call<ApiResponse<AiFeedbackResponse>> requestStudyFeedback(@Body AiFeedbackRequest request);
}
