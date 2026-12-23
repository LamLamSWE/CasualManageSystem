# TCP Communication Protocol — Bản đề xuất v1 để duyệt

**Trạng thái:** Bản đề xuất để duyệt; chưa phải baseline được phê duyệt. Giá trị ghi **PROPOSED** là gợi ý kỹ thuật, không phải yêu cầu đã xác nhận.  
**Mô hình:** Swing Client ↔ Java Server; TCP, JSON UTF-8, không REST. Client không truy cập Database.

**Đã chốt cho mã:** mô hình A (một Casual + assignment + event), 6 chữ số, hiệu lực 60 giây; mã mới thu hồi mã cũ cho cùng event; challenge 2 phút; mismatch thu hồi mã; giới hạn 10 lần sai/account Security/10 phút rồi khóa riêng chức năng xác thực mã 10 phút; không áp dụng giới hạn riêng 3 lần/mã; Server xác định event type; Casual polling mỗi 5 giây khi màn hình trạng thái mở. Polling backoff còn TBD.

## 1. Kết nối và framing

- Server lắng nghe TCP trên host/port cấu hình được; demo dùng `localhost`.
- Mỗi kết nối mang byte stream; không được giả định một lệnh `read` nhận đúng một message.
- **Framing (PROPOSED):** 4 byte unsigned big-endian length, theo sau đúng `length` byte JSON UTF-8. Length tính bằng byte của payload JSON; không tính 4 byte header.
- **Giới hạn (PROPOSED):** frame từ 1 byte đến tối đa 1 MiB (1,048,576 bytes). Cần giữ giới hạn đồng bộ ở Client/Server; nếu trả ảnh thumbnail, kích thước ảnh phải nằm trong giới hạn này.
- JSON phải là một object UTF-8 hợp lệ, không BOM, đúng schema của `protocolVersion`; frame rỗng, dài vượt giới hạn, sai UTF-8, sai JSON hoặc sai schema bị từ chối. Với framing lỗi/không tin cậy, Server đóng kết nối thay vì cố đọc frame tiếp theo.
- Kết nối có thể tồn tại để gửi nhiều request tuần tự; mỗi request có đúng một response cùng `requestId`. **PROPOSED:** tối đa một request đang chờ response trên mỗi kết nối; Client tuần tự hóa yêu cầu qua connection đó. Nhiều Client vẫn được phục vụ đồng thời qua các kết nối riêng.
- Không có unsolicited push trong baseline vì Casual đã chọn polling.
- **Timeout (baseline tạm thời, cần kiểm thử):** connect 5 giây; đọc frame/idle 30 giây; deadline xử lý request 30 giây. Khi request hết deadline, Server hủy Future, đóng socket và không gửi success/error response vì handler có thể chưa dừng được ngay; kết quả mutation (nếu có) có thể chưa xác định. Client không tự retry mutation cho tới khi idempotency được chốt. Handler chạy trên pool giới hạn; queue đầy thì trả `SERVER_BUSY`.
- Hỗ trợ nhiều Client đồng thời; thao tác JDBC chạy ở Server worker/service, không trên Swing Event Dispatch Thread.

### 1.1 Request/response envelope

Contract chung đề xuất cho Shared Module:

```json
{
  "protocolVersion": 1,
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "type": "ATTENDANCE_CODE_VALIDATE",
  "sessionToken": "opaque-session-token",
  "payload": {}
}
```

```json
{
  "protocolVersion": 1,
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "type": "RESPONSE",
  "status": "OK",
  "payload": {}
}
```

