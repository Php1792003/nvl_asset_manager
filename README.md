<!-- README.md -->
# School Asset Manager — Hệ thống quản lý cơ sở vật chất trường học (QR + AI)

Ứng dụng web quản lý thiết bị và cơ sở vật chất trường học, hỗ trợ cấp phát & thu hồi bằng mã QR trên điện thoại/laptop, tự động nhắc quá hạn qua chuông thông báo & Email, kiểm kê tài sản theo vị trí, xuất báo cáo Excel/PDF và đánh giá sức khỏe thiết bị 2 lớp (Java + AI Python FastAPI).

---

## 1. Kiến trúc & Công nghệ

- **Backend**: Java 17, Spring Boot 3.3.5, Spring MVC, Spring Data JPA (Hibernate), Spring Security 6 (BCrypt, CSRF, session cookie `HttpOnly` + `SameSite=Lax`, rate limit đăng nhập), Bean Validation, `@Scheduled` + `@Async`, Spring Mail.
- **Giao diện**: Thymeleaf + Thymeleaf Layout Dialect, Bootstrap 5, Bootstrap Icons, Chart.js, `html5-qrcode`.
- **Cơ sở dữ liệu**: Microsoft SQL Server (`schema.sql` & `data.sql` idempotent, múi giờ `Asia/Ho_Chi_Minh`).
- **QR & Báo cáo**: ZXing (ảnh QR PNG có nhãn), OpenPDF (tem QR lưới A4, phiếu cấp phát PDF, báo cáo tổng hợp PDF hỗ trợ font tiếng Việt), Apache POI (nhập/xuất Excel `.xlsx`).
- **AI Service**: Python 3.11, FastAPI, scikit-learn (`GradientBoostingClassifier`), tùy chọn TensorFlow/Keras MobileNetV2 cho phân loại ảnh hư hỏng.

---

## 2. Chạy nhanh bằng Docker Compose (Khuyến nghị)

Yêu cầu: Docker Desktop / Docker Engine + Docker Compose v2.

```bash
# 1. Tạo file môi trường từ mẫu
cp .env.example .env

# 2. Khởi chạy toàn bộ hệ thống (SQL Server + tự tạo DB + AI Service + Spring Boot App)
docker compose up --build
```

Sau khi các container ở trạng thái healthy:
- **Ứng dụng web**: `http://localhost:8080`
- **AI Service Swagger/Health**: `http://localhost:8000/health` và `http://localhost:8000/docs`

> **Lưu ý khi quét QR bằng điện thoại trong mạng LAN**: Trình duyệt di động yêu cầu HTTPS để mở camera (`html5-qrcode`) trừ khi truy cập `localhost`. Khi triển khai thực tế, đặt reverse proxy (Nginx/Caddy) có SSL và cập nhật `APP_BASE_URL=https://ten-mien-truong.edu.vn` trong `.env`.

---

## 3. Chạy ở môi trường phát triển (không dùng Docker)

### 3.1 SQL Server
Tạo database trên SQL Server:
```sql
CREATE DATABASE school_asset COLLATE Vietnamese_CI_AS;
```
Ứng dụng sẽ tự chạy `schema.sql` và `data.sql` ở lần khởi động đầu tiên (idempotent nhờ mốc `DATA_SEED_V1`).

### 3.2 Chạy AI Service (Python 3.11+)
```bash
cd ai-service
python -m venv .venv
# Windows: .venv\Scripts\activate  |  Linux/Mac: source .venv/bin/activate
pip install -r requirements.txt
python train.py
uvicorn app.main:app --host 0.0.0.0 --port 8000 --reload
```

### 3.3 Chạy Backend (Java 17 + Maven 3.9+)
```bash
cd backend
# Cấu hình biến môi trường DB_URL, DB_USERNAME, DB_PASSWORD (hoặc sửa mặc định trong application.yml)
mvn spring-boot:run
```

---

## 4. Tài khoản Demo (Dữ liệu mẫu)

Tất cả tài khoản mẫu dùng chung mật khẩu: **`Demo@123`**

| Tên đăng nhập | Mật khẩu | Vai trò | Quyền chính |
|---|---|---|---|
| `admin` | `Demo@123` | `ADMIN` (Ban giám hiệu) | Toàn quyền, quản lý user, xem nhật ký, duyệt mua sắm/thanh lý, xem mọi báo cáo |
| `manager` | `Demo@123` | `MANAGER` (Quản lý thiết bị) | CRUD thiết bị, import Excel, sinh/in QR, cấp phát/nhận trả, xử lý báo hỏng/bảo trì, kiểm kê |
| `teacher` | `Demo@123` | `TEACHER` (Giáo viên) | Xem thiết bị đang mượn, lịch sử, yêu cầu gia hạn, quét QR xem thông tin & báo hỏng |
| `gv.toan`, `gv.ly`, `gv.hoa`, `gv.tin`, `gv.van`, `gv.anh` | `Demo@123` | `TEACHER` | Giáo viên các tổ chuyên môn (đang có sẵn phiếu mượn & phiếu quá hạn minh họa) |

Dữ liệu mẫu gồm **40 thiết bị**, 9 tổ/phòng ban, 10 vị trí, 10 loại thiết bị, 9 phiếu đang mượn (4 quá hạn, 1 sắp đến hạn ngày mai), 28 lịch sử đã trả, 11 báo hỏng, 14 bản ghi bảo trì và 2 đề xuất mua sắm/thanh lý.

---

