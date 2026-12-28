# Chương trình chạy thử

Thư mục này chứa các chương trình dùng để kiểm tra nhanh từng phần của dự án.
Không cần NetBeans, chỉ cần JDK 21.

## Biên dịch

Từ thư mục gốc của repo:

```bash
mkdir -p build/classes build/demo-classes
find src -name "*.java" > build/sources.txt
javac -encoding UTF-8 -d build/classes @build/sources.txt
javac -encoding UTF-8 -cp build/classes -d build/demo-classes demo/*.java
```

## Chạy

- `Issue4Test` – kiểm tra bỏ qua khung hình trùng lặp (Issue #4):

```bash
java -cp "build/classes;build/demo-classes" Issue4Test
```

Kết quả mong đợi: dòng cuối là `ISSUE4_OK`.

- `Issue12Test` – kiểm tra thu nhỏ ảnh, tự chỉnh JPEG/FPS, nhiều Client, chọn màn hình (Issue #12) và chỉ gửi vùng thay đổi (Issue #36, T6):

```bash
java -cp "build/classes;build/demo-classes" Issue12Test
```

Kết quả mong đợi: dòng cuối là `ISSUE12_OK`.

- `Issue16Test` – kiểm thử end-to-end phía Client (Issue #16): T1 kết nối và hiện màn hình, T2 FPS, T3–T5 gửi sự kiện chuột/phím, T6 báo mất kết nối, T8 sai PIN bị từ chối, T9 kết nối lại. Server giả lập chạy trên loopback, dùng TLS và xác thực PIN như Server thật nên cần cấu hình TLS như mục "Thiết lập TLS và mật khẩu cho Issue #14" trong `README.md` (có `~/.nhom05/server.p12` và `server.cer`) và đặt biến `REMOTE_STORE_PASSWORD`:

```bash
REMOTE_STORE_PASSWORD=mat_khau_kho java -cp "build/classes;build/demo-classes" Issue16Test
```

Kết quả mong đợi: các dòng T1–T6, T8, T9 đều `OK` và dòng cuối là `ISSUE16_OK`. T7 (2 máy LAN) cần chạy tay trên 2 máy.

- `Issue17Test` – kiểm thử end-to-end phía Server (Issue #17): Server thật dùng TLS + PIN (`TlsConfig`, `RemoteServer`, `ScreenCapture`, `FrameSender`, `EventReceiver`), Client thử kết nối và gửi sự kiện; kiểm tra T1, T2, T6, T8, T9, xử lý gói sai định dạng và đồng bộ clipboard (`CLIPBOARD_SET`/`CLIPBOARD_GET`, Issue #35). Cần cấu hình TLS như mục "Thiết lập TLS và mật khẩu cho Issue #14" trong `README.md` (có `~/.nhom05/server.p12` và `server.cer`) và đặt biến `REMOTE_STORE_PASSWORD`:

```bash
REMOTE_STORE_PASSWORD=mat_khau_kho java -cp "build/classes;build/demo-classes" pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.Issue17Test
```

Trên PowerShell: `$env:REMOTE_STORE_PASSWORD = 'mat_khau_kho'` rồi chạy lệnh `java`.

Kết quả mong đợi: các dòng T1, T2, T6, T8, T9, Sự kiện và Clipboard đều `OK`, dòng cuối là `ISSUE17_OK`. T2 dùng ảnh giả 640×360 để đo riêng luồng gửi `FrameSender` qua TLS (thời gian Robot chụp màn hình thật phụ thuộc máy). T7 (2 máy LAN) cần chạy tay trên 2 máy.

- `Issue49ClipboardTest` – kiểm tra `ClipboardWatcher`, `ClipboardText`, `ClipboardCodec` cho đồng bộ clipboard (Issue #49) bằng clipboard giả lập (không đọc/ghi clipboard thật):

```bash
java -cp "build/classes;build/demo-classes" pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.common.Issue49ClipboardTest
```

Kết quả mong đợi: các dòng R1–R3 (lần đọc đầu trả `null`), W1–W12, D1–D2 đều `OK`, dòng cuối là `ISSUE49_OK`.

- `Demo` – chụp màn hình thật và gửi 5 khung JPEG qua loopback; cần truyền thư mục để lưu ảnh:

```bash
mkdir -p build/demo-output
java -cp "build/classes;build/demo-classes" Demo build/demo-output
```

Kết quả mong đợi: dòng cuối là `DEMO_OK`, sinh ra `build/demo-output/frame0.jpg` … `frame4.jpg`.

> Trên Linux/macOS thay dấu `;` trong `-cp` bằng dấu `:`.