- `protocolVersion`: số nguyên dương; `1` là phiên bản trong tài liệu này. Không hỗ trợ phiên bản không tương thích; Server trả lỗi phiên bản nếu có thể giải mã envelope, nếu không thì đóng kết nối.
- `requestId`: UUID do Client tạo cho từng request; Server phản hồi cùng giá trị. **PROPOSED:** không tái sử dụng trong một phiên làm việc của Client.
- `type`: tên message trong allowlist; Server không dispatch tên lớp do Client gửi.
- `sessionToken`: bắt buộc cho request đã đăng nhập; vắng mặt ở `LOGIN`. Không nhận session/actor/role trong `payload` làm nguồn xác thực.
- `payload`: object có schema cụ thể theo message; trường không hỗ trợ bị từ chối thay vì bỏ qua nếu có thể làm thay đổi ý nghĩa nghiệp vụ.
- Response thành công có `status: "OK"` và `payload`; response lỗi có `status: "ERROR"` và object `error` gồm `code`, `message`, `retryable` cùng `retryAfterSeconds` tùy chọn. Thời điểm/định dạng trả retry là PROPOSED.
- Response lỗi không chứa stack trace, SQL, mã xác thực, secret hoặc dữ liệu cá nhân không cần thiết.
- Thông tin authorization lấy từ session phía Server, không tin role/userId do Client tự gửi.
- **Timestamp:** timestamp từ Server gửi theo RFC 3339/ISO-8601 có UTC offset; **PROPOSED:** chuẩn hóa UTC với hậu tố `Z`, độ chính xác mili-giây. Client không gửi timestamp có ảnh hưởng nghiệp vụ.
- Chuỗi ID là opaque; Client không suy luận thứ tự hoặc cấu trúc nội bộ từ ID.

Ví dụ response lỗi:

```json
{
  "protocolVersion": 1,
  "requestId": "550e8400-e29b-41d4-a716-446655440000",
  "type": "RESPONSE",
  "status": "ERROR",
  "error": {
    "code": "CODE_INVALID_OR_EXPIRED",
    "message": "Mã không hợp lệ hoặc đã hết hạn.",
    "retryable": false
  }
}
```

### 1.2 Quy tắc kết nối và lỗi giao thức

- Mỗi frame là một request hoặc response độc lập; TCP chỉ đảm bảo thứ tự byte, không đảm bảo ranh giới message.
- Lỗi application-level hợp lệ được trả thành response `ERROR` với `requestId` tương ứng. Nếu request không giải mã được `requestId`, Server có thể đóng kết nối mà không response.
- Kết nối đóng giữa request/response không chứng minh request đã rollback; Client không tự retry mutation bằng requestId mới. **Đề xuất:** retry cùng mutation phải dùng lại cùng `requestId`, Server lưu kết quả để trả lại response trước đó; TTL/idempotency storage và truy vấn kết quả sau reconnect cần duyệt ở mục 6.
- Lỗi framing/độ dài không hợp lệ không được phục hồi bằng cách tìm byte header kế tiếp; Server đóng socket và giải phóng tài nguyên. Với protocol version không hỗ trợ nhưng envelope vẫn đọc được, Server trả `UNSUPPORTED_PROTOCOL_VERSION` rồi đóng kết nối.
- Số kết nối đồng thời, giới hạn request/giây và pool worker chưa có yêu cầu định lượng; cần cấu hình an toàn và benchmark, không tuyên bố SLA trước khi đo.

## 2. Quy trình message cho chấm công

### 2.0 Đăng nhập và kết thúc phiên

`LOGIN` không có `sessionToken`; thông tin xác thực chỉ gửi trong kết nối bảo vệ phù hợp:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000001",
  "type": "LOGIN",
  "payload": {
    "loginName": "security-user",
    "password": "<password>"
  }
}
```

Response thành công trả session token và thông tin hiển thị tối thiểu:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000001",
  "type": "RESPONSE",
  "status": "OK",
  "payload": {
    "sessionToken": "<opaque-session-token>",
    "displayName": "Security User",
    "roles": ["SECURITY"]
  }
}
```

- `LOGOUT` nhận session token nếu có; Server thu hồi token. Theo baseline triển khai tạm thời, logout lặp/không còn token vẫn trả thành công idempotent.
- Không lưu mật khẩu rõ, không ghi thông tin xác thực vào log; kiểm tra role và quyền ở Server cho từng request.
- Chính sách session chính thức chưa chốt. Cách triển khai tạm thời ngay dưới đây dùng idle timeout 30 phút, một phiên/account và token digest trong bộ nhớ; absolute TTL, persistence và revoke khi đổi mật khẩu/account state thay đổi vẫn TBD.

