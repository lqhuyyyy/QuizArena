# QuizArena AI — Đấu trường Trắc nghiệm AI & Thi đấu Thời gian thực

> **Đồ án cuối kỳ môn Phát triển ứng dụng trên thiết bị di động (`NT118`)**  
> **Package Android:** `com.nt118.quizarena` | **Kiến trúc:** Android Native (Java + XML Material 3) + Firebase (Auth & Cloud Firestore) + Node.js (Express + Socket.IO + Gemini AI)

---

## 1. Kiến trúc Hệ thống

* **Android Client (`QuizArenaAndroid/`):**
  * Giao diện **Material Design 3** (hỗ trợ Dark Mode qua `SharedPreferences`).
  * **Firebase SDK (`FirebaseAuth` + `FirebaseFirestore`):** Đăng nhập Email/Password, **Google Sign-In**, **Facebook Login** và quản lý dữ liệu đám mây (`users`, `quiz_sets`, `attempts`). Tự động chuyển sang chế độ dữ liệu mẫu cục bộ nếu máy chưa chép `google-services.json`.
  * **SQLite (`OfflineQuizDbHelper`) & App-specific Storage (`QuizExportUtils`):** Lưu bộ đề làm bài Offline không cần mạng và xuất phiếu điểm `.txt`.
  * **Retrofit 2 + Socket.IO Client:** Gọi Backend xử lý AI đọc file PDF và đồng bộ phòng thi đấu mã PIN 6 số theo thời gian thực.
* **Backend & Live Monitor (`backend/`):**
  * Giao diện trực quan **Live Server Monitor** tại `http://localhost:3000` (theo dõi trạng thái Gemini AI, danh sách phòng đấu PIN đang mở và luồng gói tin WebSocket trực tiếp).
  * Tích hợp **Google Gemini API (`@google/genai` - `gemini-4-hydrogen`)** đọc trực tiếp file PDF bài giảng sinh đề JSON Schema chuẩn và nhận xét lỗ hổng kiến thức.

### Sơ đồ kiến trúc

```mermaid
flowchart LR
    subgraph Android["Android Client · Java 11 + XML (Material 3)"]
        UI["14 Activities · 24 Layouts<br/>Auth · Quiz · Search · ArenaHub · Profile"]
        THEME["Theme & Audio<br/>5 Themes · TTS · BGM · SFX"]
        AUTH["Firebase Auth<br/>Email · Google · Facebook"]
        REPO["FirebaseRepository"]
        SQLITE[("SQLite v3<br/>QuizArenaOffline.db")]
        RESTCLIENT["Retrofit 2.9 + OkHttp 4.12"]
        SOCKETCLIENT["Socket.IO Client 2.1.1"]

        UI --> THEME
        UI --> AUTH
        UI --> REPO
        REPO <--> SQLITE
        UI --> RESTCLIENT
        UI <--> SOCKETCLIENT
    end

    subgraph Backend["Backend Node.js (Render) · Express 4.21 + Socket.IO 4.8"]
        EXPRESS["Express REST API<br/>/api/health · /api/ai · Multer (20 MB)"]
        ADMINAPI["Admin API & Auth<br/>/api/admin/* · HMAC-SHA256 (12h)"]
        ARENA["Arena Socket Service<br/>PIN 6 số · Đổi đề · Chấm điểm"]
        MONITOR["Namespace /monitor<br/>Live Server Monitor (/)"]

        EXPRESS -. "trạng thái phòng" .-> MONITOR
        ARENA -. "sự kiện & log" .-> MONITOR
    end

    subgraph WebAdmin["Web Admin Dashboard (/admin)"]
        ADMINUI["KPI · CRUD User/Đề<br/>Đóng phòng · Audit Log · CSV"]
    end

    subgraph External["Dịch vụ Đám mây"]
        GEMINI["Gemini AI API<br/>@google/genai 3.5.0<br/>(gemini-4-hydrogen -> fallback)"]
        FIREBASE[("Firebase Cloud<br/>Auth & Cloud Firestore<br/>users · saved_quizzes · quiz_sets<br/>attempts · admin_audit_logs")]
    end

    RESTCLIENT <--> |"REST / Multipart"| EXPRESS
    SOCKETCLIENT <--> |"WebSocket"| ARENA
    EXPRESS <--> |"JSON API"| GEMINI
    ADMINAPI <--> |"firebase-admin 14.7"| FIREBASE
    ADMINUI <--> |"Bearer Token"| ADMINAPI
    AUTH -.-> |"Xác thực"| FIREBASE
    REPO <-.-> |"Security Rules"| FIREBASE
```

