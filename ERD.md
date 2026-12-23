# ERD — Mô hình dữ liệu quan hệ dự thảo

**Trạng thái:** Logical ERD tổng thể còn là dự thảo. Identity + HR physical schema cùng audit V003 đã được duyệt, import vào database demo MariaDB; kết nối JDBC và kiểm tra bảng/khóa/role đã thành công. Các thao tác CRUD/link nghiệp vụ qua ứng dụng chưa được kiểm thử trên DB thật.  
**Mô hình mã đã chốt:** A — mã gắn với một Casual + phân công + event type. Mã 6 chữ số, hiệu lực 60 giây; cấp mã mới thu hồi mã cũ cho cùng event. Server xác định event type từ trạng thái hiện tại.

## 1. Sơ đồ quan hệ

```mermaid
erDiagram
    DEPARTMENT ||--o{ EMPLOYEE : employs
    POSITION ||--o{ EMPLOYEE : classifies
    EMPLOYEE o|--o| USER_ACCOUNT : linked_to
    USER_ACCOUNT ||--o{ USER_ROLE : assigned
    ROLE ||--o{ USER_ROLE : grants
    DEPARTMENT ||--o{ SHIFT : requests
    POSITION ||--o{ SHIFT : requires
    SHIFT ||--o{ SHIFT_APPLICATION : receives
    EMPLOYEE ||--o{ SHIFT_APPLICATION : applies
    SHIFT ||--o{ SHIFT_ASSIGNMENT : schedules
    EMPLOYEE ||--o{ SHIFT_ASSIGNMENT : assigned
    SHIFT_APPLICATION o|--o| SHIFT_ASSIGNMENT : may_result_in
    SHIFT_ASSIGNMENT ||--o{ ATTENDANCE_CODE : has_event_codes
    ATTENDANCE_CODE ||--o{ ATTENDANCE_CHALLENGE : checked_by
    USER_ACCOUNT ||--o{ ATTENDANCE_CHALLENGE : security_user
    USER_ACCOUNT o|--o{ ATTENDANCE_CHALLENGE : manual_verifier
    USER_ACCOUNT ||--o{ ATTENDANCE_ATTEMPT : submits
    ATTENDANCE_CODE o|--o{ ATTENDANCE_ATTEMPT : matched_code
    ATTENDANCE_CHALLENGE o|--o| ATTENDANCE_EVENT : may_create
    ATTENDANCE_CODE ||--o| ATTENDANCE_EVENT : consumed_for
    SHIFT_ASSIGNMENT ||--o{ ATTENDANCE_EVENT : gate_events
    USER_ACCOUNT ||--o{ ATTENDANCE_EVENT : recorded_by
    SHIFT ||--o{ TIMESHEET : summarized_in
    TIMESHEET ||--|{ TIMESHEET_ENTRY : contains
    SHIFT_ASSIGNMENT ||--o{ TIMESHEET_ENTRY : actual_work
    USER_ACCOUNT ||--o{ TIMESHEET : submitted_or_confirmed_by
    TIMESHEET_ENTRY ||--o{ TIMESHEET_ADJUSTMENT : adjusted
    USER_ACCOUNT ||--o{ TIMESHEET_ADJUSTMENT : changes
    PAYROLL_PERIOD ||--o{ PAYROLL_LINE : contains
    EMPLOYEE ||--o{ PAYROLL_LINE : paid_to
    TIMESHEET_ENTRY }o--o{ PAYROLL_LINE : source_hours
    USER_ACCOUNT ||--o{ AUDIT_EVENT : performs
```

`o|` and optional relationships are logical placeholders; required/nullability must be set after workflow and account policy are approved.

## 2. Thực thể và thuộc tính đề xuất

Tên cột/types chỉ ở mức logical. `BIGINT`, `VARCHAR`, `DATETIME(3)`, `DECIMAL`, `JSON` và collation MariaDB cụ thể sẽ được chốt ở physical schema.

