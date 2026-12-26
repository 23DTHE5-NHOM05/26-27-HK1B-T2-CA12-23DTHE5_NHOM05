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

- `Issue12Test` – kiểm tra thu nhỏ ảnh, tự chỉnh JPEG/FPS, nhiều Client, chọn màn hình (Issue #12):

```bash
java -cp "build/classes;build/demo-classes" Issue12Test
```

Kết quả mong đợi: dòng cuối là `ISSUE12_OK`.

- `Issue16Test` – kiểm thử end-to-end phía Client (Issue #16): T1 kết nối và hiện màn hình, T2 FPS, T3–T5 gửi sự kiện chuột/phím, T6 báo mất kết nối, T9 kết nối lại. Server giả lập chạy trên loopback nên không cần mạng LAN hay `RemoteServer`:

```bash
java -cp "build/classes;build/demo-classes" Issue16Test
```

Kết quả mong đợi: các dòng T1–T6, T9 đều `OK` và dòng cuối là `ISSUE16_OK`. T7 (2 máy LAN) và T8 (mật khẩu/PIN) chưa kiểm tra tự động được.

- `Demo` – chụp màn hình thật và gửi 5 khung JPEG qua loopback; cần truyền thư mục để lưu ảnh:

```bash
mkdir -p build/demo-output
java -cp "build/classes;build/demo-classes" Demo build/demo-output
```

Kết quả mong đợi: dòng cuối là `DEMO_OK`, sinh ra `build/demo-output/frame0.jpg` … `frame4.jpg`.

> Trên Linux/macOS thay dấu `;` trong `-cp` bằng dấu `:`.