## 5. Cấu hình gửi Email tự động (SMTP Gmail)

Trong `.env` (hoặc biến môi trường hệ thống):
```env
MAIL_ENABLED=true
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=thietbi.truong@gmail.com
MAIL_PASSWORD=xxxx-xxxx-xxxx-xxxx   # Google App Password (16 ký tự, bật xác minh 2 bước)
MAIL_FROM=thietbi.truong@gmail.com
```
Job nhắc quá hạn (`LoanReminderJob`) chạy lúc **07:00 hằng ngày** (`Asia/Ho_Chi_Minh`), gửi email bất đồng bộ (`@Async`), không gửi trùng trong cùng ngày, nhắc lặp mỗi 3 ngày và gửi kèm Ban giám hiệu từ mốc quá hạn 7 ngày. Có thể chạy kiểm tra thử ngay tại trang **Quá hạn trả** (`/loans/overdue`).

---

## 6. Mô hình AI & Cách huấn luyện lại

### 6.1 Kiến trúc 2 lớp & Dữ liệu khởi tạo
- **Lớp 1 (Java — luôn sẵn sàng)**: `HealthScoreService` tính điểm sức khỏe `0–100` theo công thức cố định (tuổi thọ, số lần sửa chữa 12 tháng, số báo hỏng 12 tháng, tình trạng gần nhất, số lần trả trễ 6 tháng) và lưu lịch sử vào bảng `health_history`. Nếu AI service lỗi hoặc quá timeout 3 giây (đã retry 1 lần), hệ thống tự động dùng Lớp 1 làm fallback mà không làm gián đoạn nghiệp vụ.
- **Lớp 2 (FastAPI — `GradientBoostingClassifier`)**: Dự báo xác suất hỏng trong 30 ngày tới (`failure_probability_30d`), phân mức rủi ro (`LOW / MEDIUM / HIGH`) và giải thích các yếu tố ảnh hưởng.
- **Lưu ý về dữ liệu khởi tạo**: Khi trường mới triển khai và chưa tích lũy đủ dữ liệu lịch sử thật, script `ai-service/train.py` tự sinh **3.000 mẫu dữ liệu giả lập có kiểm soát** (`seed=42`) phản ánh quy luật hao mòn thiết bị trường học để khởi tạo mô hình (`data_source: "synthetic_bootstrap_v1"`). Sau 1–2 học kỳ sử dụng, cần huấn luyện lại bằng dữ liệu thật của trường.

### 6.2 Huấn luyện lại mô hình dự báo hỏng từ dữ liệu thật của trường
1. Đăng nhập tài khoản `MANAGER` hoặc `ADMIN`, vào trang **Đề xuất bảo trì & mua sắm** (`/recommendations`).
2. Nhấn **Xuất CSV huấn luyện AI** để tải tệp `ai-training-assets.csv`.
3. Chạy lệnh huấn luyện lại:
```bash
cd ai-service
python train.py --csv /duong-dan/ai-training-assets.csv
```
4. Khởi động lại `ai-service` (hoặc `docker compose restart ai-service`). Kiểm tra `GET /health` để xác nhận `data_source` và `trained_at` mới.

### 6.3 Huấn luyện mô hình phân loại ảnh hư hỏng (Tùy chọn — MobileNetV2)
1. Chuẩn bị thư mục ảnh đã dán nhãn (khuyến nghị tối thiểu 150–300 ảnh/lớp, chụp ở nhiều góc và điều kiện ánh sáng lớp học):
```text
ai-service/data/images/
├── train/
│   ├── NORMAL/    # Ảnh thiết bị nguyên vẹn
│   └── DAMAGED/   # Ảnh nứt vỡ, cháy cổng, đứt dây, hỏng vỏ...
└── val/
    ├── NORMAL/
    └── DAMAGED/
```
2. Cài TensorFlow CPU và huấn luyện:
```bash
cd ai-service
pip install tensorflow-cpu==2.17.0
python train_image.py --data-dir data/images --epochs 12
```
3. Bật biến môi trường `ENABLE_IMAGE_AI=true` (cho `ai-service`) và `AI_IMAGE_ENABLED=true` (cho `backend`). Khi nhận trả thiết bị qua màn hình QR, nút **Phân tích ảnh bằng AI** sẽ xuất hiện để đưa ra gợi ý tham khảo cho người quản lý.

---

## 7. Chạy Unit Tests

```bash
cd backend
mvn test
```

Bộ unit test (JUnit 5 + Mockito) kiểm thử độc lập không cần SQL Server đang chạy:
- `HealthScoreServiceTest` — kiểm tra công thức điểm sức khỏe, các ngưỡng trần phạt, mức phân loại, tích hợp AI và fallback Lớp 1 khi AI lỗi.
- `LoanServiceTest` — kiểm tra cấp phát thành công, chặn cấp phát trùng, chặn thiết bị không cho mượn/không sẵn sàng, chặn người mượn có thiết bị quá hạn, giới hạn ngày trả, nhận trả đúng hạn, nhận trả trễ + `DAMAGED` (tự tạo `DamageReport`, hủy yêu cầu gia hạn chờ duyệt, phát sự kiện tính lại sức khỏe).
- `LoanReminderJobTest` — kiểm tra nhắc trước hạn 1 ngày, chuyển trạng thái `OVERDUE`, chống gửi trùng trong ngày, nhắc lặp chu kỳ 3 ngày và leo thang tới `ADMIN` ở mốc 7 ngày.
