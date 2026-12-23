# Use Cases và Sequence Diagram

**Trạng thái:** Bản dự thảo theo các quyết định đã xác nhận; các TBD vẫn mở.  
**Ràng buộc:** Desktop Java Swing, TCP Socket, Java Server, JDBC/MariaDB (XAMPP port 3307). Chấm công bằng mã số động; không QR, webcam hay sinh trắc học.

## 1. Actors

| Actor | Mục tiêu |
|---|---|
| Casual Staff | Quản lý thông tin được phép, đăng ký ca, xem phân công, yêu cầu mã cho từng sự kiện, xem trạng thái bằng polling. |
| Security | Nhập mã, nhận thông tin Casual/ca, đối chiếu trực tiếp, xác nhận hoặc từ chối, ghi nhận ra/vào cổng qua Server. |
| HOD | Tạo nhu cầu/ca, phân công Casual, xác nhận thời gian làm việc thực tế. |
| HR | Quản lý hồ sơ; rà soát timesheet và xử lý ngoại lệ trong quyền hạn. |
| Accounting | Tiếp nhận giờ công đã xác nhận và lập bảng lương theo chính sách được duyệt. |
| Admin | Quản trị tài khoản, role, cấu hình và hoạt động kỹ thuật; không mặc định phê duyệt nghiệp vụ. |

## 2. Danh mục Use Case

| ID | Use Case | Actor chính | Trạng thái |
|---|---|---|---|
| UC-AUTH-01 | Đăng nhập/đăng xuất | Tất cả | Confirmed; chi tiết khôi phục mật khẩu TBD |
| UC-HR-01 | Quản lý hồ sơ Casual | HR; Casual theo quyền | Confirmed mức tổng thể |
| UC-SHIFT-01 | Tạo nhu cầu và ca | HOD | Confirmed mức tổng thể |
| UC-SHIFT-02 | Đăng ký ca | Casual | Confirmed |
| UC-SHIFT-03 | Phân công Casual vào ca | HOD | Confirmed |
| UC-ATT-01 | Yêu cầu mã cho sự kiện kế tiếp | Casual | Confirmed |
| UC-ATT-02 | Xác thực mã, đối chiếu danh tính và ghi nhận sự kiện cổng | Security | Confirmed |
| UC-ATT-03 | Tra cứu trạng thái chấm công bằng polling | Casual | Confirmed; polling mỗi 5 giây khi màn hình mở |
| UC-TS-01 | Xác nhận giờ làm thực tế | HOD | Confirmed |
| UC-TS-02 | Rà soát giờ công và điều chỉnh có lưu vết | HR | Confirmed mức tổng thể; workflow TBD |
| UC-PAY-01 | Lập bảng lương từ giờ công hợp lệ | Accounting | Confirmed mức tổng thể; công thức TBD |
| UC-ADM-01 | Quản lý tài khoản và quyền | Admin | Confirmed mức tổng thể |
| UC-ADM-02 | Tra cứu toàn bộ lịch sử audit | Admin | Confirmed; phân trang tối đa 100 |
| UC-HR-02 | Tra cứu audit thao tác HR của chính mình | HR | Confirmed; chỉ sự kiện HR do account hiện tại tạo |

## 3. Mô tả Use Case

### UC-HR-01 — Quản lý hồ sơ Casual (Phase 3 baseline)

- **Actor chính:** HR.
- **Tiền điều kiện:** HR đã đăng nhập; migration V001 và V002 đã được áp dụng.
- **Luồng hiện triển khai:** HR tìm kiếm theo mã/tên và lọc theo trạng thái/bộ phận/vị trí; tạo/cập nhật hồ sơ với mã nhân viên, họ tên, bộ phận, vị trí và trạng thái `ACTIVE`/`INACTIVE`; tạo/cập nhật/ngừng hoạt động bộ phận và vị trí; liên kết hồ sơ với tài khoản hiện có có role `CASUAL`. Không xóa cứng hồ sơ hoặc catalog.
- **Quy tắc:** Mã nhân viên được chuẩn hóa chữ hoa; phải chọn bộ phận/vị trí đang hoạt động khi tạo hoặc đổi liên kết. Pagination mặc định 50, tối đa 200 dòng là giới hạn kỹ thuật.
- **Đã triển khai trong mã nguồn:** kiểm tra role `HR` ở Server cho các thao tác trên; liên kết được thực hiện transactionally và không cho một tài khoản/hồ sơ liên kết trùng.
- **Audit:** thay đổi thành công được ghi cùng transaction; migration V003 đã tạo. Audit history UI/API và phân quyền đã triển khai trong mã nguồn. Retention TBD, không có automatic purge. Ảnh hồ sơ, contact/KYC và Casual tự cập nhật hồ sơ chưa thuộc baseline Phase 3.

