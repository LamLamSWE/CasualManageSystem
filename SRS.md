# SRS — Hệ thống quản lý nhân sự nhà hàng, khách sạn

**Phiên bản:** Bản dự thảo để xác nhận nghiệp vụ  
**Trạng thái:** Yêu cầu nghiệp vụ là bản dự thảo, chưa phải baseline phê duyệt. Mã nguồn cho hạ tầng và một phần Phase 3 đã được triển khai; trạng thái thực hiện được phân biệt bên dưới với trạng thái yêu cầu.

## 1. Mục đích và phạm vi

SRS này mô tả yêu cầu cho ứng dụng Desktop quản lý Casual, ca làm việc, sự kiện ra/vào cổng, xác nhận giờ công và dữ liệu phục vụ tính lương. Nền tảng triển khai hiện tại: Java Swing Client, TCP Socket/JSON, Java Server, JDBC và XAMPP MariaDB trên cổng 3307; phpMyAdmin là công cụ quản trị. Client không truy cập Database.

Phạm vi cốt lõi gồm tài khoản/RBAC, hồ sơ nhân sự, nhu cầu và ca, đăng ký/phân công, mã xác thực động, sự kiện check-in/check-out do Security xác nhận danh tính, HOD xác nhận giờ làm thực tế, HR rà soát và Accounting xử lý dữ liệu lương.

Các chức năng QR/Webcam/ZXing, ứng dụng mobile, Web/REST, Cloud Storage, sinh trắc học và nhận diện khuôn mặt không thuộc phạm vi. KYC ảnh giấy tờ, nghỉ phép, đổi ca, quota/ngân sách, thông báo, đánh giá, xuất file ngân hàng và các quy tắc thuế/lương chưa được xác nhận.

## 2. Stakeholders và Actors

- **Casual Staff:** hồ sơ, ca đã phân công, yêu cầu/xem mã theo từng sự kiện, trạng thái chấm công và dữ liệu cá nhân được phép xem.
- **Security:** nhập mã; xem thông tin tối thiểu cần thiết để đối chiếu trực tiếp; xác nhận khớp/không khớp. Không sửa giờ công đã ghi nhận.
- **HOD:** xác định nhu cầu, tạo ca, phân công Casual, xác nhận thời gian làm việc thực tế.
- **HR:** quản lý hồ sơ nhân sự/Casual; rà soát giờ công và ngoại lệ; phối hợp với Accounting.
- **Accounting:** xử lý dữ liệu giờ công đã được xác nhận và lập bảng lương theo chính sách được duyệt.
- **Admin:** tài khoản, role, cấu hình hệ thống và thao tác kỹ thuật; không mặc định duyệt tuyển dụng/bảng lương.

## 3. Quy ước trạng thái yêu cầu

- **CONFIRMED:** người dùng đã xác nhận trực tiếp hoặc là ràng buộc trong master prompt.
- **PROPOSED:** đề xuất để người dùng duyệt; chưa được triển khai như quy tắc chính thức.
- **TBD:** thiếu quyết định; không suy diễn thành hành vi hệ thống.
- **OUT OF SCOPE:** loại khỏi baseline hiện tại.

## 4. Business Requirements

