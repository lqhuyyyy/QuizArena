# Tổng hợp các thay đổi, sửa lỗi và bổ sung — Phân hệ Thành viên 2 (Nguyễn Thái Hùng)

> **Nhánh làm việc:** `feat/member2-auth-realtime-arena`  
> **Phạm vi:** Xác thực (Email / Google / Facebook qua Firebase) & Đấu trường Real-time PIN 6 số (Android + Node.js Socket.IO)

---

## 1. Các file tạo mới

### Backend Tests
* `backend/tests/arenaSocket.test.js`
  * Bổ sung test tự động kiểm tra luồng đấu trường đầy đủ: `create_room` -> `join_room` -> `start_match` -> `new_question` -> ngắt kết nối & reconnect giữa trận (`reconnected: true`) -> `submit_answer` (kiểm tra điểm đúng `>= 500`, sai `= 0`) -> `question_result` -> `match_finished`.

### Android Drawables (`QuizArenaAndroid/app/src/main/res/drawable/`)
* `bg_arena_pin_gradient.xml` — Nền gradient Indigo–Cyan bo góc 20dp cho thẻ mã PIN phòng chờ và cột Quán quân.
* `bg_badge_soft_indigo.xml` — Nền pill màu indigo nhạt cho nhãn thông tin / bộ đếm.
* `bg_badge_soft_teal.xml` — Nền pill màu cyan nhạt cho trạng thái WebSocket / Sẵn sàng / PIN.
* `bg_badge_soft_amber.xml` — Nền pill màu hổ phách nhạt cho badge `Chủ phòng` / `Chuỗi` / chế độ Đấu trường.
* `bg_circle_avatar.xml` — Nền tròn hiển thị chữ cái đầu tên người chơi.

### Android Layout Items (`QuizArenaAndroid/app/src/main/res/layout/`)
* `item_lobby_player.xml` — Giao diện từng dòng người chơi trong phòng chờ (avatar chữ cái, tên, vai trò, badge `Chủ phòng`, trạng thái `Sẵn sàng`).
* `item_leaderboard.xml` — Giao diện từng dòng bảng xếp hạng dùng chung cho `LiveMatchActivity` và `MatchResultActivity` (huy hiệu thứ hạng, tên, số câu đúng, điểm).
* `item_history_attempt.xml` — Giao diện thẻ lịch sử làm bài / thi đấu trong `HistoryActivity` (badge chế độ, ngày giờ, tên đề, điểm, độ chính xác, nhận xét / xếp hạng).

### Android RecyclerView Adapters (`QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/arena/`)
* `LobbyPlayerAdapter.java` — Bind danh sách `RoomPlayer` vào `item_lobby_player.xml`, đánh dấu `(Bạn)` cho người dùng hiện tại và badge `Chủ phòng`.
* `LeaderboardAdapter.java` — Parse `JSONArray` bảng xếp hạng từ Socket.IO và bind vào `item_leaderboard.xml`, tô màu huy hiệu Top 1/2/3 và làm nổi bật thẻ của người chơi hiện tại.
* `HistoryAdapter.java` — Bind danh sách `QuizAttempt` vào `item_history_attempt.xml`, phân loại màu badge theo `ARENA` / `SOLO` / `OFFLINE`, tính phần trăm câu đúng và hiển thị `aiFeedback`.

---

## 2. Các file đã sửa lỗi logic và nâng cấp

### Backend (`backend/src/socket/arenaSocket.js`)
* **Đồng bộ công thức tính điểm với `ScoreCalculator.java`:** Trong sự kiện `submit_answer`, chặn `elapsedMs` trong `[0, timeLimitMs]` và đảm bảo đáp án đúng trước khi hết giờ luôn đạt tối thiểu `500` điểm (`Math.max(500, ...)`).
* **Hỗ trợ reconnect / chống trùng người chơi trong `join_room` và `removePlayerFromRoom`:**
  * Khi người chơi bị rớt mạng (`disconnect`) lúc phòng đang `IN_PROGRESS`, server giữ lại hồ sơ/điểm và đánh dấu `disconnected = true` thay vì xóa khỏi `room.players` (chỉ xóa phòng khi tất cả người chơi đều mất kết nối).
  * Khi người chơi gọi `join_room` lại với cùng `userId`, server đặt `disconnected = false`, chuyển dữ liệu sang `socket.id` mới (bao gồm `hostSocketId` và `answers` nếu có), phát `room_updated` và gửi lại `new_question` hiện tại nếu trận đang diễn ra.