### UC-ADM-01 — Quản lý tài khoản và quyền

- **Actor chính:** Admin.
- **Luồng hiện triển khai:** Admin liệt kê tài khoản, tạo tài khoản mới với mật khẩu BCrypt và role, cập nhật trạng thái tài khoản, và cập nhật role qua Server. Không có xóa cứng.
- **Bảo vệ:** Server kiểm tra role Admin; Admin không thể vô hiệu hóa chính mình hoặc tự gỡ role `ADMIN`; không thể vô hiệu hóa hoặc gỡ role `ADMIN` khỏi Admin cuối cùng.
- **Giới hạn nghiệm thu:** chức năng đã được biên dịch và kiểm thử ở cấp handler/service, nhưng chưa chạy mutation end-to-end trên database người dùng; ứng dụng yêu cầu đã bootstrap tài khoản Admin trước khi đăng nhập.
- **Audit:** quyền truy vấn đã chốt; audit UI/API đã triển khai trong mã nguồn và cần migration V003 trên MariaDB để chạy.

### UC-ADM-02 — Tra cứu lịch sử audit

- **Actor chính:** Admin.
- **Luồng:** Admin yêu cầu audit history; Server kiểm tra role và trả các sự kiện theo trang, mới nhất trước.
- **Phạm vi:** Toàn bộ account/role/status, employee, department/position, liên kết Casual và system bootstrap events.
- **Bảo vệ:** Không lưu/hiển thị password, password hash, mã xác thực hoặc session token.

### UC-HR-02 — Tra cứu audit HR của chính mình

- **Actor chính:** HR.
- **Luồng:** HR yêu cầu audit history; Server chỉ trả các sự kiện `EMPLOYEE`, `DEPARTMENT`, `POSITION` do account HR hiện tại tạo.
- **Bảo vệ:** Bộ lọc actor và entity áp dụng ở repository Server; Client không gửi actor ID để chọn dữ liệu.

### UC-ATT-01 — Yêu cầu mã cho sự kiện kế tiếp

- **Actor chính:** Casual Staff.
- **Mục tiêu:** Nhận mã động để dùng cho một sự kiện check-in hoặc check-out của phân công hợp lệ.
- **Tiền điều kiện:** Casual đã đăng nhập; phân công tồn tại và thuộc Casual; tài khoản đang ở trạng thái cho phép.
- **Kích hoạt:** Casual chọn ca/phân công và yêu cầu mã.
- **Luồng chính:**
  1. Client gửi assignment/shift ID đến Server.
  2. Server xác thực phiên, quyền, Casual, phân công và trạng thái chấm công.
  3. Server xác định sự kiện được phép cấp mã từ trạng thái hiện tại; Client không tự chọn check-in/out.
  4. Server tạo mã 6 chữ số, hiệu lực 60 giây, gắn với Casual + phân công + event; cấp mã mới thu hồi mã cũ cho cùng event; lưu verifier an toàn.
  5. Client hiển thị mã và thời điểm hết hạn; không ghi mã vào log.
- **Ngoại lệ:**
  - Phân công không thuộc Casual/không còn hợp lệ: từ chối.
  - Sự kiện đã ghi nhận hoặc trạng thái không cho phép: từ chối.
  - Server/DB không sẵn sàng: báo lỗi rõ ràng; không hiển thị mã cũ như mã mới.