| ID | Yêu cầu | Trạng thái |
|---|---|---|
| BR-01 | Lưu tập trung hồ sơ, ca/phân công, sự kiện chấm công, giờ công đã xác nhận và dữ liệu lương trên MariaDB ở phía Server. | CONFIRMED (local platform updated by user's explicit choice) |
| BR-02 | Server xác thực người dùng, kiểm tra RBAC và mọi quy tắc nghiệp vụ; Client không kết nối Database. | CONFIRMED |
| BR-03 | Dynamic Numeric Verification Code thay Dynamic QR Code. | CONFIRMED |
| BR-04 | Mỗi sự kiện check-in hoặc check-out yêu cầu mã riêng 6 chữ số, hiệu lực 60 giây; mã mới thu hồi mã cũ cho cùng event; Casual polling trạng thái mỗi 5 giây khi màn hình mở. | CONFIRMED |
| BR-05 | Security đối chiếu trực tiếp Casual với thông tin được Server trả về; chỉ sau khi Security xác nhận khớp, Server mới ghi nhận sự kiện. Không dùng sinh trắc học. | CONFIRMED |
| BR-06 | Security ghi nhận thời điểm ra/vào cổng; HOD xác nhận thời gian làm việc thực tế. Hai loại dữ liệu không được đồng nhất. | CONFIRMED |
| BR-07 | Chỉ giờ công đã được xác nhận mới được dùng làm đầu vào tính lương. | CONFIRMED |
| BR-08 | Mọi sửa đổi quan trọng có thể truy vết; chi tiết audit và lưu trữ cần khóa trong thiết kế dữ liệu. | CONFIRMED / chi tiết TBD |

## 5. Functional Requirements

### 5.1 Tài khoản và phân quyền

- **FR-AUTH-01 (CONFIRMED):** Người dùng đăng nhập bằng tài khoản được cấp; Server xác thực và trả vai trò/quyền cần thiết cho Client.
- **FR-AUTH-02 (CONFIRMED):** Server kiểm tra quyền cho từng thao tác; Client không được tự quyết định quyền nghiệp vụ.
- **FR-AUTH-03 (IMPLEMENTED):** Mật khẩu lưu dạng BCrypt hash (cost 12 hiện tại), không plaintext; input tối đa 72 UTF-8 bytes để tránh BCrypt truncation. Không ghi mật khẩu/mã vào log. Cấu hình cost/requirements cần xem xét lại khi benchmark.
- **FR-AUTH-04 (PARTIALLY CONFIRMED):** Sau 5 lần đăng nhập sai trong 10 phút, tạm chặn đăng nhập trong 10 phút. Khôi phục mật khẩu và OTP vẫn TBD. Phạm vi đếm theo tên đăng nhập chuẩn hóa và lưu trạng thái trong RAM là ASSUMPTION triển khai; không khóa trạng thái tài khoản hay các chức năng khác.
- **FR-AUTH-05 (PROVISIONAL IMPLEMENTATION):** Session in-memory, idle sliding timeout 30 phút, một session/account, login mới thu hồi session cũ, logout idempotent; token chỉ lưu dạng SHA-256 digest phía Server. Các mặc định này triển khai tạm thời cho Phase 2, chưa được duyệt làm yêu cầu chính thức; absolute TTL/persistence TBD.

### 5.2 Hồ sơ nhân sự

- **FR-HR-01 (CONFIRMED):** Người có quyền thêm, xem, cập nhật, tìm kiếm Casual và thông tin bộ phận/vị trí.
- **FR-HR-02 (CONFIRMED):** Tài khoản, hồ sơ và trạng thái Casual được Server kiểm tra trước đăng ký ca hoặc yêu cầu mã.
- **FR-HR-03 (CONFIRMED):** Có thông tin ảnh hồ sơ tùy chọn để Security đối chiếu trực tiếp; cách lưu ảnh, giới hạn kích thước, thời hạn lưu và quyền truy cập là TBD.
- **FR-HR-04 (PARTIALLY CONFIRMED):** Phase 3 lưu mã nhân viên, họ tên, bộ phận, vị trí và trạng thái hoạt động. Chưa thu thập phone/email, KYC hoặc giấy tờ định danh.
- **FR-HR-05 (CONFIRMED):** Hồ sơ được ngừng hoạt động thay vì xóa cứng để bảo toàn lịch sử; ảnh hồ sơ được hoãn khỏi đợt Phase 3 đầu do nơi lưu, giới hạn và retention chưa chốt.
- **FR-HR-06 (CONFIRMED):** Liên kết tài khoản là tùy chọn; Admin cấp tài khoản, HR quản lý hồ sơ và có thể liên kết tài khoản có role CASUAL. Một employee tối đa liên kết một account và ngược lại.
- **FR-HR-07 (CONFIRMED):** HR có thể xem audit event thuộc employee/department/position do chính account HR hiện tại tạo; Server tự áp bộ lọc actor và entity.

### 5.3 Nhu cầu, ca và phân công

- **FR-SHIFT-01 (CONFIRMED):** HOD tạo nhu cầu/ca và chỉ định số lượng, bộ phận/vị trí, thời gian kế hoạch theo mô hình nghiệp vụ đã chốt.
- **FR-SHIFT-02 (CONFIRMED):** Casual xem ca và gửi đăng ký; đăng ký không đồng nghĩa đã được phân công.
- **FR-SHIFT-03 (CONFIRMED):** HOD chịu trách nhiệm phân công Casual vào ca.
- **FR-SHIFT-04 (PROPOSED):** Hạn chế Casual đăng ký hoặc được phân công trùng giờ; quy tắc kiểm tra trùng và xử lý ngoại lệ cần xác nhận.
- **FR-SHIFT-05 (TBD):** Phê duyệt ca/nhu cầu, hủy đăng ký, hủy phân công, no-show, số lượng tối đa và thời hạn rút đăng ký.

### 5.4 Mã xác thực và chấm công

- **FR-ATT-01 (CONFIRMED):** Server tạo mã động sau khi Casual đã đăng nhập và chọn ca/phân công đủ điều kiện.
- **FR-ATT-02 (CONFIRMED):** Mỗi sự kiện check-in/check-out yêu cầu một mã riêng gắn với một Casual và phân công (phương án A).
- **FR-ATT-03 (CONFIRMED):** Mã gồm 6 chữ số, hiệu lực 60 giây; cấp mã mới thu hồi mã cũ cho cùng Casual + assignment + event. Challenge xác nhận Security có TTL 2 phút. Khi Security báo không khớp, thu hồi mã và yêu cầu mã mới.
- **FR-ATT-03a (CONFIRMED):** Giới hạn 10 lần sai trên mỗi tài khoản Security trong cửa sổ 10 phút; sau đó chỉ khóa chức năng xác thực mã chấm công trong 10 phút, không khóa đăng nhập hoặc các chức năng khác của tài khoản. Không áp dụng giới hạn riêng “3 lần sai/mã”: mã sai không ánh xạ được tới `code_id`, và mã hợp lệ bị thu hồi ngay khi Security báo mismatch.
- **FR-ATT-04 (CONFIRMED):** Security Client gửi mã đến Server qua TCP; chỉ Server xác thực mã và xác định Casual/ca liên quan.
- **FR-ATT-05 (CONFIRMED):** Nếu hợp lệ, Server trả cho Security thông tin tối thiểu để đối chiếu: tên hiển thị, mã nhân viên nội bộ, ảnh nếu có, bộ phận/vị trí và ca liên quan.
- **FR-ATT-06 (CONFIRMED):** Security trực tiếp so sánh thông tin được hiển thị với người đang có mặt, sau đó xác nhận khớp hoặc không khớp. Không có nhận diện khuôn mặt hoặc sinh trắc học.
- **FR-ATT-07 (CONFIRMED):** Server chỉ ghi AttendanceEvent và tiêu thụ mã sau khi nhận xác nhận khớp từ Security. Xác thực/tiêu thụ mã phải chống replay và xử lý đồng thời nguyên tử.
- **FR-ATT-08 (CONFIRMED):** Server trả `verificationId` sau bước kiểm tra mã; challenge được reserve tối đa 2 phút. Khi hết hạn, challenge không thể tạo sự kiện; mã/challenge hết hạn cần xin mã mới theo trạng thái Server.
- **FR-ATT-09 (CONFIRMED):** Security chỉ ghi nhận thời điểm sự kiện tại cổng; không tự xác nhận thời gian làm thực tế.
- **FR-ATT-10 (CONFIRMED):** Casual Client polling trạng thái mỗi 5 giây khi màn hình trạng thái đang mở; backoff khi lỗi/nền còn TBD.
- **FR-ATT-11 (CONFIRMED/TBD):** Server xác định event type tiếp theo từ trạng thái hiện tại; cửa sổ giờ hợp lệ, ca qua đêm, sự kiện lặp, thiếu sự kiện và sửa sự kiện vẫn TBD.
- **FR-ATT-12 (CONFIRMED):** Nếu không có ảnh, Security đối chiếu mã nhân viên/tên/bộ phận/ca với thẻ nhân viên nội bộ; nếu thiếu thẻ, HOD/HR xác minh thủ công theo căn cứ nội bộ độc lập và ghi ngoại lệ. Nếu không đủ căn cứ, không ghi event. Cách liên hệ, người được phân quyền, căn cứ thay thế và audit detail cần hoàn thiện.
- **FR-ATT-13 (OUT OF SCOPE):** Quét QR/Webcam, Mobile QR, ZXing, sinh trắc học, nhận diện khuôn mặt.

### 5.5 Timesheet và payroll

- **FR-TS-01 (CONFIRMED):** HOD kiểm tra và xác nhận giờ làm thực tế theo quy trình được thống nhất.
- **FR-TS-02 (CONFIRMED):** HR rà soát dữ liệu chấm công/xác nhận theo trách nhiệm được phân quyền; các điều chỉnh cần có lịch sử.
- **FR-TS-03 (CONFIRMED):** Accounting nhận giờ công đã xác nhận để kiểm tra và lập bảng lương.
- **FR-TS-04 (TBD):** Cách xử lý giờ công bất thường, thiếu check-in/out, tăng ca, làm tròn, khoảng giờ làm thực tế và người duyệt điều chỉnh.
- **FR-PAY-01 (CONFIRMED):** Có khả năng tổng hợp giờ công hợp lệ và lập/tra cứu bảng lương theo vai trò Accounting.
- **FR-PAY-02 (TBD):** Kỳ lương, đơn giá, công thức, thuế, phụ cấp/khấu trừ, cấp phê duyệt, chi trả và phiếu lương.
- **FR-PAY-03 (OUT OF SCOPE until approved):** Tự động trừ thuế 10%, xuất file ngân hàng, GM/Financial Controller approval.

### 5.6 Quản trị

- **FR-ADM-01 (CONFIRMED):** Admin quản lý tài khoản, role, quyền và cấu hình trong phạm vi được cấp.
- **FR-ADM-02 (CONFIRMED):** Thao tác quan trọng có thể được truy vết; danh sách event/audit retention cần xác nhận.
- **FR-ADM-03 (CONFIRMED):** Admin có thể tra cứu audit event cho toàn bộ account/role/status, employee, department/position, liên kết Casual và system bootstrap.

## 6. Non-Functional Requirements

- **NFR-ARCH-01 (CONFIRMED):** Desktop-only; Swing Client – TCP Socket – Java Server – JDBC – MariaDB for the current XAMPP demo environment.
- **NFR-ARCH-02 (CONFIRMED):** Tách Presentation, Network, Business Logic, Data Access và Database; không đặt SQL trong Swing UI.
- **NFR-NET-01 (CONFIRMED):** Framing message tường minh, `requestId`, timeout, lỗi kết nối và hỗ trợ nhiều Client; chi tiết giao thức ở `TCP-Protocol.md`.
- **NFR-NET-02 (PROPOSED):** Dùng tiền tố 4 byte unsigned big-endian + JSON UTF-8; frame cap đề xuất 1 MiB. Timeout và giới hạn cần duyệt/kiểm thử theo `TCP-Protocol.md`.
- **NFR-SEC-01 (CONFIRMED):** Mật khẩu/mã không được ghi log; Server kiểm tra đầu vào/quyền; dùng PreparedStatement và transaction khi cần.
- **NFR-SEC-02 (PROPOSED):** Lưu mã bằng HMAC/hash có khóa phía Server thay vì plaintext; thiết kế khóa, backup và rotation TBD. Mã sáu chữ số đã chốt có entropy thấp, nên HMAC khóa và giới hạn thử sai đặc biệt quan trọng.
- **NFR-SEC-02a (PROPOSED):** Lưu lịch sử attempt cần thiết để áp giới hạn theo Security account qua nhiều Client/kết nối; không lưu giá trị mã thô. Khi đủ ngưỡng, chỉ khóa chức năng xác thực mã; thời hạn lưu attempt và cách đồng bộ/đặt thời điểm khóa trong tình huống đồng thời còn TBD.
- **NFR-SEC-03 (PROPOSED):** Bật TLS trên TCP và cấu hình/chấp nhận chứng chỉ trước khi cho Client kết nối qua LAN; demo loopback có thể dùng TCP không TLS. Đây là đề xuất bảo mật, chưa được duyệt baseline.
- **NFR-SEC-04 (IMPLEMENTED):** Mật khẩu lưu dạng BCrypt hash; BCrypt cost 12 là cấu hình triển khai ban đầu, giới hạn input 72 UTF-8 bytes để tránh truncation. Login lockout áp dụng 5 lần sai/10 phút, chặn 10 phút; trạng thái chỉ ở RAM nên restart Server xóa bộ đếm. Không mở Server ra LAN.
- **NFR-SEC-05 (IMPLEMENTED):** Khi TLS chưa triển khai, cấu hình Server chỉ cho bind vào loopback; không cho phép bind LAN bằng plaintext TCP.
- **NFR-UI-01 (CONFIRMED):** Network/DB không chạy trên Swing Event Dispatch Thread; có loading/success/error.
- **NFR-DATA-01 (CONFIRMED):** PK/FK, unique/index hợp lý, transaction; thời điểm sự kiện do Server ghi nhận.
- **NFR-TEST-01 (CONFIRMED):** Kiểm thử localhost và LAN là tiêu chí riêng; không suy diễn kết quả LAN từ localhost.
- **NFR-PERF-01 (TBD):** Số lượng client đồng thời, giới hạn thời gian phản hồi, dung lượng dữ liệu và SLA cần xác nhận; chưa có số liệu hiệu năng.

## 7. Quy tắc nghiệp vụ và trạng thái

| Quy tắc | Trạng thái |
|---|---|
| Security ghi nhận sự kiện tại cổng; HOD xác nhận giờ làm thực tế. | CONFIRMED |
| Security phải xác nhận đối chiếu danh tính trước khi Server ghi sự kiện. | CONFIRMED |
| Mỗi event dùng mã riêng; A gắn mã với Casual + assignment; mã mới thu hồi mã cũ cho cùng event. | CONFIRMED |
| Mã có 6 chữ số và hết hạn sau 60 giây. | CONFIRMED |
| Challenge Security hết hạn sau 2 phút; Security báo không khớp thì mã bị thu hồi và Casual xin mã mới. | CONFIRMED |
| 10 lần sai trên mỗi Security account trong 10 phút dẫn đến khóa chức năng xác thực mã 10 phút; không có giới hạn riêng 3 lần/mã; challenge TTL 2 phút; mismatch thu hồi mã. | CONFIRMED |
| Server chọn event type hợp lệ từ trạng thái; không tin event type tùy ý từ Client. | CONFIRMED; cửa sổ thời gian/ngoại lệ TBD |
| Security đối chiếu trực tiếp; không ảnh thì dùng thẻ nhân viên, thiếu thẻ thì HOD/HR xác minh thủ công và ghi ngoại lệ. | CONFIRMED; chi tiết audit/contact TBD |
| Casual Client polling mỗi 5 giây khi màn hình trạng thái mở. | CONFIRMED; backoff/timeout TBD |
| Công thức, thuế, đơn giá và approval chain chưa xác nhận. | TBD |

## 8. Giới hạn nguồn và giả định

- DOCX mô tả giai đoạn phân tích/thiết kế; chưa có bằng chứng triển khai hoặc kiểm thử.
- PDF Gemini được xác nhận đúng nguồn nhưng chỉ dùng làm tham khảo; các đề xuất QR, mobile, cloud, quota, 10% thuế và GM approval không được coi là bắt buộc.
- Mô hình A và các tham số 6 chữ số/60 giây đã được chọn; ERD và protocol vẫn là dự thảo ở phần challenge, lưu ảnh, chống thử sai và ngoại lệ giờ công.

## 9. Tiêu chí nghiệm thu cho giai đoạn thiết kế

- Mỗi yêu cầu có ID, trạng thái và Actor/Use Case liên quan.
- Luồng Security tách rõ kiểm tra mã → hiển thị hồ sơ → Security đối chiếu → Security xác nhận → Server ghi sự kiện.
- Không có điểm nào dùng QR/Webcam/ZXing hoặc nhận diện sinh trắc học.
- ERD lưu riêng sự kiện cổng và dữ liệu giờ công thực tế đã xác nhận.
- Protocol xác định framing, correlation ID, lỗi, timeout, polling và hai bước xác thực danh tính.
- Quy tắc chưa được quyết định tiếp tục đánh dấu TBD; không được code hóa thành chính sách.

## 10. Quyết định đã chốt và các chính sách còn TBD

### 10.1 Mô hình mã

**Đã chốt A:** mỗi mã gắn với một Casual + phân công + event type. A cho phép Server trả đúng hồ sơ và tăng khả năng truy vết. B (mã dùng chung trong ca) ít mã hơn nhưng cần bước chọn Casual và tăng nguy cơ ghi nhầm người; không thuộc baseline.

### 10.2 Độ dài và thời hạn

**Đã chốt 6 chữ số / 60 giây.** Ưu điểm: ngắn, nhập thủ công thuận tiện, hạn ngắn. Hạn chế: chỉ có một triệu tổ hợp nên phải bổ sung giới hạn thử sai và chống dò. Đã chốt 10 lần sai/account Security/10 phút, sau đó khóa riêng chức năng xác thực mã 10 phút. Không áp dụng giới hạn riêng 3 lần/mã: mã sai không xác định được bản ghi mã để đếm; mismatch của mã hợp lệ thu hồi mã ngay lần đầu. 8 chữ số sẽ tăng độ khó đoán nhưng tốn thời gian nhập hơn; không dùng trong baseline hiện tại.

### 10.3 Cấp lại và thử sai

- **Cấp lại mã — đã chốt:** cấp mới thu hồi mã cũ cho cùng assignment + event; giảm nguy cơ replay nhưng Casual phải dùng mã mới.
- **Giới hạn thử sai — đã chốt:** 10 lần sai/account Security/10 phút, sau đó khóa chức năng xác thực mã chấm công trong 10 phút. Không áp dụng giới hạn riêng 3 lần/mã vì mã sai không thể ánh xạ tới `code_id`; mismatch của mã hợp lệ đã thu hồi mã ngay lần đầu.
- **Phạm vi khóa — đã chốt:** chỉ khóa chức năng xác thực mã chấm công; đăng nhập và các chức năng khác của Security không bị khóa.
- **Challenge — đã chốt:** sau khi mã hợp lệ, Security có 2 phút để hoàn tất đối chiếu; challenge hết hạn thì không ghi event và Casual cần bắt đầu lại theo trạng thái Server.
- **Không khớp danh tính — đã chốt:** không ghi sự kiện thành công; thu hồi mã và yêu cầu Casual xin mã mới. Giảm nguy cơ chia sẻ nhưng làm Casual phải tạo mã mới.

### 10.4 Xác định check-in/out và ảnh hồ sơ

- **Sự kiện — đã chốt:** Server xác định Check-in/Check-out từ trạng thái; Client không tự chọn loại event. Ưu điểm: giảm lỗi/chỉnh sửa tùy ý; hạn chế: phải hoàn thiện quy tắc thiếu/lặp/ca qua đêm.
- **Không có ảnh — đã chốt:** trước tiên đối chiếu mã nhân viên/tên/bộ phận/ca với thẻ nội bộ; nếu thiếu thẻ, HOD/HR xác minh thủ công theo căn cứ nội bộ độc lập và ghi ngoại lệ. Nếu không đủ căn cứ thì không ghi event. Cách này không đòi hỏi sinh trắc học/ảnh bắt buộc; đánh đổi là ngoại lệ mất thời gian và phụ thuộc HOD/HR. Yêu cầu ảnh bắt buộc trước khi nhận ca không được chọn.

### 10.5 Polling

**Đã chốt polling mỗi 5 giây khi màn hình trạng thái đang mở.** Chu kỳ này phản hồi nhanh hơn nhưng phát sinh nhiều request hơn polling 10 giây; backoff khi lỗi/màn hình nền và ngưỡng timeout còn TBD.

## 11. Trạng thái triển khai Phase 3

- Đã có HR Server handlers và Swing UI cho tìm kiếm/tạo/cập nhật nhân viên; tạo/cập nhật/ngừng hoạt động bộ phận và vị trí; liên kết nhân viên với tài khoản hiện có có role `CASUAL`.
- Đã có Admin Server handlers và Swing UI cho liệt kê/tạo tài khoản, cập nhật trạng thái và role. Mật khẩu mới được BCrypt-hash; các bảo vệ cho Admin đang thao tác và Admin cuối cùng được thực thi phía Server.
- Các thay đổi trên dùng schema hiện có; không thêm migration hay cột để đáp ứng riêng code.
- `mvn clean test` gần nhất thành công. Kết nối JDBC và kiểm tra schema identity/HR đã thành công trên MariaDB XAMPP cục bộ.
- Phạm vi audit, thiết kế V003, quyền query (Admin xem toàn bộ; HR xem event HR do mình tạo), và bootstrap event `SYSTEM` đã được duyệt; migration V003 đã áp dụng và JDBC/schema validation thành công. Retention TBD, không có automatic purge.
- Mutation CRUD/link end-to-end chưa được xác minh trên DB thật; chưa có tài khoản Admin bootstrap. Vì vậy Phase 3 chưa được nghiệm thu hoàn tất; Phase 4 chưa bắt đầu.