**Baseline triển khai tạm thời cho Phase 2 (chưa phải quyết định nghiệp vụ đã xác nhận):** session lưu trong bộ nhớ Server; idle timeout 30 phút dạng sliding; tối đa một session/account và login mới thu hồi session cũ; logout lặp lại trả thành công. Server sinh token ngẫu nhiên 256-bit, chỉ trả token cho Client lúc login và giữ SHA-256 digest trong bộ nhớ. Restart Server làm mất tất cả session. Absolute lifetime, persistence và việc áp dụng thay đổi account/role lên các session đang tồn tại vẫn TBD; account-management handler hiện đã được triển khai. LOGIN chỉ nhận `loginName` và `password`; login lỗi dùng cùng `AUTH_FAILED` cho tên/mật khẩu sai hoặc account bị vô hiệu hóa. Theo lựa chọn của người dùng, sau 5 lần đăng nhập sai trong 10 phút, Server chặn đăng nhập tương ứng trong 10 phút và trả `LOGIN_RATE_LIMITED` kèm `retryAfterSeconds`; đăng nhập thành công xóa bộ đếm. Đếm theo tên đăng nhập chuẩn hóa, độc lập với địa chỉ Client, và lưu trong RAM là ASSUMPTION triển khai; restart Server xóa trạng thái.

### 2.1 Casual yêu cầu mã cho từng sự kiện

Request:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000002",
  "type": "ATTENDANCE_CODE_REQUEST",
  "sessionToken": "casual-session",
  "payload": {
    "assignmentId": "assignment-id"
  }
}
```

Response thành công gửi **mã chỉ về Casual Client đã xác thực**:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000002",
  "type": "RESPONSE",
  "status": "OK",
  "payload": {
    "eventType": "CHECK_IN",
    "verificationCode": "<dynamic-numeric-code>",
    "expiresAt": "server-generated-timestamp"
  }
}
```

Server xác định/kiểm tra `eventType` từ trạng thái hiện tại; Client không tự chọn Check-in/Check-out. Một lần check-in và một lần check-out dùng hai mã riêng, gắn với Casual + assignment + event. Mã có 6 chữ số và hết hạn sau 60 giây. Khi cấp mã mới cho cùng assignment/event, Server thu hồi mã cũ. `expiresAt` do Server tạo, không lấy thời gian Client làm nguồn quyết định.

### 2.2 Security xác thực mã và lấy thông tin đối chiếu

Request:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000003",
  "type": "ATTENDANCE_CODE_VALIDATE",
  "sessionToken": "security-session",
  "payload": {
    "verificationCode": "<dynamic-numeric-code>"
  }
}
```

Response hợp lệ:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000003",
  "type": "RESPONSE",
  "status": "OK",
  "payload": {
    "verificationId": "short-lived-server-reference",
    "identity": {
      "employeeCode": "internal-employee-code",
      "displayName": "Casual display name",
      "department": "department name",
      "position": "position name",
      "profileImageBase64": "optional-small-thumbnail"
    },
    "shift": {
      "shiftId": "shift-id",
      "plannedStartAt": "server-shift-time",
      "plannedEndAt": "server-shift-time",
      "eventType": "CHECK_IN"
    }
  }
}
```

- Chỉ Security đã đăng nhập và được phân quyền mới được gửi request này.
- Server không trả thông tin hồ sơ khi mã không hợp lệ.
- Ảnh có thể vắng mặt; không có ảnh không đồng nghĩa tự động chấp nhận hoặc từ chối. Security Client hiển thị phương án đối chiếu thay thế đã được phê duyệt.
- **Giới hạn ảnh (PROPOSED):** thumbnail JPEG/PNG tối đa 512 KiB sau encode; payload tổng vẫn không được vượt frame cap. Nếu vượt, không gửi ảnh và dùng quy trình thẻ/xác minh ngoại lệ.
- Không trả raw code, hash/HMAC, thông tin giấy tờ nhạy cảm hoặc đường dẫn filesystem của Server.
- Giới hạn trường dữ liệu ở mức cần cho đối chiếu trực tiếp; không gửi thông tin lương/địa chỉ/giấy tờ.
- Nếu mã không hợp lệ/hết hạn/đã thu hồi, dùng cùng một lỗi tổng quát cho request nhập mã để không tiết lộ Casual/ca hay trạng thái của mã chưa được xác thực.