- **Hậu điều kiện:** Mã ở trạng thái active và chỉ dùng cho đúng sự kiện/ca theo mô hình được chốt.
- **Đã chốt:** mô hình A; 6 chữ số/60 giây; thu hồi mã cũ khi cấp mới; Server xác định event type; challenge 2 phút; mismatch thu hồi mã và yêu cầu mã mới.
- **Đã chốt:** 10 lần sai/account Security/10 phút thì khóa riêng chức năng xác thực mã chấm công trong 10 phút; đăng nhập và chức năng khác vẫn khả dụng. Không áp dụng giới hạn riêng 3 lần/mã vì mã sai không ánh xạ được tới `code_id`, còn mismatch của mã hợp lệ thu hồi mã ngay lần đầu.
- **TBD:** các state/exception rules ngoài chính sách giới hạn thử sai đã chốt.

### UC-ATT-02 — Xác thực mã, đối chiếu danh tính và ghi nhận sự kiện cổng

- **Actor chính:** Security.
- **Mục tiêu:** Ghi nhận check-in/out sau khi Server xác thực mã và Security đối chiếu trực tiếp người có mặt.
- **Tiền điều kiện:** Security đăng nhập bằng tài khoản được quyền; Casual có mã cho đúng sự kiện và ca.
- **Kích hoạt:** Security nhập mã do Casual cung cấp.
- **Luồng chính:**
  1. Security Client gửi mã đến Server qua TCP.
  2. Server xác thực phiên Security, mã, thời hạn, trạng thái sử dụng, Casual, phân công và trạng thái sự kiện.
  3. Server tạm reserve mã và tạo `verificationId` để ngăn một mã được xác minh đồng thời ở nhiều Security Client; challenge hết hạn sau 2 phút.
  4. Server trả về thông tin tối thiểu cần cho Security: họ tên hiển thị, mã nhân viên nội bộ, ảnh hồ sơ nếu có, bộ phận/vị trí và ca làm liên quan.
  5. Security trực tiếp so sánh thông tin hiển thị với người đang có mặt; không dùng nhận diện khuôn mặt/sinh trắc học.
  6. Nếu khớp, Security bấm xác nhận. Client gửi `verificationId` và kết quả đối chiếu.
  7. Server kiểm tra lại challenge, trạng thái phân công và sự kiện; trong một transaction đánh dấu mã đã dùng và tạo `AttendanceEvent` với Security user, loại sự kiện và thời điểm Server.
  8. Server trả thành công cho Security Client.
  9. Casual Client polling trạng thái để xem kết quả.
- **Luồng thay thế — không khớp:** Security báo không khớp; Server không tạo AttendanceEvent, thu hồi mã và yêu cầu Casual xin mã mới.
- **Luồng thay thế — không có ảnh:** Security đối chiếu mã nhân viên/tên/bộ phận/ca với thẻ nhân viên nội bộ. Nếu không có thẻ, HOD/HR xác minh thủ công bằng một căn cứ nội bộ độc lập và ghi ngoại lệ; Security vẫn xác nhận người đang có mặt trước khi ghi event. Nếu không đủ căn cứ, không ghi event. Cách liên hệ HOD/HR, căn cứ được phép và schema audit chi tiết còn TBD. Không tự thu thập CCCD.
- **Luồng lỗi:** mã sai/hết hạn/đã dùng/không thuộc ca hợp lệ thì từ chối; phản hồi không được tiết lộ dữ liệu hồ sơ cho yêu cầu không xác thực.
- **Hậu điều kiện thành công:** Có đúng một AttendanceEvent cho lần chấm công đã xác nhận; mã không dùng lại được. Sự kiện chỉ là thời điểm tại cổng, chưa phải giờ làm thực tế đã duyệt.
- **Đã chốt:** phương án A; code 6 chữ số/60 giây; thu hồi code cũ khi cấp mới; event type do Server xác định.
- **Đã chốt:** challenge 2 phút; mismatch thu hồi mã; 10 lần sai trên mỗi Security account trong 10 phút rồi khóa riêng chức năng xác thực mã trong 10 phút. Không có giới hạn riêng 3 lần/mã.
- **TBD:** audit cho fallback, uniqueness của event và cửa sổ giờ hợp lệ.

### UC-ATT-03 — Tra cứu trạng thái chấm công bằng polling

