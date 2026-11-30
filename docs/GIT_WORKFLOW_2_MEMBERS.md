# Quy trình Làm việc Nhóm 2 Người trên GitHub (Zero Merge Conflict)

Tài liệu này giúp 2 thành viên làm việc song song trên cùng repository mà **không bao giờ dẫm chân lên code của nhau** và tạo lịch sử commit rõ ràng để giảng viên chấm điểm đóng góp.

---

## 1. Khởi tạo & Đẩy Khung Dùng Chung Lên GitHub (Người tạo Repo làm 1 lần)

Mở PowerShell tại thư mục gốc `FINAL_REPORT`:

```powershell
git init
git branch -M main
git add .
git commit -m "chore: initialize QuizArena AI shared scaffold (Android Core + Node Live Monitor)"
git remote add origin <URL_REPO_GITHUB_CUA_NHOM>
git push -u origin main
```

---

## 2. Chia Nhánh Làm Việc Cho Từng Thành Viên

Sau khi có nhánh `main` trên GitHub:

### Thành viên 1 (Lê Quang Huy — AI PDF, Ngân hàng Đề Firestore, Solo & SQLite Offline)
```powershell
git checkout main
git pull origin main
git checkout -b feat/member1-ai-quiz-offline
```
**Các file thuộc quyền sở hữu của Thành viên 1:**
* `backend/src/services/geminiService.js`
* `backend/src/routes/aiRoutes.js`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/quiz/MainActivity.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/quiz/AiGenerateActivity.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/quiz/QuizDetailActivity.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/quiz/SoloQuizActivity.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/localdb/OfflineQuizDbHelper.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/utils/QuizExportUtils.java`
* Các file layout XML bắt đầu bằng: `activity_main.xml`, `activity_ai_generate.xml`, `activity_quiz_detail.xml`, `activity_solo_quiz.xml`, `item_quiz_set.xml`, `item_question_preview.xml`.

---

### Thành viên 2 (Nguyễn Thái Hùng — Login Google/Facebook, Phòng Đấu PIN 6 Số & Lịch sử)
```powershell
git clone <URL_REPO_GITHUB_CUA_NHOM>
cd <TEN_REPO>
git checkout -b feat/member2-auth-realtime-arena
```
**Các file thuộc quyền sở hữu của Thành viên 2 (Nguyễn Thái Hùng):**
* `backend/src/socket/arenaSocket.js`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/auth/SocialAuthHelper.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/auth/LoginActivity.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/auth/RegisterActivity.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/arena/LobbyActivity.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/arena/LiveMatchActivity.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/arena/MatchResultActivity.java`
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/arena/HistoryActivity.java`
* Các file layout XML bắt đầu bằng: `activity_login.xml`, `activity_register.xml`, `activity_lobby.xml`, `activity_live_match.xml`, `activity_match_result.xml`, `activity_history.xml`, `item_lobby_player.xml`, `item_leaderboard.xml`.

---

## 3. Ba Nguyên Tắc Vàng Tránh Xung Đột (Merge Conflict)

1. **Không tự ý đổi tên thuộc tính trong `model/*` hoặc `SocketEvents.java`:** Nếu cần thêm trường mới vào Model dùng chung, nhắn cho người kia biết và tạo 1 Pull Request nhỏ vào `main` trước.
2. **Test độc lập bằng `DevHubActivity`:** Tất cả các `Activity` đã được khai báo sẵn trong `AndroidManifest.xml` ngay từ bản khung. Bạn chỉ việc mở app vào `DevHubActivity` rồi bấm nút mở thẳng màn hình mình đang code.
3. **Khi ghép bài cuối kỳ:** Chỉnh `LAUNCHER` trong `AndroidManifest.xml` từ `.ui.DevHubActivity` sang `.ui.auth.LoginActivity` là ứng dụng chạy luồng hoàn chỉnh từ Đăng nhập -> Trang chủ -> Tạo đề / Thi đấu!