### 2.3 Security xác nhận đối chiếu và ghi sự kiện

Security xác nhận khớp:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000004",
  "type": "ATTENDANCE_IDENTITY_CONFIRM",
  "sessionToken": "security-session",
  "payload": {
    "verificationId": "short-lived-server-reference",
    "identityMatched": true,
    "verificationMethod": "STAFF_CARD"
  }
}
```

Response thành công:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000004",
  "type": "RESPONSE",
  "status": "OK",
  "payload": {
    "attendanceEventId": "event-id",
    "eventType": "CHECK_IN",
    "gateRecordedAt": "server-generated-timestamp",
    "eventStatus": "RECORDED"
  }
}
```

`verificationMethod` chỉ nhận phương thức được phép như `PROFILE_IMAGE`, `STAFF_CARD` hoặc `HOD_HR_MANUAL`; Server không tin một giá trị do Security chọn nếu hồ sơ challenge không chứng minh đã hoàn tất bước tương ứng. Khi `identityMatched` là false, Server không tạo attendance event thành công, challenge bị từ chối và mã bị thu hồi; Casual phải yêu cầu mã mới.

Các phương thức và luồng được chấp nhận:

| `verificationMethod` | Điều kiện Server |
|---|---|
| `PROFILE_IMAGE` | Challenge trả ảnh hồ sơ và Security xác nhận đã đối chiếu trực tiếp |
| `STAFF_CARD` | Security xác nhận đã đối chiếu thẻ nhân viên nội bộ |
| `HOD_HR_MANUAL` | HOD/HR đã hoàn tất xác minh thủ công cho đúng challenge; Security vẫn phải xác nhận người có mặt |

`identityMatched=true` chỉ có thể ghi event nếu mã/challenge còn trạng thái hợp lệ, phương thức xác minh được phép, và Server xác định event tiếp theo hợp lệ. Event time do Server tạo tại thời điểm commit.

### 2.3.1 Xác minh ngoại lệ khi thiếu ảnh và thẻ

Đã chọn phương án nghiệp vụ: nếu không có ảnh và Casual không có thẻ nhân viên, HOD/HR xác minh thủ công theo hồ sơ nội bộ và ghi nhận ngoại lệ. Đề xuất message riêng để xác minh được kiểm soát quyền và audit:

1. Security Client gửi `ATTENDANCE_MANUAL_IDENTITY_REVIEW` kèm `verificationId` và lý do thiếu ảnh/thẻ.
2. Server kiểm tra challenge, tạo yêu cầu ngoại lệ cho HOD/HR có quyền phù hợp (cách liên hệ/thông báo TBD), rồi trả trạng thái chờ ngay; request của Security không bị giữ mở trong lúc đợi HOD/HR. Đề xuất để giữ request/response thuần TCP: HOD/HR Client polling hàng đợi xác minh.
3. HOD/HR đăng nhập trên Desktop Client, xem dữ liệu tối thiểu cần thiết, xác minh bằng căn cứ nội bộ độc lập, xác nhận/không xác nhận và nhập lý do.
4. Server lưu actor HOD/HR, actor Security, challenge, kết quả và thời điểm. HOD/HR không tự ghi attendance event.
5. Security vẫn phải xác nhận người đang có mặt trước khi Server ghi event. Nếu HOD/HR từ chối/không phản hồi hoặc không đủ căn cứ, event không được ghi; xử lý tiếp theo TBD.