- **Actor chính:** Casual Staff.
- **Mục tiêu:** Xem trạng thái mới nhất của mã, sự kiện cổng và xác nhận giờ công.
- **Tiền điều kiện:** Casual đã đăng nhập; chỉ truy vấn dữ liệu của chính mình.
- **Luồng chính:** Client gửi yêu cầu trạng thái; Server xác thực quyền và trả trạng thái hiện tại; Client cập nhật giao diện.
- **Đã chốt:** polling mỗi 5 giây khi màn hình trạng thái đang mở.
- **TBD:** backoff khi lỗi/mất kết nối, thời gian lưu trạng thái và dữ liệu được phép hiển thị.

### UC-TS-01 — HOD xác nhận giờ làm thực tế

- **Actor chính:** HOD.
- **Tiền điều kiện:** HOD được gán bộ phận/phạm vi; các phân công và sự kiện cổng liên quan tồn tại hoặc được đánh dấu thiếu.
- **Luồng chính:** HOD xem ca, thông tin phân công, thời điểm Security ghi nhận, nhập/kiểm tra thời gian làm thực tế, xác nhận kết quả.
- **Quy tắc:** Giờ làm thực tế do HOD xác nhận không tự động bằng chênh lệch check-in/check-out tại cổng.
- **TBD:** Trường giờ thực tế, ngưỡng sai lệch, xử lý thiếu sự kiện, chỉnh sửa sau khi chốt, ai duyệt điều chỉnh.

### UC-TS-02 — HR rà soát giờ công

- **Actor chính:** HR.
- **Tiền điều kiện:** HOD đã xác nhận hoặc bản ghi được đánh dấu ngoại lệ theo quy trình được duyệt.
- **Luồng chính:** HR đối chiếu timesheet với sự kiện cổng; xử lý/ghi nhận sai lệch theo quyền; lưu người thao tác, thời điểm và lý do; chuyển dữ liệu hợp lệ cho Accounting.
- **TBD:** HR có quyền sửa trực tiếp hay chỉ trả lại HOD; trạng thái workflow và SLA.

### UC-PAY-01 — Lập bảng lương

- **Actor chính:** Accounting.
- **Tiền điều kiện:** Có timesheet được xác nhận/rà soát; kỳ lương và tham số tính lương đã được người có thẩm quyền cấu hình.
- **Luồng chính:** Accounting chọn kỳ, xem đầu vào giờ công, áp dụng chính sách đã duyệt, kiểm tra và lập bảng lương.
- **TBD:** Công thức/đơn giá/thuế/phụ cấp, approval chain, chi trả và phiếu lương.

## 4. Sequence Diagram — Xác thực mã và đối chiếu Security

