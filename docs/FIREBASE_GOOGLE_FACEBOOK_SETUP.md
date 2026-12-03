# Hướng dẫn Cấu hình Firebase, Google Sign-In & Facebook Login

> **Lưu ý quan trọng:** Khung dự án `QuizArenaAndroid` đã được thiết kế cơ chế **Tự động Nhận diện Cấu hình**.  
> Ngay cả khi bạn **chưa thực hiện** các bước dưới đây, project vẫn **build APK xanh 100%** và chạy mượt trên LDPlayer ở chế độ dữ liệu mẫu cục bộ (`Fallback Mode`). Khi muốn kết nối Cloud thật, làm theo đúng 4 bước dưới đây.

---

## Thông số Chứng chỉ Debug (`debug.keystore`) Trích xuất Sẵn Trên Máy

Khi khai báo ứng dụng trên Firebase Console và Meta for Developers, hãy điền các thông số sau:

* **Application ID (Package Name):** `com.nt118.quizarena`
* **Debug SHA-1 (Máy Lê Quang Huy):**
  ```text
  A9:9A:9B:18:7C:B9:21:E0:C1:DC:1F:85:86:5A:60:89:BE:CE:3D:0F
  ```
* **Debug SHA-256 (Máy Lê Quang Huy):**
  ```text
  25:63:8B:63:BA:A9:CB:6C:C0:82:F1:C8:3C:26:80:4F:CF:D9:4D:25:A5:FB:FF:79:E2:C1:4D:B8:E3:04:DC:B9
  ```
* **Facebook Key Hash (Base64 từ SHA-1 trên):**
  ```text
  qZqbGHy5IeDB3B+Fhlpgib7OPQ8=
  ```

> **Dành cho máy của Thành viên 2 (Nguyễn Thái Hùng):** Vì mỗi máy tính có 1 file `%USERPROFILE%\.android\debug.keystore` riêng, Nguyễn Thái Hùng chỉ cần chạy lệnh dưới đây trong PowerShell rồi gửi mã `SHA1` cho chủ Project Firebase thêm vào mục **Add fingerprint** (Firebase cho phép thêm nhiều mã SHA-1 cho các thành viên trong cùng 1 nhóm!):
> ```powershell
> & "C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe" -list -v -keystore "$env:USERPROFILE\.android\debug.keystore" -alias androiddebugkey -storepass android -keypass android | Select-String "SHA1:|SHA256:"
> ```

---

## Bước 1: Tạo Project Firebase & Tải `google-services.json`

1. Truy cập [Firebase Console](https://console.firebase.google.com/) -> **Create a project** -> đặt tên `QuizArena-NT118`.
2. Bấm biểu tượng **Android** để thêm ứng dụng:
   * **Android package name:** `com.nt118.quizarena`
   * **Debug signing certificate SHA-1:** Dán mã `SHA-1` ở trên vào.
3. Tải file **`google-services.json`** về và đặt đúng vào đường dẫn:
   ```text
   QuizArenaAndroid/app/google-services.json
   ```
   *(File `app/build.gradle.kts` sẽ tự động phát hiện `google-services.json` và kích hoạt plugin Google Services ngay khi bạn bấm Sync Gradle!).*

---

## Bước 2: Bật Cloud Firestore (Quản lý Dữ liệu Đám mây)

1. Trên menu trái Firebase Console -> **Build** -> **Firestore Database** -> **Create database**.
2. Chọn vị trí `asia-southeast1 (Singapore)` -> Chọn **Start in test mode** (phục vụ phát triển đồ án).
3. Hệ thống `FirebaseRepository.java` sẽ tự động tạo và đồng bộ 3 collection:
   * `users` (hồ sơ người dùng & điểm tích lũy)
   * `quiz_sets` (ngân hàng đề trắc nghiệm kèm mảng câu hỏi)
   * `attempts` (lịch sử làm bài Solo & kết quả thi đấu phòng)

---

## Bước 3: Bật Đăng nhập Email/Password & Google Sign-In

1. Trên Firebase Console -> **Build** -> **Authentication** -> **Get started** -> tab **Sign-in method**:
   * Bật **Email/Password** -> Save.
   * Bật **Google** -> chọn email hỗ trợ dự án -> Save.
2. Thêm SHA-1 debug của từng máy Android Studio/LDPlayer dùng để thử nghiệm vào phần fingerprints của app Android trong Firebase. SHA-1 của máy khác không thay cho SHA-1 máy bạn.
3. Tải lại `google-services.json` sau khi bật Google và đặt vào `QuizArenaAndroid/app/google-services.json`.
4. Lấy **Web client ID** (dạng `xxxx.apps.googleusercontent.com`, loại Web application, không phải Android client ID) và điền vào khóa `google_web_client_id` trong `QuizArenaAndroid/app/src/main/res/values/strings.xml`.

App dùng Android Credential Manager để lấy Google ID token, sau đó đổi token lấy Firebase credential. Nếu provider chưa được bật hoặc chưa có `google-services.json`, nút đăng nhập sẽ báo thiếu cấu hình thay vì tạo tài khoản mẫu.

---

## Bước 4: Cấu hình Facebook Login

1. Truy cập [Meta for Developers](https://developers.facebook.com/apps/) -> **Create App** -> Chọn **Authenticate and request data from users with Facebook Login**.
2. Vào **App Settings -> Basic**, lấy `App ID` và `App Secret`:
   * Quay lại **Firebase Console -> Authentication -> Sign-in method -> Add new provider -> Facebook**: Bật lên, điền `App ID` và `App Secret`, đồng thời copy dòng **OAuth redirect URI** của Firebase dán ngược lại vào mục *Valid OAuth Redirect URIs* trên Facebook Developer.
3. Trong mục **Quickstart -> Android** trên Facebook Developer:
   * Package Name: `com.nt118.quizarena`
   * Default Activity Class Name: `com.nt118.quizarena.ui.auth.LoginActivity`
   * Key Hashes: thêm key hash tương ứng với debug keystore của mỗi máy; giá trị mẫu phía trên chỉ đúng với máy Lê Quang Huy.
4. Mở `QuizArenaAndroid/app/src/main/res/values/strings.xml`, điền `facebook_app_id`, `facebook_client_token` và `fb_login_protocol_scheme` (`fb` + App ID).
5. Khi hoàn tất, đăng nhập Facebook sẽ lấy quyền `email` và `public_profile`, gửi access token sang Firebase Authentication rồi lưu hồ sơ người dùng.

---

## Bước 5: Cấu hình Khóa Gemini AI cho Backend

1. Lấy API Key miễn phí tại [Google AI Studio](https://aistudio.google.com/apikey).
2. Mở file `backend/.env` (tạo từ `backend/.env.example`) và điền:
   ```env
   GEMINI_API_KEY=AIzaSy...
   ```