### Xác thực & Hồ sơ người dùng (`auth/` & `ui/auth/`)
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/auth/SocialAuthHelper.java`
  * **Sửa lỗi ghi đè `totalScore = 0` khi đăng nhập lại:** Tách `saveProfile(context, profile, isNewUser, callback)`; khi đăng nhập lại (`isNewUser = false`), dùng `mergeExistingUserProfile` với `SetOptions.merge()` để giữ nguyên `totalScore` trên Firestore (chỉ gán `totalScore = 0` nếu document chưa tồn tại).
  * **Cập nhật `displayName` cho `FirebaseUser`:** Gọi `UserProfileChangeRequest` khi đăng ký Email thành công.
  * **Bổ sung các hàm tiện ích dùng chung:**
    * `incrementUserTotalScore(context, userUid, deltaScore)` — Cộng dồn `totalScore` bằng `FieldValue.increment` (bỏ qua tài khoản `mock_` / `guest_`).
    * `resolvePlayerUid(context)` — Lấy UID người dùng hiện tại hoặc tạo/lưu mã khách riêng cho từng thiết bị (`guest_<8chars>` trong `SharedPreferences("quizarena_guest_prefs")`), khắc phục lỗi trùng `"guest_uid"` giữa nhiều máy test.
    * `resolveDisplayName(context)` — Lấy tên hiển thị nhất quán cho các màn hình đấu trường.
    * `signOut(context)` — Xóa session cục bộ, đăng xuất `FirebaseAuth` và `LoginManager` (khi Facebook SDK đã khởi tạo).
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/auth/LoginActivity.java` & `res/layout/activity_login.xml`
  * Nâng cấp UI Material 3 (`MaterialCardView`, `TextInputLayout` có `password_toggle`, logo app, badge trạng thái, divider, giữ nguyên ID cho `LoginActivityUiTest`).
  * Bổ sung xử lý checkbox **Ghi nhớ đăng nhập** (`cbRememberLogin`) lưu trạng thái qua `SharedPreferences("quizarena_login_prefs")`.
  * Bổ sung tính năng **Quên mật khẩu?** (`tvForgotPassword`) mở hộp thoại nhập email và gọi `FirebaseAuth.getInstance().sendPasswordResetEmail(...)`.
  * Bổ sung kiểm tra `result == null || result.getAccessToken() == null` trong callback Facebook Login.
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/auth/RegisterActivity.java` & `res/layout/activity_register.xml`
  * Nâng cấp UI Material 3 với `TextInputLayout`, thêm `regProgressBar` và nút quay lại Đăng nhập (`btnBackToLogin`).
  * Khóa nút khi đang gửi yêu cầu đăng ký để tránh bấm đúp, kiểm tra `isFinishing() || isDestroyed()` trong callback và xóa back stack khi vào `MainActivity`.

### Màn hình Đấu trường & Lịch sử (`ui/arena/` & `res/layout/`)
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/arena/LobbyActivity.java` & `res/layout/activity_lobby.xml`
  * Nâng cấp giao diện với thẻ PIN gradient, nút **Sao chép mã PIN** (`ClipboardManager`), nút **Thoát** (`btnLobbyLeave`), badge trạng thái WebSocket (`Socket.EVENT_CONNECT` / `Socket.EVENT_DISCONNECT`), thẻ thông tin bộ đề và `RecyclerView` (`rvLobbyPlayers` + `LobbyPlayerAdapter`).
  * Dùng `SocialAuthHelper.resolvePlayerUid` / `resolveDisplayName` và truyền `EXTRA_PLAYER_USER_ID` sang `LiveMatchActivity`.
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/arena/LiveMatchActivity.java` & `res/layout/activity_live_match.xml`
  * Nâng cấp giao diện với nút **Thoát** (kèm hộp thoại xác nhận), badge PIN, tiến độ câu, badge **Chuỗi thắng** (`tvMatchStreak`), `LinearProgressIndicator` bo góc và `RecyclerView` bảng xếp hạng tạm thời (`rvMatchLeaderboard` + `LeaderboardAdapter`).
  * Tô màu đáp án trực quan khi có `question_result`: đúng tô xanh (`arena_success`, `✓`), chọn sai tô đỏ (`arena_danger`, `✕`).
  * **Sửa lỗi lệch đồng hồ Client–Server:** Tính thời gian còn lại dựa trên `deadlineAt - serverTime` neo theo đồng hồ cục bộ (`currentLocalDeadlineAt`).
  * **Giữ trạng thái khi xoay màn hình:** Lưu/khôi phục câu hỏi hiện tại, deadline cục bộ, đáp án đã chọn, chuỗi thắng và kết quả câu qua `onSaveInstanceState`.
  * Truyền `EXTRA_PLAYER_USER_ID` sang `MatchResultActivity`.
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/arena/MatchResultActivity.java` & `res/layout/activity_match_result.xml`
  * Nâng cấp giao diện với khối **Podium Top 3** (`#1`, `#2`, `#3`), card **Thành tích cá nhân** (thứ hạng, tổng điểm, tỷ lệ đúng), `RecyclerView` bảng xếp hạng (`rvResultLeaderboard` + `LeaderboardAdapter`).
  * Bổ sung 2 nút điều hướng còn thiếu: **Xem Lịch Sử** (`btnResultHistory`) và **Về Trang Chủ** (`btnResultHome`).
  * Cộng dồn điểm trận đấu vào `totalScore` trên Firestore qua `SocialAuthHelper.incrementUserTotalScore(...)` sau khi lưu `QuizAttempt` thành công, đồng thời giữ `tvResultSaveStatus` qua `onSaveInstanceState`.