Payload ứng dụng dự kiến:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000005",
  "type": "ATTENDANCE_MANUAL_IDENTITY_REVIEW",
  "sessionToken": "security-session",
  "payload": {
    "verificationId": "short-lived-server-reference",
    "reason": "NO_PROFILE_IMAGE_OR_STAFF_CARD"
  }
}
```

HOD/HR response dùng session riêng và mang `verificationId`, quyết định và lý do. Danh tính actor lấy từ phiên Server, không cho Client tự gửi actor ID. Tên message/response và thời hạn chờ duyệt là đề xuất, cần hoàn thiện trong Shared Module.

**Transaction rule:** Server kiểm tra lại `verificationId`, challenge, code state và trạng thái assignment/event; challenge có hiệu lực 2 phút tính từ lần xác thực mã thành công. Mã hết hạn sau 60 giây chỉ được dùng để bắt đầu validation; nếu đã được reserve trong một challenge hợp lệ, mã không thể dùng lần khác và challenge có thể hoàn tất trong thời hạn 2 phút. Khi Security xác nhận khớp, Server đánh dấu code consumed và insert `ATTENDANCE_EVENT` trong cùng transaction. Chỉ một Security request có thể hoàn tất cho cùng challenge/code. Client không gửi timestamp được dùng làm thời điểm sự kiện.

### 2.4 Casual polling trạng thái

Request:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000006",
  "type": "ATTENDANCE_STATUS_GET",
  "sessionToken": "casual-session",
  "payload": {
    "assignmentId": "assignment-id",
    "sinceVersion": 0
  }
}
```

Response:

```json
{
  "protocolVersion": 1,
  "requestId": "10000000-0000-4000-8000-000000000006",
  "type": "RESPONSE",
  "status": "OK",
  "payload": {
    "version": 1,
    "attendanceStatus": "CHECKED_IN_AT_GATE",
    "latestEventType": "CHECK_IN",
    "gateRecordedAt": "server-generated-timestamp",
    "timesheetStatus": "NOT_YET_CONFIRMED"
  }
}
```

Server chỉ trả dữ liệu thuộc Casual đang đăng nhập. Casual Client polling mỗi 5 giây khi màn hình trạng thái đang mở đã được xác nhận; backoff khi lỗi/màn hình nền và cache policy còn TBD.

**Ngữ nghĩa `sinceVersion` (PROPOSED):** số nguyên không âm, tăng đơn điệu theo trạng thái attendance của một assignment. Nếu giá trị bằng phiên bản hiện tại, Server có thể trả `unchanged: true` và không lặp toàn bộ dữ liệu; nếu khác, trả snapshot mới cùng `version`. `version` không thay thế timestamp và không được Client tự tăng. Client chỉ gửi `sinceVersion` mà Server trả gần nhất; khi chưa có giá trị thì gửi `0`.

**Polling options:**

| Phương án | Ưu điểm | Hạn chế |
|---|---|---|
| Tải lại thủ công | Đơn giản, ít request | Người dùng có thể không thấy cập nhật ngay |
| Polling định kỳ | Phù hợp yêu cầu đã chọn, dễ trên TCP request/response | Tạo request định kỳ; cần chu kỳ/backoff |
| Server push | Cập nhật tức thời | Cần multiplexing, quản lý subscription/reconnect và xử lý message bất đồng bộ |

Đã chọn polling mỗi 5 giây khi màn hình trạng thái đang mở. Tạm dừng/backoff khi cửa sổ nền hoặc kết nối lỗi là đề xuất; chính sách đó còn TBD.

## 3. Message types dự kiến