| Entity | Khóa/thuộc tính chính | Ghi chú |
|---|---|---|
| `DEPARTMENT` | `department_id PK`, `name`, `status` | Bộ phận làm việc. |
| `POSITION` | `position_id PK`, `name`, `status` | Vị trí công việc; đơn giá chưa được suy ra từ đây. |
| `EMPLOYEE` | `employee_id PK`, `employee_code UNIQUE`, `full_name`, `department_id FK`, `position_id FK`, `employee_type`, `status`, `profile_image_ref NULL` | `profile_image_ref` tùy chọn để phục vụ Security; không chứa ảnh CCCD. Lưu ảnh ở MariaDB BLOB hay server-managed storage là TBD. |
| `USER_ACCOUNT` | `account_id PK`, `employee_id FK NULL UNIQUE`, `login_name UNIQUE`, `password_hash`, `status`, `attendance_verify_locked_until NULL`, `created_at` | Quan hệ 0..1 account cho một employee là đề xuất; account kỹ thuật có thể chưa gắn employee row. Sau 10 lần sai/account Security trong 10 phút, chỉ chức năng xác thực mã bị khóa 10 phút; không lưu plaintext password. |
| `ROLE` | `role_id PK`, `role_code UNIQUE`, `name` | Ví dụ `ADMIN`, `HR`, `HOD`, `SECURITY`, `CASUAL`, `ACCOUNTING`. |
| `USER_ROLE` | `account_id PK/FK`, `role_id PK/FK`, `assigned_at`, `assigned_by FK` | Liên kết nhiều-nhiều; uniqueness theo cặp account/role. |
| `SHIFT` | `shift_id PK`, `department_id FK`, `position_id FK`, `planned_start_at`, `planned_end_at`, `required_count`, `status`, `created_by_account_id FK` | Thời gian kế hoạch khác với giờ làm thực tế được xác nhận. |
| `SHIFT_APPLICATION` | `application_id PK`, `shift_id FK`, `employee_id FK`, `applied_at`, `status` | Casual gửi đăng ký; đăng ký không đồng nghĩa phân công. Unique theo shift/employee là đề xuất, cần kiểm tra chính sách đăng ký lại. |
| `SHIFT_ASSIGNMENT` | `assignment_id PK`, `shift_id FK`, `employee_id FK`, `application_id FK NULL`, `assigned_by_account_id FK`, `assigned_at`, `status` | Quan hệ chính thức mà mã/event/timesheet tham chiếu. Quy tắc trùng giờ cần duyệt. |
| `ATTENDANCE_CODE` | `code_id PK`, `assignment_id FK`, `event_type`, `code_verifier`, `issued_at`, `expires_at`, `status`, `consumed_at NULL` | Một mã 6 chữ số/60 giây cho một event. `code_verifier` đề xuất là HMAC/hash có khóa phía Server; không lưu mã rõ. Chỉ một mã active cho mỗi assignment + event; mã mới thu hồi mã cũ. |
| `ATTENDANCE_CHALLENGE` | `challenge_id PK`, `code_id FK`, `security_account_id FK`, `created_at`, `expires_at`, `status`, `identity_method`, `identity_matched NULL`, `manual_verification_status NULL`, `manual_verifier_account_id FK NULL`, `manual_verification_reason NULL`, `manual_verified_at NULL`, `confirmed_at NULL` | Hỗ trợ Security xác nhận trước khi tiêu thụ mã; challenge hết hạn sau 2 phút. Nếu không có ảnh/thẻ, lưu HOD/HR verifier, kết quả, thời điểm và lý do ngoại lệ. Retention TBD. |
| `ATTENDANCE_ATTEMPT` | `attempt_id PK`, `security_account_id FK`, `code_id FK NULL`, `attempted_at`, `outcome` | Lưu lần thử mà không lưu raw code/candidate. `code_id` chỉ có thể gắn khi Server đã ánh xạ được mã; mã sai không xác định code row. Dùng để tính giới hạn 10 lần/account/10 phút. |
| `ATTENDANCE_EVENT` | `event_id PK`, `assignment_id FK`, `event_type`, `gate_recorded_at`, `security_account_id FK`, `code_id FK UNIQUE`, `challenge_id FK UNIQUE` | Chỉ tạo sau xác nhận khớp. `gate_recorded_at` do Server tạo; đây không phải thời gian làm thực tế. Unique mỗi assignment/event có thể áp dụng nếu policy không cho phép event lặp; TBD. |
| `TIMESHEET` | `timesheet_id PK`, `shift_id FK`, `status`, `submitted_by_account_id FK`, `submitted_at`, `reviewed_by_account_id FK NULL`, `reviewed_at NULL` | Trạng thái HOD/HR phải được chuẩn hóa; tách khỏi attendance event. |
| `TIMESHEET_ENTRY` | `entry_id PK`, `timesheet_id FK`, `assignment_id FK`, `actual_start_at NULL`, `actual_end_at NULL`, `actual_minutes NULL`, `status`, `hod_confirmed_by FK NULL`, `hod_confirmed_at NULL` | HOD xác nhận actual work. Có thể lưu thời điểm hoặc tổng phút; không chốt cách tính khi chưa có chính sách. |
| `TIMESHEET_ADJUSTMENT` | `adjustment_id PK`, `entry_id FK`, `changed_by_account_id FK`, `changed_at`, `reason`, `before_value`, `after_value` | Lịch sử sửa đổi; định dạng before/after phụ thuộc schema cuối. |
| `PAYROLL_PERIOD` | `period_id PK`, `period_start`, `period_end`, `status`, `created_by_account_id FK` | Kỳ lương và chu trình phê duyệt còn TBD. |
| `PAYROLL_LINE` | `payroll_line_id PK`, `period_id FK`, `employee_id FK`, `gross_amount NULL`, `deduction_amount NULL`, `net_amount NULL`, `status` | Amounts không tính cho đến khi quy tắc lương/thuế được xác nhận. |
| `AUDIT_EVENT` | `audit_id PK`, `actor_account_id FK NULL`, `source_type`, `action_code`, `entity_type`, `entity_id`, `occurred_at`, `details_json NULL` | Approved V003. Admin can query all events; HR can query only HR events created by their own account. Bootstrap uses `SYSTEM` with no actor account. Never store passwords/hashes, attendance codes, or session tokens. Retention TBD; no automatic purge. |

