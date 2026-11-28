@echo off
chcp 65001 >NUL
echo ==============================================================
echo   KHOI DONG MOI TRUONG QUIZ ARENA AI (BACKEND + 2 LDPLAYER)
echo ==============================================================
echo.

set "ADB_EXE=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"

if exist "%ADB_EXE%" (
    echo [1/3] Dang ket noi ADB toi LDPlayer #1 [5555] va LDPlayer #2 [5557]...
    "%ADB_EXE%" connect 127.0.0.1:5555 >NUL 2>&1
    "%ADB_EXE%" connect 127.0.0.1:5557 >NUL 2>&1

    for /f "skip=1 tokens=1,2" %%a in ('"%ADB_EXE%" devices') do (
        if "%%b"=="device" (
            echo       + Thiet lap adb reverse tcp:3000 cho thiet bi: %%a
            "%ADB_EXE%" -s %%a reverse tcp:3000 tcp:3000 >NUL 2>&1
        )
    )
    echo       Hoan tat cau hinh mang ADB! App Android goi thang http://127.0.0.1:3000/
) else (
    echo [1/3] Khong tim thay adb.exe tai %ADB_EXE%. Bo qua buoc adb reverse.
)

echo.
echo [2/3] Mo giao dien Live Server Monitor tren trinh duyet...
start "" "http://localhost:3000"

echo.
echo [3/3] Khoi chay QuizArena Node.js Server tai cong 3000...
cd /d "%~dp0..\backend"
if not exist ".env" (
    copy /Y ".env.example" ".env" >NUL
    echo       Da tao file backend\.env tu .env.example.
)
if not exist "node_modules" (
    echo       Dang cai dat thu vien npm lan dau...
    call npm install
)
call npm start
pause