| Type | Client/Actor | Mục đích |
|---|---|---|
| `PING` | Client bất kỳ, không đăng nhập | Kiểm tra kết nối TCP trong milestone hạ tầng; chỉ trả thời gian Server, không phải use case nghiệp vụ |
| `LOGIN` / `LOGOUT` | Tất cả | Xác thực và kết thúc phiên |
| `HR_EMPLOYEE_SEARCH` / `HR_EMPLOYEE_GET` | HR | Tìm kiếm, lọc và xem hồ sơ Casual |
| `HR_EMPLOYEE_CREATE` / `HR_EMPLOYEE_UPDATE` | HR | Tạo/cập nhật mã, họ tên, bộ phận, vị trí và trạng thái |
| `HR_DEPARTMENTS_LIST` / `HR_DEPARTMENT_SAVE` | HR | Liệt kê/tạo/cập nhật bộ phận; ngừng hoạt động thay vì xóa |
| `HR_POSITIONS_LIST` / `HR_POSITION_SAVE` | HR | Liệt kê/tạo/cập nhật vị trí; ngừng hoạt động thay vì xóa |
| `HR_CASUAL_ACCOUNT_LINK` | HR | Liên kết hồ sơ với tài khoản hiện có có role `CASUAL` |
| `ADMIN_ACCOUNTS_LIST` | Admin | Liệt kê tài khoản |
| `ADMIN_ACCOUNT_CREATE` | Admin | Tạo tài khoản với mật khẩu được hash và role được gán |
| `ADMIN_ACCOUNT_STATUS_UPDATE` | Admin | Bật/tắt tài khoản, có bảo vệ tài khoản Admin cuối cùng |
| `ADMIN_ACCOUNT_ROLES_UPDATE` | Admin | Cập nhật role, có bảo vệ role Admin của chính tài khoản đang thao tác |
| `ADMIN_AUDIT_LIST` | Admin | Tra cứu toàn bộ audit event, tối đa 100 dòng mỗi trang |
| `HR_AUDIT_LIST` | HR | Tra cứu sự kiện HR do chính account hiện tại tạo |
| `SHIFT_LIST` / `SHIFT_APPLY` | Casual | Xem ca và gửi đăng ký |
| `SHIFT_CREATE` / `SHIFT_ASSIGN` | HOD | Tạo ca, phân công |
| `ATTENDANCE_CODE_REQUEST` | Casual | Yêu cầu mã cho một event |
| `ATTENDANCE_CODE_VALIDATE` | Security | Xác thực mã, lấy thông tin đối chiếu |
| `ATTENDANCE_IDENTITY_CONFIRM` | Security | Xác nhận đối chiếu khớp/không khớp |
| `ATTENDANCE_MANUAL_IDENTITY_REVIEW` | Security | Tạo yêu cầu ngoại lệ khi thiếu ảnh/thẻ |
| `ATTENDANCE_MANUAL_REVIEW_QUEUE_GET` | HOD/HR | Poll hàng đợi xác minh ngoại lệ (đề xuất) |
| `ATTENDANCE_MANUAL_IDENTITY_CONFIRM` | HOD/HR | Xác nhận/không xác nhận dựa trên căn cứ nội bộ độc lập (đề xuất) |
| `ATTENDANCE_STATUS_GET` | Casual | Poll trạng thái |
| `TIMESHEET_REVIEW` / `TIMESHEET_CONFIRM` | HOD/HR | Xem, xác nhận hoặc rà soát giờ công |
| `PAYROLL_PERIOD_QUERY` / `PAYROLL_CREATE` | Accounting | Tra cứu/lập bảng lương sau khi chốt chính sách |
| `ACCOUNT_MANAGE` / `ROLE_MANAGE` | Admin | Tên nhóm use case tổng quát; các route thực tế liệt kê ở trên |

Các route HR/Admin/Audit nêu trên đã được đăng ký ở Server và được kiểm tra quyền phía Server. Swing HR client hỗ trợ tìm kiếm, tạo/cập nhật nhân viên, tạo/sửa/ngừng hoạt động department/position, liên kết hồ sơ với tài khoản role `CASUAL`, và xem các audit event HR do account hiện tại tạo. Admin client hỗ trợ liệt kê/tạo tài khoản, bật/tắt trạng thái, cập nhật role và xem toàn bộ audit history. Mutations ghi audit trong cùng transaction; lỗi ghi audit rollback mutation. Audit chỉ ghi thay đổi thành công và details JSON có whitelist; không chứa password/hash, numeric code hoặc session token. V003 đã áp dụng và schema validation qua JDBC thành công; các luồng mutation chưa được chạy end-to-end trên database người dùng. Các message không thuộc HR/Admin/Audit trong bảng vẫn là thiết kế dự kiến. `HR_EMPLOYEE_SEARCH` nhận `query`, `status`, `departmentId`, `positionId`, `offset`, `limit`; mặc định 50 dòng, tối đa 200 dòng mỗi trang là giới hạn kỹ thuật triển khai. `HR_EMPLOYEE_CREATE/UPDATE` nhận các trường hồ sơ đã chốt; code được chuẩn hóa chữ hoa. `PING` là thông điệp chẩn đoán hạ tầng tạm thời cho kiểm thử kết nối, không mở rộng phạm vi nghiệp vụ.
Audit queries dùng `ADMIN_AUDIT_LIST` (Admin) hoặc `HR_AUDIT_LIST` (HR), với `offset` mặc định `0` và `limit` mặc định `100`, giới hạn tối đa `100`. Response `payload.events` chứa `auditId`, `sourceType`, `actorAccountId`, `actorLoginName`, `actionCode`, `entityType`, `entityId`, `occurredAt` (ISO-8601 UTC) và object `details`. Kết quả sắp xếp mới nhất trước. HR không gửi `actorAccountId`; Server lấy actor từ session và chỉ trả HR events thuộc chính account đó. Admin được query mọi event. Request trái role bị `FORBIDDEN`.

