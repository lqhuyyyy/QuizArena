# Ghi chú sửa lỗi sau rà soát app

Ngày: 17/12/2026

## Đã sửa

- **Socket đấu trường:** listener được gỡ đúng theo từng Activity. Khi Lobby chuyển sang màn trận, phần dọn dẹp Lobby không còn xóa nhầm listener reconnect của LiveMatch; đồng thời tránh đăng ký lặp khi kết nối ban đầu hoàn tất đúng lúc Activity mở.
- **Khôi phục trận khi mạng chập chờn:** LiveMatch gửi yêu cầu vào lại phòng khi Socket.IO kết nối lại. Server gửi lại câu hiện tại và trạng thái đáp án đã nộp; nếu trận đã kết thúc, server phát lại kết quả cho đúng người chơi trong tối đa 2 phút.
- **Điều hướng Đấu trường:** bấm tab Đấu trường hiện hỏi rõ tạo phòng đề mẫu hoặc nhập PIN, thay vì tự tạo phòng ngoài ý muốn.
- **Lịch sử trên thiết bị:** bài làm của tài khoản khách/fallback hoặc khi Firebase chưa cấu hình được lưu trong SQLite, thay vì chỉ nằm trong bộ nhớ và mất khi đóng app.
- **Lưu bộ đề SQLite:** nâng schema lên phiên bản 3, giữ dữ liệu khi nâng cấp, xử lý trùng ID khi chuyển dữ liệu cũ sang tài khoản, và gộp dữ liệu Firestore vào cache thay vì xóa bộ đề chỉ có trên máy.
- **Điểm XP:** chỉ cộng sau khi lưu bài làm thành công; lưu kết quả trận dùng ID ổn định để tránh tạo bản ghi trùng khi Activity được khởi tạo lại.
- **ID bài làm:** dùng UUID đầy đủ thay cho hậu tố ngắn để giảm nguy cơ trùng khóa lưu trữ.
- **Đề Gemini dự phòng:** không lặp câu hỏi mẫu khi số câu yêu cầu lớn hơn ngân hàng câu mẫu.
- **Chạy backend local:** mặc định chỉ bind `127.0.0.1`; có thể đặt biến môi trường `HOST` khác nếu cần cho thiết bị trong LAN.

## Còn cần kiểm tra / giới hạn hiện tại

- Chưa chạy build hoặc test trong lượt sửa này. Cần kiểm tra trên máy có Android SDK: build app/backend, tạo phòng, tham gia bằng thiết bị thứ hai, hoàn tất trận, xem lịch sử, rồi thử ngắt/kết nối lại khi đang chờ, đang trả lời và ngay lúc trận kết thúc.
- Chưa thử migration SQLite trên cài đặt có dữ liệu thật. Nên nâng app trên emulator có bộ đề đã lưu và xác nhận dữ liệu còn sau khi mở phiên bản mới.
- Nếu Firebase đã cấu hình nhưng Firestore tạm mất mạng, bài làm của tài khoản Firebase hiện chưa có hàng đợi đồng bộ cục bộ tự động. Lưu local được hỗ trợ cho guest/fallback hoặc khi Firebase chưa cấu hình.
- Firestore Security Rules và trạng thái Authentication phải xác nhận trong Firebase Console; không có file rules trong repo để rà soát.
- Đăng nhập bằng số điện thoại vẫn cần xác nhận luồng OTP Firebase thật hay chỉ giữ đăng nhập email. Lượt sửa này không thay đổi phương thức đó.

## Phạm vi xác minh

Đã đọc và rà lại diff bằng mắt. Chưa chạy lệnh build, test hoặc thao tác Firebase Console.