```mermaid
sequenceDiagram
    autonumber
    actor Casual
    actor Security
    actor HOD
    actor HR
    participant CC as Casual Swing Client
    participant SC as Security Swing Client
    participant RC as HOD/HR Client
    participant S as Java Server
    participant DB as MariaDB

    Casual->>CC: Chọn phân công, yêu cầu mã cho sự kiện
    CC->>S: ATTENDANCE_CODE_REQUEST(assignmentId)
    S->>DB: Kiểm tra tài khoản, phân công, trạng thái sự kiện
    DB-->>S: Dữ liệu hợp lệ / từ chối
    S->>DB: Lưu verifier, eventType, expiresAt=60s, trạng thái ACTIVE; revoke mã cũ cùng event
    S-->>CC: Mã 6 chữ số + hạn dùng + eventType do Server xác định
    CC-->>Casual: Hiển thị mã và thời hạn

    Casual->>SC: Cung cấp mã
    SC->>S: ATTENDANCE_CODE_VALIDATE(code)
    S->>DB: Kiểm tra mã, hạn, trạng thái, assignment
    DB-->>S: Casual + ca + trạng thái
    S->>DB: Reserve mã; challenge expiresAt = now + 2 minutes
    S-->>SC: verificationId + tên/mã NV/ảnh nếu có/bộ phận/ca
    SC-->>Security: Hiển thị thông tin để đối chiếu trực tiếp

    opt Không có ảnh và Casual không có thẻ nhân viên
        Security->>SC: Yêu cầu xác minh thủ công HOD/HR
        SC->>S: ATTENDANCE_MANUAL_IDENTITY_REVIEW(verificationId)
        S->>DB: Tạo yêu cầu ngoại lệ
        DB-->>S: Yêu cầu chờ xác minh
        RC->>S: ATTENDANCE_MANUAL_REVIEW_QUEUE_GET
        S->>DB: Lấy hàng đợi theo quyền HOD/HR
        DB-->>S: Casual/ca cần xác minh
        S-->>RC: Hiển thị dữ liệu tối thiểu cần thiết
        HR->>RC: Xác minh bằng căn cứ nội bộ độc lập, nhập kết quả/lý do
        RC->>S: ATTENDANCE_MANUAL_IDENTITY_CONFIRM(verificationId, result, reason)
        S->>DB: Kiểm tra quyền HR/HOD và ghi audit ngoại lệ
        S-->>SC: Kết quả xác minh thủ công
    end

    alt Security xác nhận khớp
        Security->>SC: Xác nhận người đang có mặt khớp
        SC->>S: ATTENDANCE_IDENTITY_CONFIRM(verificationId, matched=true, method)
        S->>DB: Transaction: kiểm tra challenge, tiêu thụ mã, ghi AttendanceEvent
        DB-->>S: Commit thành công
        S-->>SC: Attendance recorded + serverTimestamp
    else Security báo không khớp
        Security->>SC: Báo không khớp
        SC->>S: ATTENDANCE_IDENTITY_CONFIRM(verificationId, matched=false)
        S->>DB: Ghi mismatch, thu hồi mã; không tạo AttendanceEvent
        S-->>SC: Identity not confirmed; mã đã bị thu hồi
    else Challenge hết hạn/bị bỏ dở hoặc xác minh không đủ căn cứ
        Note over S,DB: Không tạo AttendanceEvent; xử lý mã còn TBD
        S-->>SC: Verification incomplete; xử lý mã còn TBD
    end

    loop Polling mỗi 5 giây khi màn hình trạng thái mở
        CC->>S: ATTENDANCE_STATUS_GET(assignmentId)
        S->>DB: Lấy trạng thái mã/sự kiện/giờ công
        DB-->>S: Trạng thái hiện tại
        S-->>CC: Trạng thái mới nhất của Casual
    end

    HOD->>S: Xem ca và xác nhận giờ làm thực tế
    S->>DB: Lưu timesheet/confirmation độc lập với gate timestamps
    DB-->>S: Kết quả lưu
    S-->>HOD: Xác nhận hoàn tất
```

### 4.1 Quy tắc cần giữ nhất quán trong mọi sơ đồ

- Mã hợp lệ chỉ mở bước xem thông tin và xác minh; **không tự tạo attendance event** trước khi Security xác nhận khớp.
- Mã được tiêu thụ và sự kiện được tạo trong một thao tác transaction sau xác nhận; challenge ngăn race giữa các Security Client.
- Khi Security báo mismatch, không ghi sự kiện chấm công thành công và mã bị thu hồi. Nếu challenge hết hạn/bị bỏ dở mà không có kết quả xác nhận, không ghi sự kiện; cách xử lý mã trong trường hợp đó còn TBD.
- HOD xác nhận thời gian làm thực tế ở một bước riêng; scan time không thay thế actual work time.
- Polling là cách Casual Client nhận trạng thái; không mô tả server push trong baseline.

## 5. Các quyết định còn mở

1. Audit cho fallback xác minh danh tính; các state/exception khác ngoài giới hạn thử sai đã chốt.
2. Cách liên hệ HOD/HR khi thiếu ảnh/thẻ; audit fields và thời hạn lưu ngoại lệ.
3. Cửa sổ giờ hợp lệ, ca qua đêm, thiếu/lặp event và chỉnh sửa giờ công.
4. Backoff/timeout cho polling 5 giây.
5. Các quy tắc bảng lương và phạm vi chức năng tùy chọn.

## 6. Trạng thái Phase 3

Các luồng HR/Admin và audit trail đã được triển khai trong mã nguồn; kiểm thử Maven gần nhất thành công. V003 đã được áp dụng và JDBC/schema validation thành công trên MariaDB thực tế; các thao tác tạo/cập nhật/liên kết chưa chạy end-to-end do chưa có tài khoản Admin ban đầu theo quyết định trước đó của người dùng. Phase 3 chưa được nghiệm thu hoàn tất; Phase 4 chưa bắt đầu.