## 4. Error handling

| Error code đề xuất | Ý nghĩa | Hành vi Client |
|---|---|---|
| `AUTH_REQUIRED` | Chưa đăng nhập/phiên hết hạn | Yêu cầu đăng nhập lại |
| `AUTH_FAILED` | Login name/password không hợp lệ hoặc account không hoạt động | Thông báo thông tin đăng nhập không hợp lệ; không tiết lộ account tồn tại |
| `LOGIN_RATE_LIMITED` | Đã đạt giới hạn thử đăng nhập sai | Tạm dừng đăng nhập cho tới `retryAfterSeconds`; không khóa các chức năng khác |
| `AUTH_SERVICE_UNAVAILABLE` | Server chưa cấu hình kết nối/repository tài khoản | Báo quản trị cấu hình DB; không retry tự động |
| `SERVER_UNAVAILABLE` | Authentication repository gặp lỗi kết nối/truy vấn | Báo tạm thời không khả dụng; retry có kiểm soát |
| `INTERNAL_ERROR` | Lỗi không dự kiến trong xử lý Server | Báo lỗi chung; không tự retry mutation nếu chưa xác định idempotency |
| `SERVER_BUSY` | Hàng đợi request của Server đã đầy | Có thể retry sau `retryAfterSeconds`; không lặp liên tục |
| `FORBIDDEN` | Vai trò không có quyền | Hiển thị từ chối; không retry tự động |
| `INVALID_REQUEST` | Payload/schema sai | Hiển thị lỗi nhập liệu |
| `NOT_FOUND` | Hồ sơ/bản ghi tham chiếu không tồn tại | Làm mới danh sách hoặc kiểm tra ID |
| `CONFLICT` | Mã nhân viên hoặc tên bộ phận/vị trí bị trùng; ràng buộc DB không cho phép | Hiển thị lỗi trùng/ràng buộc; không retry cùng dữ liệu |
| `UNSUPPORTED_PROTOCOL_VERSION` | Client và Server không có phiên bản protocol tương thích | Hiển thị yêu cầu cập nhật Client/Server |
| `NOT_IMPLEMENTED` | Message đã biết nhưng chưa được triển khai trong milestone hiện tại | Không tự retry; dùng phiên bản có xử lý message |
| `CODE_INVALID_OR_EXPIRED` | Mã không hợp lệ hoặc hết hạn | Báo Security yêu cầu Casual tạo mã mới |
| `CODE_ALREADY_USED` | Mã/event đã được tiêu thụ | Không tạo event mới |
| `ATTENDANCE_STATE_CONFLICT` | Trạng thái assignment/event không cho phép | Hiển thị hướng xử lý; không tự sửa |
| `IDENTITY_NOT_CONFIRMED` | Security chưa xác nhận khớp | Không tạo event |
| `VERIFICATION_EXPIRED` | Challenge hết hạn | Bắt đầu lại quy trình; chính sách cấp mã lại TBD |
| `RATE_LIMITED` | Đã đạt giới hạn thử mã chấm công | Chỉ tạm dừng xác thực mã chấm công theo thời gian do Server trả; đăng nhập và chức năng khác không bị khóa |
| `CONCURRENT_REQUEST` | Request xung đột trong lúc xử lý | Làm mới trạng thái; không tự lặp mutation vô hạn |
| `SERVER_UNAVAILABLE` | Lỗi tạm thời phía Server/DB | Hiển thị lỗi và cho phép retry an toàn |