## 3. Ràng buộc toàn vẹn cần chốt

1. `employee_code`, `login_name` và `role_code` là unique.
2. `SHIFT_ASSIGNMENT` không được tạo cho Casual/người hoặc ca không hợp lệ; tránh phân công trùng theo chính sách thời gian.
3. Mã chỉ hợp lệ cho `assignment_id + event_type`; hết hạn sau 60 giây. Khi cấp mã mới cùng assignment/event, mã cũ bị thu hồi. Mã đã dùng hoặc bị reserve bởi challenge khác không thể xác thực thành công.
4. Chỉ một challenge đang pending cho một mã; chỉ một event được tạo từ một `code_id`/`challenge_id`. Cần transaction/row lock để chống race.
5. Ghi `ATTENDANCE_EVENT` và chuyển mã sang consumed trong cùng transaction.
6. Ghi nhận tối đa 10 lần thử sai trên một Security account trong cửa sổ 10 phút; sau đó khóa riêng chức năng xác thực mã của account đó trong 10 phút. Không lưu giá trị mã được nhập. Không có bộ đếm riêng 3 lần/mã vì mã sai không ánh xạ được tới `code_id`.
7. Unique một event check-in và một event check-out cho mỗi phân công là **đề xuất**, không áp dụng cứng cho đến khi quy tắc sửa/ghi lại sự kiện được quyết định.
8. `TIMESHEET_ENTRY` phải tham chiếu đúng `SHIFT_ASSIGNMENT`; giá trị actual work được HOD xác nhận và không được suy ra tự động chỉ từ cặp gate event.
9. `PAYROLL_LINE` chỉ tham chiếu timesheet đã xác nhận; cách lưu nguồn tham chiếu và snapshot tham số lương cần thiết kế khi chốt payroll.
10. Ảnh hồ sơ là tùy chọn và chỉ hiển thị cho Security trong bước xác minh hợp lệ. Không gửi đường dẫn ổ đĩa của Server cho Client.