* `QuizArenaAndroid/app/src/main/java/com/nt118/quizarena/ui/arena/HistoryActivity.java` & `res/layout/activity_history.xml`
  * Nâng cấp giao diện với nút **Quay lại**, nút **Làm mới**, 3 thẻ thống kê tổng hợp (Tổng lượt đấu, Độ chính xác, Tổng điểm), `ChipGroup` lọc **Tất cả / Đấu trường PIN / Tự luyện Solo** và `RecyclerView` (`rvHistoryAttempts` + `HistoryAdapter`).

---

## 3. Kết quả kiểm tra đã chạy

| Hạng mục kiểm tra | Lệnh thực thi | Kết quả |
| :--- | :--- | :--- |
| Kiểm tra cú pháp XML (`layout/*.xml`, `drawable/*.xml`) | Parse XML toàn bộ 20 file | Thành công (exit code `0`) |
| Kiểm tra Backend API & Socket.IO | `cd backend; node --test tests/*.test.js` | **2/2 test pass** (`smoke.test.js`, `arenaSocket.test.js`) |
| Biên dịch & Unit Test Android | `$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"; .\gradlew.bat testDebugUnitTest` | **`BUILD SUCCESSFUL`** (13s) |
| Biên dịch Android Instrumented Test | `.\gradlew.bat compileDebugAndroidTestJavaWithJavac` | **`BUILD SUCCESSFUL`** (5s) |

---

## 4. Việc cần thực hiện tiếp theo trên thiết bị thực / nhóm
1. Cài đặt và chạy thử thực tế trên **2 máy ảo LDPlayer** (kiểm tra giao diện 5 màn hình, luồng tạo/vào phòng PIN 6 số, reconnect và hiển thị Podium/Lịch sử).
2. Xác nhận **SHA-1 debug** (trên Firebase Console) và **Facebook Key Hash** (trên Meta for Developers) cho cả 2 máy thành viên nếu kiểm thử Google/Facebook Sign-In trên máy còn lại.
3. Merge nhánh `feat/member2-auth-realtime-arena` vào `main` sau khi đồng đội hoàn thiện phân hệ Thành viên 1.