Ứng dụng Android (`14 Activities`, `24 layouts`) kết nối trực tiếp **Firebase** cho xác thực và dữ liệu đám mây, đồng thời lưu bản sao bộ đề vào **SQLite v3** để học offline. **Backend Node.js** (triển khai trên **Render**) xử lý tạo đề AI qua **Gemini API**, điều phối phòng đấu mã PIN 6 số qua **Socket.IO**, phát dữ liệu giám sát qua namespace `/monitor` và phục vụ **Web Admin Dashboard (`/admin`)** thông qua `firebase-admin`.

---

## 2. Cấu trúc thư mục (Directory Structure)

```text
QuizArena/
├── QuizArenaAndroid/                         # Ứng dụng Android Native (Java + XML)
│   ├── app/
│   │   └── src/
│   │       ├── main/
│   │       │   ├── java/com/nt118/quizarena/
│   │       │   │   ├── api/                  # Retrofit REST API
│   │       │   │   ├── auth/                 # Xác thực Google/Facebook/Firebase
│   │       │   │   ├── data/                 # FirebaseRepository
│   │       │   │   ├── localdb/              # SQLite lưu đề Offline
│   │       │   │   ├── model/                # Model dữ liệu và API
│   │       │   │   ├── network/              # Socket.IO và sự kiện phòng đấu
│   │       │   │   ├── ui/
│   │       │   │   │   ├── arena/            # Lobby, thi đấu, kết quả, lịch sử
│   │       │   │   │   ├── auth/             # Đăng nhập và đăng ký
│   │       │   │   │   └── quiz/             # Trang chủ, tạo đề, làm quiz
│   │       │   │   ├── utils/                # Session, tính điểm, kiểm tra dữ liệu
│   │       │   │   └── QuizArenaApp.java
│   │       │   ├── res/
│   │       │   │   ├── drawable/             # Icon và hình ảnh
│   │       │   │   ├── layout/               # Giao diện XML các màn hình
│   │       │   │   └── values/               # Màu sắc, chuỗi, theme
│   │       │   └── AndroidManifest.xml
│   │       ├── test/                          # Unit test JUnit
│   │       └── androidTest/                   # Kiểm thử trên emulator
│   ├── gradle/                                # Gradle Wrapper và version catalog
│   ├── build.gradle.kts
│   └── settings.gradle.kts
├── backend/
│   ├── src/
│   │   ├── monitor/                           # Live Server Monitor
│   │   ├── routes/                            # REST routes, gồm API AI
│   │   ├── services/                          # Gemini AI và xử lý sinh đề
│   │   ├── socket/                            # Socket.IO phòng đấu realtime
│   │   └── server.js                          # Khởi tạo Express và Socket.IO
│   ├── public/                                # Giao diện Web Monitor
│   ├── tests/                                 # Smoke test backend
│   ├── uploads/                               # Thư mục nhận file tải lên
│   ├── .env.example                           # Mẫu cấu hình biến môi trường
│   ├── package.json
│   └── package-lock.json
├── docs/
│   ├── stitch_designs/                        # Thiết kế 9 màn hình UI/UX
│   ├── FIREBASE_GOOGLE_FACEBOOK_SETUP.md      # Hướng dẫn cấu hình đăng nhập
│   ├── GIT_WORKFLOW_2_MEMBERS.md              # Quy trình làm việc nhóm
│   └── QuizArena_Postman_Collection.json      # Bộ request kiểm tra REST API
├── scripts/
│   └── Start-QuizArena-Dev.bat                # Chạy backend và cấu hình ADB
└── README.md                                  # Tài liệu dự án
```

