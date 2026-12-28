# Phần mềm Truy cập Màn hình Máy tính Từ xa (Remote Desktop Access)

- **Lớp:** 26-27-HK1B-T2-CA12-23DTHE5
- **Nhóm:** NHOM05
- **Ngôn ngữ:** Java 21 (project NetBeans)
- **Repository:** https://github.com/Theace-vip/26-27-HK1B-T2-CA12-23DTHE5_NHOM05

## Giới thiệu

Chương trình gồm 2 phần, mỗi phần có ứng dụng và giao diện riêng:

- **Server (`ServerApp`):** máy điều khiển. Có giao diện Swing riêng (lấy ý tưởng từ UltraViewer) với hai tab **Mạng LAN** / **Tailscale** để nhập địa chỉ IP của máy Server, PIN/mật khẩu và bật/tắt Server; xem danh sách Client và nhật ký. Khi Client kết nối và xác thực PIN đúng, Server **tự động** nhận màn hình Client, hiển thị trong khung "Màn hình Client đang điều khiển" và gửi sự kiện chuột/bàn phím tới Client (không cần Client bấm xác nhận). Server không gửi màn hình của mình cho Client. Khi đang điều khiển, clipboard văn bản được đồng bộ hai chiều giữa Server và Client (Issue #49).
- **Client (`App`):** máy được điều khiển. Client chỉ nhập địa chỉ IP, cổng và PIN của Server để kết nối. Client chia sẻ màn hình của mình cho Server (chụp màn hình, nén JPEG, gửi khung hình qua TCP Socket), thực hiện sự kiện chuột/bàn phím Server gửi tới, đồng bộ clipboard văn bản với Server và hiện thanh luôn nổi trên cùng có nút **NGẮT KẾT NỐI NGAY** để chủ động ngắt kết nối. Client không hiển thị và không điều khiển được Server.
- Vẫn có thể chạy Server dạng console bằng `RemoteServer` như trước (luồng cũ: console gửi màn hình cho Client điều khiển; dùng cho demo/test cũ).

Kế hoạch chi tiết: [PLAN.md](PLAN.md).

## Quy trình làm việc nhóm (Git/GitHub)

### 1. Định danh cá nhân

Mỗi thành viên tự cấu hình Git trên máy của mình trước khi commit:

```bash
git config --global user.name "MSSV_HoVaTen"
git config --global user.email "email_sinh_vien@domain"
```

Ví dụ: `2380614494_Nguyễn Thiếu Bảo` / `bao25122005@gmail.com`.

Không dùng máy hoặc tài khoản của người khác để commit. Không commit hộ thành viên khác.

### 2. Quản lý công việc bằng Issue

- Mọi đầu việc phải có Issue trước khi viết code.
- Mỗi Issue assign cho **đúng 1 người** chịu trách nhiệm chính.
- Mỗi Issue có ít nhất 1 Label (`enhancement`, `documentation`, `bug`, ...) và thuộc 1 Milestone (`Tuần 1`, `Tuần 2`, ...).
- Mô tả Pull Request ghi `Closes #<số Issue>` để Issue tự đóng khi merge.

### 3. Nhánh (Branch)

- Nhánh `main` được **bảo vệ**: không push trực tiếp, bắt buộc phải qua Pull Request và có 1 người khác Approve.
- Mỗi Issue làm trên 1 nhánh riêng, tạo từ `main`, đặt tên:

```
feature/<MSSV>-issue-<Số_Issue>-<Tên_ngắn_gọn>
```

Ví dụ: `feature/2380614494-issue-1-giao-thuc-goi-tin`.

- Merge xong thì **giữ lại nhánh** (đã tắt tự xoá nhánh sau merge) để còn đối chiếu ai làm Issue/PR nào.

### 4. Commit

- Theo Conventional Commits: `<loại>: <mô tả ngắn gọn>`.
- Chỉ dùng 4 loại: `feat` (tính năng mới), `fix` (sửa lỗi), `refactor` (tối ưu code), `docs` (tài liệu).
- Ví dụ: `feat: thêm FrameSender gửi khung hình JPEG qua TCP`.
- Chia commit theo từng bước nhỏ; không dồn toàn bộ code vào 1–2 commit ("Big Bang Commit").
- Không commit thư mục `build/`, cấu hình IDE (`.idea/`, `.vscode/`, `nbproject/private/`), file `.jar`, `.zip`, `.class`. Các file này đã được `.gitignore` bỏ qua.

### 5. Pull Request và review chéo

Mỗi nhánh hoàn thành mở 1 Pull Request vào `main`. Mô tả PR phải có:

- `Closes #<số Issue>`
- Đã làm gì?
- Có ảnh hưởng đến module khác không?
- Cách kiểm tra + **ảnh chụp màn hình chứng minh code chạy thành công**.

Quy tắc duyệt:

- Cột phải của PR chọn ít nhất 1 Reviewer là thành viên khác trong nhóm.
- Reviewer vào **Files changed → Review changes → Approve → Submit review**.
- Cấm tự Approve Pull Request của chính mình. PR chỉ merge được khi có ít nhất 1 Approve.

### 6. Quy trình tóm tắt cho một đầu việc

1. Tạo Issue trên GitHub (assign 1 người, gắn Label + Milestone).
2. `git checkout main && git pull` rồi `git checkout -b feature/<MSSV>-issue-<số>-<tên>`.
3. Code và commit từng phần theo Conventional Commits.
4. `git push -u origin <tên nhánh>`.
5. Mở Pull Request vào `main`: ghi mô tả, `Closes #...`, ảnh chụp màn hình; chọn Reviewer.
6. Nhờ thành viên khác kiểm tra và Approve.
7. Merge PR; giữ lại nhánh; cập nhật bảng đóng góp bên dưới.

## Trạng thái dự án (cập nhật 28/12/2026)

- **Đã merge:** Issue #1 (PR #5), #2 (PR #6), #3 (PR #7), #4 (PR #19), #8 (PR #20), #9 (PR #21), #10 (PR #27), #11 (PR #22), #12 (PR #23), #13 (PR #28), #14 (PR #31), #15 (PR #29), #16 (PR #30), #17 (PR #32), #18 (PR #24), #25 (PR #26), #45 (PR #46), #47 (PR #48).
- Tất cả Issue trong kế hoạch đã merge và đóng.
- Trên `main` chạy được cả giao diện Server và Client theo chiều **Server điều khiển Client**: Server xác thực PIN, mã hóa TLS 1.3, ghi log, tự động xem và điều khiển Client bằng `Robot`; Client kết nối bằng IP + PIN, chia sẻ màn hình, thực hiện chuột/phím Server gửi tới, tự kết nối lại và có thanh **NGẮT KẾT NỐI NGAY**. Đang bổ sung đồng bộ clipboard văn bản hai chiều ở Issue #49.

## Thành viên và bảng đóng góp

| MSSV | Họ và Tên | Công việc đã thực hiện | Merge Requests |
|---|---|---|---|
| 2380614494 | Nguyễn Thiếu Bảo | Giao thức gói tin dùng chung; chụp màn hình, nén JPEG, gửi khung hình qua TCP; tài liệu dự án; bỏ qua khung hình trùng lặp; thu nhỏ ảnh theo kích thước Client, tự chỉnh JPEG/FPS, chọn màn hình; phân chia lại thư mục; giao diện Server/Client, Server tự động điều khiển Client; đồng bộ clipboard văn bản hai chiều | #5, #6, #7, #19, #23, #24, #26, #46, #48, #50 |
| 2380614548 | Võ Quốc Trí | Giao diện Client, kết nối TCP, nhận và hiển thị khung hình giữ đúng tỷ lệ; bắt sự kiện chuột/bàn phím gửi về Server; FPS/độ trễ/băng thông, F11 toàn màn hình, tự kết nối lại; đồng bộ clipboard; kiểm thử end-to-end phía Client | #20, #21, #27, #28, #29, #30 |
| 2380614788 | Mai Quốc Lợi | Giả lập chuột/bàn phím bằng Robot; Server quản lý kết nối, nhận sự kiện; xác thực PIN, mã hóa TLS 1.3, ghi log; kiểm thử end-to-end phía Server | #22, #31, #32 |

### Phần đã hoàn thành của Người 1 (Nguyễn Thiếu Bảo - 2380614494)

| Issue | Nội dung | Nhánh | Pull Request | Trạng thái |
|---|---|---|---|---|
| #1 | Giao thức gói tin dùng chung (`Packet`, `PacketType`, `PacketIO`) | `feature/2380614494-issue-1-giao-thuc-goi-tin` | #5 | Đã merge |
| #2 | Chụp màn hình, nén JPEG, gửi khung hình qua TCP | `feature/2380614494-issue-2-chup-man-hinh-gui-khung-hinh` | #6 | Đã merge |
| #3 | Tài liệu dự án (`README.md`, `PLAN.md`) | `feature/2380614494-issue-3-tai-lieu-du-an` | #7 | Đã merge |
| #4 | Bỏ qua khung hình trùng lặp để giảm băng thông | `feature/2380614494-issue-4-bo-qua-khung-trung-lap` | #19 | Đã merge |
| #12 | Nâng cấp Server: thu nhỏ ảnh theo Client, tự chỉnh JPEG/FPS, chọn màn hình, nhiều Client | `feature/2380614494-issue-12-toi-uu-gui-khung-hinh` | #23 | Đã merge |
| #18 | Cập nhật README, bảng đóng góp, kịch bản demo, vấn đáp | `feature/2380614494-issue-18-cap-nhat-readme-demo` | #24 | Đã merge |
| #25 | Phân chia lại mã nguồn thành các thư mục rõ ràng | `feature/2380614494-issue-25-phan-chia-lai-thu-muc` | #26 | Đã merge |
| #45 | Giao diện Server riêng, Server điều khiển Client, Client chủ động ngắt kết nối | `feature/2380614494-issue-45-giao-dien-server-dieu-khien-client` | #46 | Đã merge |
| #47 | Đổi chiều điều khiển: Client nhập IP + PIN, Server tự động điều khiển Client | `feature/2380614494-issue-47-server-dieu-khien-client` | #48 | Đã merge |
| #49 | Đồng bộ clipboard văn bản hai chiều giữa Server và Client trong luồng Server điều khiển Client | `feature/2380614494-issue-49-dong-bo-clipboard` | #50 | Chờ merge |

## Cấu trúc mã nguồn

```
src/pkg26/pkg27/hk1b/t2/ca12/pkg23dthe5_nhom05/
├── App.java                     # Điểm khởi động giao diện Client (máy được điều khiển, Issue #47)
├── ServerApp.java               # Điểm khởi động giao diện Server (máy điều khiển, Issue #45, #47)
├── common/
│   ├── Packet.java              # Gói tin (loại gói, dữ liệu)
│   ├── PacketType.java          # Mã loại gói tin
│   ├── PacketIO.java            # Ghi/đọc gói tin, đổi số nguyên <-> byte
│   ├── TlsConfig.java           # Cấu hình TLS: server.p12, server.cer (Issue #14)
│   ├── FrameDecoder.java        # Giải nén FRAME, ghép FRAME_DELTA (Issue #45)
│   ├── ClipboardCodec.java      # Mã hoá/giải mã clipboard UTF-8, giới hạn 64 KB (Issue #15)
│   ├── ClipboardText.java       # Đọc/ghi clipboard văn bản an toàn trên máy (Issue #49)
│   └── ClipboardWatcher.java    # Theo dõi clipboard nền, chống lặp, thử lại khi bận (Issue #49)
├── server/
│   ├── RemoteServer.java        # Server dạng console: nhận kết nối, xác thực PIN, ghi log
│   ├── ServerEngine.java        # Lõi Server cho giao diện: bật/tắt cổng, xác thực PIN, quản lý Client (Issue #45, #47)
│   ├── ClientSession.java       # Một Client: tự gửi CONTROL_START, nhận màn hình Client, gửi chuột/phím tới Client (Issue #47)
│   ├── EventReceiver.java       # Đọc và kiểm tra gói sự kiện, xử lý gói clipboard (Issue #35)
│   ├── ServerClipboard.java     # Đọc/ghi clipboard văn bản của máy Server (Issue #35)
│   ├── InputController.java     # Giả lập chuột/bàn phím bằng Robot (dùng cho cả Client khi bị điều khiển)
│   ├── ui/
│   │   └── RemoteServerFrame.java # Giao diện Server: bật/tắt, danh sách Client, tự hiện và điều khiển Client đang chọn, nhật ký (Issue #45, #47)
│   ├── capture/
│   │   └── ScreenCapture.java   # Chụp màn hình bằng Robot (chọn màn hình)
│   ├── media/
│   │   └── ImageEncoder.java    # Nén JPEG, thu nhỏ ảnh (scaleToFit)
│   └── network/
│       └── FrameSender.java     # Gửi SCREEN_INFO + FRAME/FRAME_DELTA cho một Client (bỏ qua khung trùng, gửi vùng đổi, tự chỉnh JPEG/FPS)
├── client/
│   ├── network/
│   │   ├── RemoteClient.java    # Kết nối TCP
│   │   ├── FrameReceiver.java   # Nhận SCREEN_INFO + FRAME/FRAME_DELTA, giải nén JPEG và ghép vùng thay đổi
│   │   ├── EventSender.java     # Gửi sự kiện chuột/bàn phím (Issue #10)
│   │   ├── ClipboardSync.java   # Gửi/yêu cầu clipboard qua TCP; Client gửi CLIPBOARD_SET khi bị điều khiển (Issue #15, #49)
│   │   └── ConnectionStats.java # Tính FPS, băng thông, độ trễ (Issue #13)
│   └── ui/
│       ├── RemoteClientFrame.java   # Giao diện Client: nhập IP/cổng/PIN, chờ Server điều khiển, chia sẻ màn hình, đồng bộ clipboard, tự kết nối lại (Issue #47, #49)
│       ├── RemoteScreenPanel.java   # Lớp hiển thị khung hình cũ (dùng cho demo/tiện ích cũ)
│       └── ControlBar.java          # Thanh luôn nổi trên cùng + nút NGẮT KẾT NỐI NGAY khi bị điều khiển (Issue #45)
└── demo/                        # Chương trình chạy thử: Demo, Issue4Test, Issue12Test, Issue16Test, Issue17Test, Issue49ClipboardTest
```

- `RemoteServer` nhận kết nối, khởi chạy `FrameSender` và dùng `EventReceiver` để chuyển sự kiện đến `InputController`.

## Giao thức gói tin

Mỗi gói gồm: `1 byte loại gói` + `4 byte độ dài dữ liệu` + `dữ liệu`.

| Mã | Loại gói | Hướng | Dữ liệu |
|---|---|---|---|
| 1 | `FRAME` | Client -> Server (máy được điều khiển -> máy điều khiển) | Ảnh JPEG màn hình Client |
| 2 | `SCREEN_INFO` | Client -> Server | `[chiều rộng, chiều cao]` màn hình gốc của Client |
| 3 | `MOUSE_MOVE` | Server -> Client | `[x, y]` tọa độ trên màn hình Client |
| 4 | `MOUSE_PRESS` | Server -> Client | `[mã nút chuột]` |
| 5 | `MOUSE_RELEASE` | Server -> Client | `[mã nút chuột]` |
| 6 | `MOUSE_WHEEL` | Server -> Client | `[số bước cuộn]` |
| 7 | `KEY_PRESS` | Server -> Client | `[mã phím]` |
| 8 | `KEY_RELEASE` | Server -> Client | `[mã phím]` |
| 9 | `AUTH` | Client -> Server | PIN điều khiển (UTF-8) |
| 10 | `AUTH_RESULT` | Server -> Client | `1` = đúng, `0` = sai |
| 11 | `CLIPBOARD_SET` | Client -> Server | Nội dung clipboard văn bản của Client (UTF-8, tối đa 64 KB) — đặt vào clipboard máy Server |
| 12 | `CLIPBOARD_GET` | Client -> Server (console cũ); không dùng ở luồng mới | Rỗng — yêu cầu lấy clipboard |
| 13 | `CLIPBOARD_DATA` | Server -> Client | Nội dung clipboard văn bản của Server (UTF-8, tối đa 64 KB) — đặt vào clipboard máy Client |
| 14 | `FRAME_DELTA` | Client -> Server | `[x, y, chiều rộng, chiều cao]` + ảnh JPEG vùng thay đổi (Issue #36) |
| 15 | `CONTROL_START` | Server -> Client | Rỗng — Server bắt đầu điều khiển Client (Issue #45, #47) |
| 16 | `CONTROL_STOP` | Server -> Client | Rỗng — Server dừng điều khiển Client (Issue #45, #47) |

- Ở luồng giao diện mới (Issue #47), Server là máy điều khiển nên chiều các gói màn hình (`FRAME`, `SCREEN_INFO`, `FRAME_DELTA`) là Client -> Server, còn các gói sự kiện (`MOUSE_*`, `KEY_*`, `CONTROL_*`) là Server -> Client. Server bỏ qua mọi gói sự kiện chuột/phím do Client gửi lên, nên Client không điều khiển được Server. Riêng clipboard văn bản (Issue #49) đồng bộ hai chiều: Server gửi `CLIPBOARD_DATA` xuống Client, Client gửi `CLIPBOARD_SET` lên Server; Server chỉ chấp nhận `CLIPBOARD_SET` từ đúng Client đang được chọn điều khiển. Luồng console cũ (`RemoteServer`) vẫn dùng chiều ngược lại như trước.
- Mã nút chuột: `1` = trái, `2` = giữa, `3` = phải.
- Mã phím dùng `java.awt.event.KeyEvent` keyCode.
- Clipboard: mã 11–13 do Issue #15 đề xuất. Giới hạn 64 KB (`ClipboardCodec.MAX_CLIPBOARD_BYTES`), mã hoá UTF-8, chỉ đồng bộ văn bản thuần (không ảnh/tệp). Ở luồng giao diện mới (Issue #49): Server gửi clipboard của mình bằng `CLIPBOARD_DATA`; Client gửi clipboard của mình bằng `CLIPBOARD_SET`; chỉ đồng bộ khi Server đang điều khiển Client và chỉ với Client đang được chọn. Luồng console cũ (`RemoteServer`) xử lý `CLIPBOARD_SET` (đặt clipboard máy Server) và trả lời `CLIPBOARD_GET` bằng `CLIPBOARD_DATA` (Issue #35).
- Cổng mặc định: `12345`.
- Ảnh `FRAME` có thể được thu nhỏ tối đa còn chiều rộng `1280` px (hoặc theo `setTargetSize` của `FrameSender`, PR #23). Client vẫn dùng `SCREEN_INFO` (kích thước gốc) để quy đổi tọa độ chuột.

> Không tự ý sửa đổi loại gói hoặc cấu trúc gói trong `common`. Nếu cần thay đổi, báo cả nhóm trước.

## Cách chạy

### Thiết lập TLS và mật khẩu cho Issue #14

Trên Server, mở PowerShell có JDK 21 trong PATH. Thay IP ví dụ bằng IPv4 của máy Server. Chỉ tạo khóa một lần. Mật khẩu kho khóa và PIN điều khiển cần khác nhau.

```powershell
$dir = Join-Path $HOME '.nhom05'
New-Item -ItemType Directory -Force $dir
$ip = '192.168.1.10' # IP LAN của Server
$tailscaleIp = '100.64.0.1' # IP Tailscale của Server; thay bằng IP thực tế
$tailscaleName = 'server.tailnet.ts.net' # Tên MagicDNS; thay bằng tên máy thực tế nếu dùng
keytool -genkeypair -alias server -keyalg RSA -keysize 3072 -validity 365 -storetype PKCS12 -keystore "$dir/server.p12" -dname "CN=NHOM05" -ext "SAN=DNS:localhost,DNS:$tailscaleName,IP:127.0.0.1,IP:$ip,IP:$tailscaleIp"
keytool -exportcert -alias server -keystore "$dir/server.p12" -file "$dir/server.cer"
```

Chép riêng chứng chỉ công khai `server.cer` qua kênh tin cậy vào `$HOME\.nhom05` trên Client. Giữ `server.p12` trên Server. Khi IP thay đổi, tạo chứng chỉ mới có IP đúng và cập nhật bản trên Client.

Trong cửa sổ PowerShell chạy Server, đặt hai biến sau mỗi lần mở phiên mới. Dùng mật khẩu/PIN từ 6 đến 256 byte UTF-8.

```powershell
$env:REMOTE_STORE_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu server.p12' -AsSecureString)).Password
$env:REMOTE_PIN = [Net.NetworkCredential]::new('', (Read-Host 'Mật khẩu/PIN điều khiển' -AsSecureString)).Password
```

Server ghi thời điểm, địa chỉ, kết quả xác thực và ngắt kết nối vào console. Ở luồng giao diện mới, sau khi TLS và xác thực thành công, Client chia sẻ màn hình cho Server và Server mới hiển thị hình của Client. Để kiểm tra, thử PIN sai rồi kết nối lại với PIN đúng. Khi thử trên cùng máy, dùng `127.0.0.1`.

### Biên dịch và chạy

- Build bằng NetBeans (lớp chính là `App`) hoặc:

```bash
mkdir -p build/classes
javac -encoding UTF-8 -d build/classes $(find src -name "*.java")
```

- Chạy **giao diện Server** (máy điều khiển, Issue #45, #47):

```bash
java -cp build/classes pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.ServerApp
```

  Trong giao diện Server chọn tab **Mạng LAN** hoặc **Tailscale**; ô địa chỉ được điền sẵn IP tương ứng của máy này (LAN ví dụ `10.12.117.143`, Tailscale ví dụ `100.90.91.26`) và có thể sửa lại. Nhập Cổng (`12345`), PIN / Mật khẩu (`nhom05pin`), Mật khẩu `server.p12` (`nhom05store`), rồi bấm **Bật Server**. Server chỉ lắng nghe trên địa chỉ IP đã nhập; cửa sổ hiển thị trạng thái lắng nghe, danh sách Client đang kết nối và nhật ký. Khi tắt Server, các kết nối đang bắt tay/xác thực cũng bị huỷ và không được chấp nhận nữa. Mỗi Client kết nối và xác thực đúng PIN sẽ tự động vào danh sách; Server chọn sẵn Client đầu tiên và tự hiện màn hình Client đó. Bấm vào Client khác trong danh sách để chuyển sang điều khiển Client đó.
- Chạy **giao diện Client** (máy được điều khiển, Issue #47):

```bash
java -cp build/classes pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.App
```

  Hoặc chạy riêng `RemoteClientFrame`: `java -cp build/classes pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.client.ui.RemoteClientFrame`.

Giao diện Client gọn như UltraViewer: chỉ có ô **Địa chỉ IP máy chủ**, **Cổng**, **PIN** và nút **Kết nối** / **Ngắt kết nối**. Nhập địa chỉ IP LAN hoặc Tailscale mà Server đang hiển thị, cổng `12345` và PIN của Server, rồi bấm **Kết nối**. Sau khi kết nối, Client chờ Server gửi `CONTROL_START`; khi đó Client chia sẻ màn hình, thực hiện chuột/phím Server gửi tới và hiện thanh đỏ **NGẮT KẾT NỐI NGAY**. Client không hiển thị màn hình Server và không điều khiển được Server.

- Chạy Server dạng console như cũ (luồng cũ: console gửi màn hình cho Client điều khiển): mặc định dùng cổng TCP 12345.

```bash
java -cp build/classes pkg26.pkg27.hk1b.t2.ca12.pkg23dthe5_nhom05.server.RemoteServer
```

- **Server tự động điều khiển Client (Issue #47):** khi Client kết nối và xác thực PIN đúng, Server tự gửi `CONTROL_START` (không cần bấm nút hay chờ Client xác nhận). Client tự động vào danh sách **Client đã kết nối**; Server chọn sẵn Client đầu tiên và hiện màn hình Client trong khung **Màn hình Client đang điều khiển**. Di chuyển/nhấp chuột hoặc gõ phím trong khung đó để điều khiển máy Client. Muốn đổi sang Client khác, bấm vào Client đó trong danh sách. Server không có nút "Điều khiển Client"/"Dừng điều khiển"; khi Client còn kết nối thì Server điều khiển Client đó, khi Client ngắt thì Server tự chọn Client tiếp theo hoặc trở về trạng thái chờ. Server không gửi màn hình của mình cho Client.
- **Client chủ động ngắt kết nối khi đang bị điều khiển:** khi Server bắt đầu điều khiển, máy Client hiện thanh màu đỏ **luôn nổi trên cùng** với nút **NGẮT KẾT NỐI NGAY** (bấm nút, đóng thanh hoặc bấm Esc khi thanh đang có focus). Client đóng kết nối ngay; Server dừng điều khiển, xóa Client khỏi danh sách, tự chuyển sang Client còn lại (nếu có) và vẫn nhận Client mới.
- **Đồng bộ clipboard văn bản (Issue #49):** khi Server đang điều khiển Client, copy văn bản trên Server thì clipboard Client được cập nhật theo; copy văn bản trên Client (hoặc gửi Ctrl+C xuống Client từ khung điều khiển) thì clipboard Server được cập nhật theo. Chỉ đồng bộ văn bản UTF-8, không rỗng, tối đa 64 KB; bỏ qua ảnh/tệp/dữ liệu sai. Chỉ Client đang được chọn điều khiển mới được đổi clipboard Server. Không tự động ghi đè clipboard khi vừa kết nối hoặc vừa đổi Client; không gửi vòng lặp qua lại.

- Chương trình chạy thử (`Demo`, `Issue4Test`, `Issue12Test`, `Issue16Test`, `Issue17Test`, `Issue49ClipboardTest`): xem [demo/README.md](demo/README.md).

- Chạy trên 2 máy trong cùng mạng LAN:
  1. Hai máy nối cùng một mạng Wi-Fi/LAN.
  2. Trên máy Server, mở `ServerApp`, chọn tab **Mạng LAN** và kiểm tra địa chỉ IP LAN (có thể nhập tay IP từ `ipconfig`, ví dụ `192.168.1.10`), rồi bấm **Bật Server**. Nếu Windows Firewall hỏi, cho phép Java/JDK ở mạng riêng.
  3. Trên máy Client, chạy `App`, nhập địa chỉ IP LAN đó vào ô **Địa chỉ IP máy chủ**, cổng `12345`, PIN, rồi bấm **Kết nối**.
  4. Nếu không kết nối được: kiểm tra firewall của máy Server và thử `ping <IP máy Server>` từ máy Client.

- Chạy qua mạng khác bằng Tailscale:
  1. Cài Tailscale trên Server và Client; đăng nhập cả hai vào cùng mạng Tailscale (tailnet).
  2. Trên máy Server, mở `ServerApp`, chọn tab **Tailscale**; ô địa chỉ được điền sẵn IP `100.x.x.x` của máy (hoặc nhập tay IP/tên máy Tailscale), rồi bấm **Bật Server**.
  3. Khi tạo chứng chỉ TLS, đặt đúng IP Tailscale trong `$tailscaleIp`. Nếu dùng tên máy Tailscale, đặt đúng tên MagicDNS trong `$tailscaleName`. Tên/IP phải có trong SAN của chứng chỉ vì Client kiểm tra tên máy khi bắt tay TLS. Sau đó chép chứng chỉ `server.cer` mới sang Client theo hướng dẫn TLS.
  4. Trên máy Client, chạy `App`, nhập IP hoặc tên máy Tailscale vào ô **Địa chỉ IP máy chủ**, cổng `12345` và PIN, rồi bấm **Kết nối**.
  5. Tailscale chỉ tạo đường mạng riêng; ứng dụng Server vẫn phải chạy và Windows Firewall phải cho phép Java nhận kết nối.

## Kiểm thử đã chạy

Chi tiết ở `PLAN.md` mục 12. Tóm tắt: đã chạy thử trên 1 máy (loopback) cho giao thức gói tin, chụp/nén/gửi khung hình, bỏ qua khung trùng lặp, thu nhỏ ảnh, tự chỉnh JPEG/FPS, nhiều Client, chọn màn hình, TLS 1.3 + PIN, kiểm thử end-to-end phía Client (`Issue16Test`: T1–T6, T8, T9), phía Server (`Issue17Test`: T1, T2, T6, T8, T9), đồng bộ clipboard (`Issue17Test`: `CLIPBOARD_SET`/`CLIPBOARD_GET`) và gửi vùng thay đổi (`Issue12Test`: T6). Với Issue #45/#47, đã kiểm tra loopback: Server chỉ lắng nghe trên IP đã chọn, gói đầu tiên Server gửi là `CONTROL_START`, Server nhận `SCREEN_INFO`/`FRAME` của Client, gửi được chuột/phím tới Client, bỏ qua sự kiện Client gửi ngược, tắt Server khi Client đang xác thực thì không chấp nhận Client đó, `FrameReceiver` phía Client xử lý đúng sự kiện chuột/phím từ Server. Với Issue #49, đã kiểm tra loopback: Server nhận `CLIPBOARD_SET` hợp lệ từ Client và bỏ qua gói rỗng/sai UTF-8/quá 64 KB mà vẫn sống; Server gửi `CLIPBOARD_DATA` đúng UTF-8 và bỏ qua văn bản rỗng/quá lớn; gói chuột không bị xen với gói clipboard; `FrameReceiver` phía Client nhận và decode đúng `CLIPBOARD_DATA`; `ClipboardWatcher` không gửi văn bản có sẵn/không lặp lại/không gửi ngược văn bản remote, bỏ qua clipboard rỗng, thử lại khi clipboard bận và dừng hẳn sau `close()` (kiểm tra bằng clipboard giả, không thay đổi clipboard thật của máy); trường hợp lần đọc đầu trả `null` (clipboard bận) được kiểm tra riêng trong `Issue49ClipboardTest` (R1–R3): lần đọc thành công đầu tiên chỉ đặt mốc, văn bản cũ có sẵn không bị gửi, văn bản mới gửi đúng một lần. Chưa kiểm thử thật giữa 2 máy LAN (T7).

## Kịch bản demo

1. **Chuẩn bị:** build trên cả 2 máy (hoặc 1 máy), kết nối cùng mạng LAN.
2. **Server:** chạy `ServerApp`, chọn tab **Mạng LAN** (hoặc **Tailscale**), kiểm tra địa chỉ IP, nhập PIN + mật khẩu `server.p12`, bấm **Bật Server**.
3. **Client:** chạy `App`, nhập địa chỉ IP của Server, cổng `12345` và PIN, bấm **Kết nối**.
4. **Tự động điều khiển (Issue #47):** ngay khi Client xác thực đúng PIN, màn hình Client tự hiện trong khung **Màn hình Client đang điều khiển** trên Server, Client hiện thanh đỏ **NGẮT KẾT NỐI NGAY**; không cần bấm nút xác nhận. Server không gửi màn hình của mình cho Client.
5. **T2 – truyền khung hình:** mở/chuyển cửa sổ trên Client; hình trong khung Server cập nhật liên tục và giữ đúng tỷ lệ khi kéo giãn cửa sổ Server.
6. **T3–T5 – điều khiển:** di chuyển chuột, click, gõ phím trong khung màn hình Client trên Server; kiểm tra chuột/phím trên Client thực hiện đúng. Thử chuột/phím trên Client (vùng ngoài thanh đỏ): Server không bị điều khiển.
7. **Nhiều Client:** kết nối Client thứ hai; Client mới tự vào danh sách. Bấm vào từng Client trong danh sách để chuyển sang điều khiển Client đó.
8. **Đồng bộ clipboard (Issue #49):** khi Server đang điều khiển Client, copy một đoạn văn bản trên Server rồi bấm Ctrl+V trên Client (trực tiếp hoặc trong khung điều khiển) → phải dán đúng. Ngược lại, copy văn bản trên Client (hoặc bấm Ctrl+C trong khung điều khiển của Server) rồi bấm Ctrl+V trên Server → phải dán đúng. Thử copy ảnh/tệp: không đồng bộ, kết nối vẫn sống.
9. **T6 – ngắt kết nối / NGẮT KẾT NỐI NGAY:** bấm **NGẮT KẾT NỐI NGAY** trên Client hoặc bấm **Ngắt kết nối**; kết nối đóng ngay, Server xóa Client khỏi danh sách, tự chuyển sang Client còn lại (nếu có) hoặc trở về trạng thái chờ. Server vẫn chạy và nhận Client mới.
10. **T7 – 2 máy LAN:** lặp các bước trên với 2 máy khác nhau.
11. **Hai máy khác mạng:** đăng nhập Tailscale trên cả hai máy; trên Server chọn tab **Tailscale** và bật Server; trên Client nhập IP hoặc tên máy Tailscale vào ô **Địa chỉ IP máy chủ** rồi bấm **Kết nối**.

## Câu hỏi vấn đáp ngắn

**Người 1 – Nguyễn Thiếu Bảo (Server: gói tin, chụp, nén, gửi)**

- Vì sao dùng JPEG? Vì ảnh nén nhẹ, giải nén nhanh, phù hợp truyền màn hình liên tục; ảnh màn hình có nhiều vùng ít đổi màu nên JPEG cho tỷ lệ nén tốt.
- Vì sao mỗi gói có 1 byte loại + 4 byte độ dài? TCP là luồng byte, không giữ ranh giới gói; có độ dài để bên nhận đọc đúng số byte của gói tiếp theo.
- `SCREEN_INFO` để làm gì? Để Client biết kích thước màn hình gốc, tính tỷ lệ hiển thị và quy đổi tọa độ chuột khi ảnh bị thu nhỏ.
- Bỏ qua khung trùng lặp thế nào? So sánh mảng điểm ảnh của khung mới với khung đã gửi gần nhất; giống hệt thì không nén, không gửi.
- Tự điều chỉnh JPEG/FPS ra sao? Đo thời gian gửi một khung; nếu lâu hơn thời gian cho phép thì giảm chất lượng JPEG (0.5–0.8) và giảm FPS (thấp nhất 5); nếu nhanh thì tăng lại.
- Vì sao không gửi lại `SCREEN_INFO` mỗi khung? Kích thước màn hình ít đổi; chỉ gửi 1 lần khi kết nối để tiết kiệm băng thông.

**Người 2 – Võ Quốc Trí (Client: giao diện, nhận, hiển thị)**

- Vì sao dùng `SwingUtilities.invokeLater`? Thành phần Swing chỉ được cập nhật trên luồng giao diện (EDT); luồng nhận khung hình chạy nền nên phải chuyển cập nhật sang EDT.
- Vì sao dùng `SwingWorker` khi kết nối? Để thao tác kết nối (có thể chờ tới 5 giây) không làm treo giao diện.
- Giữ tỷ lệ ảnh thế nào? Tính `scale = min(panelWidth / imageWidth, panelHeight / imageHeight)`, vẽ ảnh căn giữa theo kích thước đã nhân tỷ lệ.
- Vì sao dùng `BufferedInputStream` / `DataInputStream`? Đọc gói hiệu quả qua bộ đệm; `DataInputStream` đọc đúng kiểu dữ liệu nhị phân.
- Vì sao `RemoteClient` là một đối tượng dùng chung? Một kết nối TCP dùng cho cả luồng nhận khung hình và luồng gửi sự kiện.

**Câu hỏi thêm về Issue #45, #47 và #49 (giao diện Server/Client, chiều điều khiển, clipboard)**

- Vì sao Server và Client cần ứng dụng riêng? Vì hai máy đóng vai trò khác nhau: `ServerApp` là máy điều khiển (xem và điều khiển Client), `App` là máy được điều khiển (chia sẻ màn hình của mình). Tách riêng giúp mỗi bên có giao diện đúng chức năng và chạy độc lập trên 2 máy.
- Server điều khiển Client thế nào? Khi Client kết nối và xác thực PIN đúng, Server tự gửi `CONTROL_START`; Client gửi `SCREEN_INFO`/`FRAME`/`FRAME_DELTA` lên Server và nhận lại sự kiện chuột/phím từ Server để thực hiện bằng `Robot`. Gói `CONTROL_STOP` kết thúc chế độ này.
- Vì sao Client không điều khiển được Server? Client không nhận màn hình Server và không gửi được sự kiện chuột/phím lên Server; `ClientSession` bỏ qua mọi gói sự kiện chuột/phím Client gửi và Server không dùng `InputController` khi đang điều khiển Client. Ngoại lệ duy nhất là văn bản clipboard: Client đang được chọn điều khiển được gửi `CLIPBOARD_SET` để đồng bộ clipboard Server (Issue #49).
- Vì sao không cần nút "Điều khiển Client"? Vì Server tự động điều khiển Client ngay khi Client kết nối và xác thực xong (`ClientSession` gửi `CONTROL_START` khi bắt đầu nhận). Server hiển thị sẵn màn hình Client đầu tiên; bấm vào Client khác trong danh sách để đổi. Khi Client ngắt, Server tự chọn Client tiếp theo hoặc trở về trạng thái chờ.
- Vì sao dùng chung kết nối TLS thay vì mở kết nối mới? Đỡ phải xác thực lại, đảm bảo dữ liệu vẫn được mã hóa và chỉ cần mở một cổng 12345 trên firewall.
- Client ngắt kết nối khi đang bị điều khiển thế nào? Client hiện thanh luôn nổi trên cùng (`setAlwaysOnTop(true)`) có nút **NGẮT KẾT NỐI NGAY**. Bấm nút thì Client đóng socket; Server nhận `EOFException`, dọn phiên và dừng điều khiển.
- Làm sao Client vẫn dùng được chuột khi Server đang điều khiển? Thanh ngắt kết nối là cửa sổ riêng luôn nổi trên cùng, không phụ thuộc chuột đang bị Server điều khiển; người dùng máy Client vẫn có thể bấm nút hoặc đóng thanh.
- Vì sao Server UI có tab LAN/Tailscale và ô nhập IP? Vì Server chỉ lắng nghe trên đúng địa chỉ người dùng chọn; Client chỉ cần nhập địa chỉ đó cùng PIN để kết nối (giống ID và mật khẩu của UltraViewer).
- Tắt Server khi Client đang xác thực thì sao? Server lưu các kết nối đang bắt tay/xác thực vào `pendingClients`; khi tắt, Server đóng cổng, đóng các kết nối này và chỉ thêm `ClientSession` vào danh sách khi Server còn chạy, nên kết nối đang xác thực không được chấp nhận nữa.
- Đồng bộ clipboard hoạt động thế nào (Issue #49)? Mỗi bên chạy `ClipboardWatcher` trên luồng nền, đọc clipboard khoảng 400 ms/lần. Khi văn bản trên máy đổi khác mốc `baseline`, bên đó gửi sang máy kia: Server gửi `CLIPBOARD_DATA`, Client gửi `CLIPBOARD_SET` (dùng chung `synchronized(out)` với luồng gửi khung hình/sự kiện để gói không xen nhau). Bên nhận ghi vào clipboard máy mình và cập nhật `baseline` trước khi ghi nên không gửi ngược (chống lặp).
- Vì sao chỉ đồng bộ văn bản thuần, tối đa 64 KB? Vì `ClipboardCodec` chỉ mã hoá UTF-8 và giới hạn 64 KB (`MAX_CLIPBOARD_BYTES`) để tránh gói quá lớn làm treo/lag TCP; ảnh/tệp/dữ liệu sai UTF-8 bị bỏ qua, không làm hỏng kết nối.
- Clipboard bận thì sao? `ClipboardText.writeText` trả `false` khi clipboard đang bị ứng dụng khác chiếm; watcher giữ `pendingRemote` và thử lại ở lần poll sau, không cập nhật `baseline` khi chưa ghi được. Nếu lần đọc đầu tiên lúc `start()` trả `null` (clipboard bận), watcher giữ trạng thái chưa có mốc (`hasBaseline = false`); lần đọc thành công đầu tiên chỉ dùng để đặt mốc nên không gửi văn bản có sẵn từ trước kết nối.
- Vì sao không tự gửi clipboard ngay khi vừa kết nối/đổi Client? Để không tự động ghi đè clipboard của máy kia khi chưa có thao tác copy; watcher lấy clipboard hiện tại làm mốc và chỉ gửi khi văn bản thay đổi sau đó.
- Client có gửi được clipboard khi chưa bị điều khiển không? Không. Client chỉ bật watcher sau khi nhận `CONTROL_START` và tắt khi `CONTROL_STOP`/ngắt kết nối; Server chỉ nhận `CLIPBOARD_SET` từ đúng `controlledSession` đang được chọn.

**Người 3 – Mai Quốc Lợi (Server: kết nối, nhận sự kiện, giả lập)**

- `Robot` dùng để làm gì? Giả lập chuột/bàn phím ở cấp hệ điều hành (`mouseMove`, `mousePress`, `keyPress`, ...).
- Vì sao kiểm tra tọa độ chuột trong màn hình? Tránh lỗi khi Client gửi tọa độ ngoài vùng màn hình Server.
- Vì sao mỗi Client cần luồng `EventReceiver` riêng? Để đọc sự kiện liên tục, không chặn luồng gửi khung hình và luồng nhận Client mới.
- Xử lý khi Client ngắt đột ngột thế nào? Bắt `EOFException` / `IOException`, đóng socket và dừng các luồng của Client đó; Server vẫn nhận Client mới.