## 4. Ảnh hồ sơ: lưu trữ và phục vụ

Ảnh hồ sơ cần được lấy qua Server; Client không truy cập filesystem/Database trực tiếp.

| Phương án | Ưu điểm | Hạn chế |
|---|---|---|
| BLOB trong MariaDB | Backup/quyền truy cập tập trung; không quản lý đường dẫn file riêng | Database tăng kích thước; cần giới hạn/thumbnail và cân nhắc payload khi trả qua TCP |
| File lưu tại thư mục Server, DB lưu opaque reference | DB nhẹ hơn; dễ tạo thumbnail | Cần backup đồng bộ file + DB; quản lý quyền/path và orphan files |

**Đề xuất cho demo:** lưu ảnh hồ sơ đã được phê duyệt ở thư mục riêng do Server quản lý, DB chỉ lưu reference opaque; Server trả thumbnail nhỏ cho Security Client qua TCP trong response đã xác thực. Không sử dụng Cloud. Vị trí lưu, giới hạn kích thước/định dạng, retention và phương án thiếu ảnh cần người dùng duyệt. Nếu muốn đơn giản hóa triển khai demo, BLOB là phương án ít thành phần hơn nhưng cần giới hạn kích thước.

## 5. Quyết định còn mở trước physical schema

- Transaction-safe implementation của bộ đếm 10 lần sai/account Security/10 phút và khóa chức năng xác thực mã 10 phút.
- Mismatch outcome đã chốt là thu hồi mã; trạng thái audit chi tiết cần khóa.
- Cách thể hiện audit và cấp quyền cho manual verifier HOD/HR.
- Quy tắc giờ hợp lệ, ca qua đêm, thiếu/lặp event và chỉnh sửa.
- Kiểu lưu ảnh và kích thước thumbnail.
- Trạng thái shift/application/assignment/timesheet/payroll và quyền chỉnh sửa.
- Ràng buộc sự kiện lặp, thiếu check-in/out, actual work fields.
- Chính sách lương, kỳ lương và audit retention.

## 6. Schema đã hiện thực

Migration `server/src/main/resources/db/migration/V001__identity_and_rbac.sql` tạo `user_account`, `app_role` (physical table tương ứng entity `ROLE`), `user_role` và seed sáu role code. Migration `V002__human_resources.sql` tạo `department`, `job_position`, `employee` và thêm `user_account.employee_id` nullable/unique/FK để hỗ trợ liên kết tùy chọn 1:1 với hồ sơ. Migration `V003__audit_events.sql` tạo `audit_event`; đã áp dụng và kiểm tra thành công trên database demo. Database fresh-install script `server/src/main/resources/db/schema.sql` cũng bao gồm bảng này; chưa có migration runner/history table.

Phase 3 baseline đã xác nhận cho hồ sơ: `employee_code`, `full_name`, `department_id`, `position_id`, `status`; không thêm contact/KYC/ID document. Department/position/employee dùng trạng thái `ACTIVE`/`INACTIVE`; bản ghi được deactivate thay vì xóa cứng. Ảnh hồ sơ chưa được lưu ở V002 do cách lưu/retention còn TBD.

Session hiện không lưu trong MariaDB: token digest và principal nằm trong bộ nhớ Server. Idle timeout 30 phút, một session/account và logout idempotent là mặc định triển khai tạm thời, chưa được duyệt thành chính sách; persistence, absolute TTL và schema account cuối cùng vẫn TBD. Không có account mặc định; bootstrap administrator phải được khởi tạo chủ động qua lệnh có mật khẩu cấu hình ở environment.