---

## 3. Hướng dẫn Chạy Nhanh Sau Khi `git clone`

### Bước 1: Cài đặt và chạy Backend + Kết nối LDPlayer
```powershell
cd backend
Copy-Item .env.example .env
npm install
```
Sau đó nhấp đúp chạy file **`scripts\Start-QuizArena-Dev.bat`** (tự động kết nối ADB cho cả 2 cửa sổ LDPlayer `5555` & `5557`, thiết lập `adb reverse tcp:3000 tcp:3000` và mở trang Monitor `http://localhost:3000`).

### Bước 2: Mở App Android
1. Mở **Android Studio** -> **Open** -> chọn thư mục `QuizArenaAndroid`.
2. Đợi Gradle sync xong -> bấm **Run (`Shift + F10`)** lên máy ảo **LDPlayer**.
3. App khởi động tại **`LoginActivity`**. Để mở Hub phát triển và chuyển nhanh tài khoản test `sv1`/`sv2`, chạy lệnh `adb shell am start -n com.nt118.quizarena/.ui.DevHubActivity` trên thiết bị đã kết nối.

---

## 4. Phân công Nhóm 2 Thành Viên (Zero Merge Conflict)

Xem quy trình làm việc nhánh Git chi tiết tại [`docs/GIT_WORKFLOW_2_MEMBERS.md`](docs/GIT_WORKFLOW_2_MEMBERS.md), trọn bộ **9 màn hình thiết kế UI/UX (Google Stitch)** tại [`docs/stitch_designs/README.md`](docs/stitch_designs/README.md) và hướng dẫn gắn khóa Firebase/Google/Facebook tại [`docs/FIREBASE_GOOGLE_FACEBOOK_SETUP.md`](docs/FIREBASE_GOOGLE_FACEBOOK_SETUP.md).

| Phân hệ | Người phụ trách | Các file làm việc chính (Không đụng độ nhau) |
| :--- | :--- | :--- |
| **Tầng Core Dùng Chung** | Đã hoàn thiện sẵn trên `main` | `model/*`, `api/*`, `network/*`, `data/FirebaseRepository.java`, `utils/SessionManager.java`, `utils/ScoreCalculator.java`, `ui/DevHubActivity.java`, `backend/src/server.js`, `backend/public/index.html` |
| **Phần 1 (`feat/member1-ai-quiz-offline`)** | **Thành viên 1 (Lê Quang Huy)** | • **Android:** `ui/quiz/MainActivity.java`, `ui/quiz/AiGenerateActivity.java`, `ui/quiz/QuizDetailActivity.java`, `ui/quiz/SoloQuizActivity.java`, `localdb/OfflineQuizDbHelper.java`, `utils/QuizExportUtils.java`<br>• **Backend:** `src/routes/aiRoutes.js`, `src/services/geminiService.js` |
| **Phần 2 (`feat/member2-auth-realtime-arena`)** | **Thành viên 2 (Nguyễn Thái Hùng)** | • **Android:** `ui/auth/LoginActivity.java`, `ui/auth/RegisterActivity.java`, `auth/SocialAuthHelper.java`, `ui/arena/LobbyActivity.java`, `ui/arena/LiveMatchActivity.java`, `ui/arena/MatchResultActivity.java`, `ui/arena/HistoryActivity.java`<br>• **Backend:** `src/socket/arenaSocket.js` |

---

## 5. Chạy Kiểm thử Tự động (Testing)

* **Kiểm thử Backend API & WebSocket:**
  ```powershell
  cd backend
  npm test
  ```
* **Kiểm thử Unit Test Android (JUnit 4):**
  ```powershell
  cd QuizArenaAndroid
  .\gradlew.bat testDebugUnitTest
  ```
* **Kiểm thử Postman:** Import file [`docs/QuizArena_Postman_Collection.json`](docs/QuizArena_Postman_Collection.json) vào Postman.