Phản hồi có thể phân biệt hết hạn/đã dùng cho Security vì họ đã xác thực; không tiết lộ Casual/ca nếu mã chưa hợp lệ. Sau 10 lần nhập sai của một Security account trong 10 phút, Server khóa riêng thao tác xác thực mã trong 10 phút; đăng nhập và các chức năng khác không bị khóa. Không áp dụng bộ đếm riêng theo mã vì mã sai không ánh xạ tới bản ghi `code_id`; các lần nhập sai được tính theo account. Không trả SQL exception, stack trace hoặc dữ liệu bảo mật.

## 5. Bảo mật và vận hành

- Không ghi raw code, password, session token hoặc secret vào log.
- Server lấy actor/role từ phiên; không tin `employeeId`, `role`, `securityUserId` hoặc timestamp do Client gửi.
- Mã dùng ngẫu nhiên mật mã ở Server; cách sinh/entropy phụ thuộc độ dài được chốt.
- Mã sáu chữ số/60 giây và giới hạn 10 lần sai/account Security/10 phút rồi khóa riêng xác thực mã 10 phút đã được chốt; do không gian mã nhỏ, Server phải thực thi giới hạn này nhất quán giữa các Client.
- Lưu verifier bằng HMAC có khóa Server là đề xuất tốt hơn hash thuần cho mã có entropy thấp; quản lý secret không lưu cạnh DB.
- Trên demo loopback, host/port là cấu hình local. **Đề xuất bảo mật:** chỉ cho phép kết nối LAN sau khi bật TLS trên TCP và cấu hình/chấp nhận chứng chỉ; TLS, chứng chỉ, firewall và session policy cần được duyệt trước triển khai LAN.
- Nếu Server/DB lỗi trong bước xác nhận, không trả success nếu transaction chưa commit. Khi Client timeout sau commit, dùng chính sách idempotency đã duyệt để trả cùng kết quả thay vì tạo event thứ hai.

## 6. Các tham số cần chốt trước khi đóng băng Protocol

| Hạng mục | Đề xuất để duyệt | Ghi chú |
|---|---|---|
| Framing | 4-byte unsigned big-endian + JSON UTF-8 | PROPOSED; frame length tính theo byte |
| Frame cap | 1 MiB tổng; ảnh thumbnail tối đa 512 KiB | PROPOSED; cap bảo vệ heap và giới hạn payload ảnh |
| Request song song | Một request in-flight trên mỗi socket; client serialize | PROPOSED; nhiều socket/Client đồng thời được hỗ trợ |
| Timeout | connect 5s, idle/read 30s, request deadline 30s | PROPOSED; cần kiểm thử với DB/network |
| ID và thời gian | UUID requestId; UTC RFC3339 với mili-giây | PROPOSED |
| Idempotency | Retry mutation với cùng requestId; lưu/replay response | Cần duyệt TTL, storage, hành vi khi cùng ID nhưng payload khác |
| TLS | TLS bắt buộc trước khi cho phép Client kết nối qua LAN | Đề xuất bảo mật; demo localhost có thể chạy loopback không TLS |
| Session | TTL, giới hạn session đồng thời, logout lặp, revoke | Cần thống nhất trước khi hoàn thiện `LOGIN` |
| Polling | Poll 5s đã chốt; backoff khi nền/lỗi chưa chốt | `sinceVersion` semantics được đề xuất ở mục 2.4 |
| Ảnh hồ sơ | BLOB hay server-managed storage; retention | Thuộc ERD/lưu trữ, ảnh trả qua TCP là thumbnail |
| Hành vi nghiệp vụ | Ca qua đêm, cửa sổ giờ, event thiếu/lặp/chỉnh sửa | Không thể khóa response/error đầy đủ trước khi nghiệp vụ xác nhận |
| Manual review | Liên hệ HOD/HR, hàng đợi, timeout, audit | Message type là đề xuất; chưa được duyệt workflow |

Người dùng đã chấp thuận dùng các đề xuất transport làm baseline tạm thời cho Phase 2; các giá trị vẫn có thể điều chỉnh sau kiểm thử. Idle session timeout 30 phút là mặc định triển khai tạm thời; absolute lifetime/persistence, idempotency persistence/TTL, quy tắc polling backoff và các quyết định nghiệp vụ tiếp tục TBD. Message cho shift, timesheet, payroll và quản trị hiện chỉ là danh mục dự kiến, chưa có payload/schema đủ để triển khai.
