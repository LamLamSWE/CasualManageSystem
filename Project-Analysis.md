# Phân tích tổng thể dự án

## Hệ thống quản lý nhân sự nhà hàng, khách sạn

**Trạng thái tài liệu:** Bản phân tích để người dùng xem xét; chưa phải baseline thiết kế đã được phê duyệt.  
**Phạm vi tài liệu:** Phân tích nghiệp vụ và thiết kế tổng thể; trạng thái triển khai thực tế được ghi riêng ở các mục Phase bên dưới.

## 1. Tóm tắt điều hành

Đề tài tập trung vào quản lý nhân sự Casual trong nhà hàng, khách sạn: quản lý hồ sơ, nhu cầu và ca làm, đăng ký/phân công, ghi nhận chấm công, xác nhận giờ công và hỗ trợ tính lương. Báo cáo DOCX xác định đây là giai đoạn phân tích và thiết kế; chưa có phần mềm đã triển khai hoặc kết quả kiểm thử để tuyên bố.

Kiến trúc được chốt theo yêu cầu trực tiếp của người dùng:

> Java Swing Desktop Client → TCP Socket/JSON → Java Server → JDBC → MariaDB (XAMPP, port 3307)

Người dùng đã cập nhật lựa chọn database triển khai cục bộ: dùng MariaDB đi kèm XAMPP, quản trị/import bằng phpMyAdmin. Đây là cập nhật nền tảng so với yêu cầu MySQL ban đầu; phpMyAdmin không phải database engine.

Client không truy cập Database. Server xử lý xác thực, phân quyền và nghiệp vụ. Bản demo ban đầu dùng `localhost`; điều đó không đồng nghĩa đã kiểm thử LAN.

Thay đổi nghiệp vụ chính thức: **dùng mã số xác thực động thay cho QR động**. Các đề xuất trong tài liệu Gemini về quét QR, ứng dụng điện thoại, webcam, lưu trữ đám mây hay thông báo mobile không được coi là yêu cầu triển khai. Đã chốt phương án A, mã 6 chữ số/60 giây, thu hồi mã cũ khi cấp lại, challenge 2 phút, thu hồi mã khi Security báo không khớp, tối đa 10 lần sai/account Security/10 phút rồi khóa riêng chức năng xác thực mã trong 10 phút (không khóa các chức năng khác), không áp dụng giới hạn riêng 3 lần/mã, Server xác định check-in/out, Security đối chiếu trực tiếp (thẻ nhân viên; nếu không có thẻ thì HOD/HR xác minh và ghi ngoại lệ) và polling 5 giây khi màn hình trạng thái mở. Ngoại lệ giờ công và các quy tắc lương vẫn là **TBD**.

## 2. Cơ sở và mức độ tin cậy của nguồn

1. **Báo cáo đồ án cơ sở 4.docx**: nguồn nền tảng về mục tiêu, phạm vi, tác nhân, yêu cầu và trạng thái đồ án. Báo cáo nói rõ phần mềm chưa được lập trình/kiểm thử. Trong báo cáo còn nhiều nội dung QR và một số đề xuất mở rộng cần rà soát.
2. **PDF “phân tích hệ thống quan lý hotel.pdf”** trong thư mục DACS4: người dùng đã xác nhận đây là đúng PDF Gemini. PDF có 23 trang. Những đề xuất trong đó chỉ là tham khảo, không phải yêu cầu được xác nhận.
3. **Yêu cầu trực tiếp trong prompt của người dùng**: ưu tiên cao nhất, bao gồm kiến trúc Desktop–TCP–Server–JDBC và quyết định thay QR bằng mã số động. Người dùng sau đó chọn rõ XAMPP MariaDB cổng 3307 cho database demo, thay cho nền tảng MySQL ban đầu.

Các đề xuất nghiệp vụ của PDF không được tự động nâng thành yêu cầu chính thức.

## 3. Phân loại yêu cầu

### 3.1 Confirmed Requirements — đã xác nhận

- Ứng dụng Desktop bằng Java Swing; giao tiếp Client–Server bằng TCP Socket/ServerSocket; thông điệp ứng dụng dạng JSON; Server dùng JDBC để truy cập MariaDB trong môi trường demo hiện tại.
- Client không kết nối Database. Server chịu trách nhiệm xác thực, phân quyền và xử lý nghiệp vụ.
- Tách trách nhiệm giữa Client, Shared Module, Server và Database; hỗ trợ nhiều Client, định khung message, xử lý timeout/mất kết nối và đóng tài nguyên đúng cách.
- Tài khoản dùng RBAC; quyền được kiểm tra ở Server. Không lưu mật khẩu dạng plaintext; dùng truy vấn JDBC có tham số.
- Nhóm tác nhân nghiệp vụ: Admin, HR, HOD, Security, Casual Staff và Accounting. Admin không mặc định phê duyệt tuyển dụng hay bảng lương.
- Phạm vi cốt lõi: quản lý nhân sự/Casual; nhu cầu, đăng ký và phân công ca; ghi nhận và xác nhận giờ công; tổng hợp giờ công và hỗ trợ tính lương.
- **Dynamic Numeric Verification Code thay thế Dynamic QR Code.** Không tiếp tục thiết kế hoặc triển khai tạo/hiển thị/quét/giải mã QR.
- Mã A gắn với một Casual + phân công + từng event; 6 chữ số, hiệu lực 60 giây; mã mới thu hồi mã cũ cho cùng event; Server xác định Check-in/Check-out từ trạng thái.
- Security đối chiếu trực tiếp; nếu có thẻ nhân viên thì dùng thẻ, nếu không có thẻ thì HOD/HR xác minh thủ công và ghi ngoại lệ. Không dùng nhận diện khuôn mặt/sinh trắc học.
- Casual Client polling trạng thái mỗi 5 giây khi màn hình trạng thái đang mở.
- Phải phân biệt thời điểm ghi nhận chấm công với thời gian làm việc thực tế; giờ công được xác nhận trước khi dùng làm đầu vào tính lương.
- Nghiệp vụ/chính sách chưa được xác nhận phải ghi TBD; không tự đặt công thức lương, thuế hay cấp phê duyệt.
- Giai đoạn đầu chạy Client, Server và MariaDB trên cùng máy qua localhost; thay đổi host/port phải có thể cấu hình để hướng tới LAN.

### 3.2 Proposed Requirements — đề xuất, cần xác nhận

- **Đề xuất kỹ thuật:** lưu HMAC/hash thay vì mã rõ; cách quản lý khóa và lưu lịch sử thử sai cần chốt.
- Casual yêu cầu/nhận mã sau khi đăng nhập và chọn ca được phân công; Security nhập mã, Server kiểm tra trạng thái tài khoản, phân công, ca và trạng thái chấm công.
- HR kiểm tra hồ sơ Casual; HOD quyết định phân công; HOD xác nhận giờ công; HR rà soát dữ liệu bất thường; Accounting lập/tính bảng lương từ giờ công hợp lệ.
- Lưu lịch sử các điều chỉnh quan trọng, nhất là điều chỉnh dữ liệu chấm công; người điều chỉnh, thời điểm, lý do và giá trị trước/sau cần được thiết kế theo quy trình được xác nhận.
- Xem xét dùng giao dịch DB và khóa bản ghi khi xác thực/tiêu thụ mã để tránh hai yêu cầu đồng thời dùng thành công cùng một mã.

### 3.3 Optional Requirements — tùy chọn/ngoài phạm vi cốt lõi cho đến khi duyệt

- Nghỉ phép, đổi ca, hợp đồng lao động, thông báo nhắc ca, đánh giá Casual, Dashboard phân tích, tích hợp lịch sự kiện/BEO, xuất dữ liệu thanh toán ngân hàng, hồ sơ/phiếu lương điện tử.
- Những chức năng này có thể được cân nhắc sau khi hoàn tất phạm vi cốt lõi và có yêu cầu nghiệp vụ cụ thể.

### 3.4 Conflicting Requirements — mâu thuẫn cần xử lý

| Chủ đề | Nội dung tài liệu tham khảo/báo cáo | Quyết định ưu tiên |
|---|---|---|
| Chấm công | Báo cáo và PDF mô tả QR, QR trên điện thoại, quét QR tại cổng, webcam/ZXing | Yêu cầu trực tiếp mới nhất thay toàn bộ bằng mã số động. Loại QR/Webcam/ZXing khỏi thiết kế chức năng. |
| Nền tảng Client | PDF gợi ý mobile/app; một số luồng yêu cầu thông báo đến điện thoại | Giữ Desktop Java Swing. Không thêm mobile/web để thực hiện nghiệp vụ. |
| Lưu trữ | PDF đề xuất upload hồ sơ lên Cloud Storage | Ngoài kiến trúc đã chốt; không chọn dịch vụ Cloud. Nơi lưu tệp hồ sơ là TBD nếu vẫn nằm trong phạm vi. |
| Thuế/lương | Báo cáo nêu khấu trừ TNCN 10%, làm tròn giờ và khung đơn giá | Không coi là quy tắc chính thức. Công thức, mức thuế, cách làm tròn, phụ cấp/khấu trừ cần được xác nhận. |
| Phê duyệt | PDF đề xuất HR Manager/GM phê duyệt ngoại lệ/vượt ngân sách | Không thêm GM hoặc cấp duyệt mới khi chưa xác nhận. |
| Đặt ca | Báo cáo/PDF có tự động duyệt, khóa tài khoản khi no-show, quota và blacklist | Chưa xác nhận; không đưa vào baseline bắt buộc. HOD là bên phân công theo định hướng đã nêu. |
| Trạng thái công | PDF tách check-in cổng và bắt đầu làm việc, có cảnh báo quá giờ | Có thể tham khảo nhưng không được đồng nhất giờ quét mã với giờ công thực tế. Mô hình trạng thái và quyền xác nhận còn TBD. |

### 3.5 Missing Information — thông tin còn thiếu

- Thời điểm Casual được yêu cầu mã, cấp mã lại sau khi hết hạn/mất mã và chính sách khi không thể xác minh.
- Bộ đếm 10 lần sai/account Security/10 phút đã chốt; sau đó khóa riêng chức năng xác thực mã 10 phút. Không có bộ đếm riêng 3 lần/mã vì mã sai không ánh xạ tới `code_id`.
- Cách liên hệ HOD/HR khi thiếu ảnh/thẻ; quyền xác minh thay thế và audit ngoại lệ.
- Quy tắc hợp lệ về thời gian ca, đi sớm/trễ, check-out, bỏ quên một đầu chấm công, ca qua đêm, làm thêm giờ và sửa dữ liệu.
- Quy trình Casual đăng ký ca và xử lý đăng ký trùng/quá số lượng; quyền cuối cùng phân công và xử lý hủy/no-show.
- Đơn giá, kỳ lương, cách làm tròn, phụ cấp/khấu trừ, thuế và luồng duyệt/thanh toán.
- Backoff/timeout của polling đã chọn; thông tin được phép trả cho Casual và Security.
- Chính sách lưu trữ hồ sơ/tệp, thời hạn lưu lịch sử, dữ liệu kiểm toán và sao lưu.

## 4. Business Requirements và Functional Requirements

### 4.1 Business Requirements (BR)

- **BR-01:** Tập trung dữ liệu Casual, ca/phân công, chấm công, xác nhận giờ công và bảng lương trong MariaDB tại phía Server.
- **BR-02:** Mỗi nghiệp vụ chỉ do vai trò có quyền thực hiện; quyền được kiểm tra ở Server.
- **BR-03:** Ghi nhận được sự kiện chấm công theo người, ca, thời điểm và Security user; không coi sự kiện đó là tự động xác nhận giờ làm thực tế.
- **BR-04:** Chỉ giờ công đã qua quy trình xác nhận được sử dụng làm đầu vào tính lương.
- **BR-05:** Thay QR bằng mã số xác thực động do Server quản lý; ngăn hết hạn, tái sử dụng và xác thực đồng thời trùng lặp.
- **BR-06:** Có thể truy vết các thay đổi quan trọng và điều chỉnh dữ liệu giờ công.
- **BR-07:** Không tuyên bố sản phẩm đã triển khai, kiểm thử, vận hành LAN hoặc đạt hiệu năng nếu chưa có bằng chứng thực tế.
- **BR-08:** Security đối chiếu trực tiếp Casual với thông tin hồ sơ/ca do Server trả về; chỉ sau khi Security xác nhận mới ghi nhận sự kiện. Không dùng nhận diện khuôn mặt/sinh trắc học.
- **BR-09:** Mỗi sự kiện check-in hoặc check-out yêu cầu mã động riêng; Casual nhận trạng thái qua polling/tải lại từ Server.

### 4.2 Functional Requirements (FR)

- **FR-01 — Tài khoản:** đăng nhập/đăng xuất; quản lý trạng thái tài khoản; gán vai trò và quyền. Cơ chế khôi phục mật khẩu/OTP còn TBD.
- **FR-02 — Nhân sự:** thêm, sửa, xem, tìm kiếm hồ sơ nhân viên/Casual; quản lý bộ phận, vị trí và trạng thái theo quyền được cấp.
- **FR-03 — Nhu cầu/ca:** HOD tạo nhu cầu và ca; xem số lượng cần; Casual xem ca và đăng ký; HOD xem đăng ký và phân công. Chi tiết duyệt/hủy còn TBD.
- **FR-04 — Mã xác thực:** Server cấp mã riêng 6 chữ số, hiệu lực 60 giây cho mỗi sự kiện; mã mới thu hồi mã cũ cùng event; xác thực phía Server; từ chối mã sai/hết hạn/đã dùng/không gắn với ca hoặc trạng thái hợp lệ. Mô hình A đã được chọn.
- **FR-05 — Ghi nhận chấm công:** Security đăng nhập, gửi mã qua TCP và nhận thông tin Casual/ca; Security đối chiếu trực tiếp rồi gửi xác nhận. Chỉ sau xác nhận, Server mới tiêu thụ mã và ghi nhận sự kiện; Security không tự sửa sự kiện đã lưu.
- **FR-06 — Trạng thái chấm công:** Casual xem mã còn hiệu lực và trạng thái của ca/chấm công; Client polling mỗi 5 giây khi màn hình trạng thái đang mở. Backoff và polling khi màn hình nền còn TBD.
- **FR-07 — Xác nhận giờ công:** HOD kiểm tra và xác nhận; xử lý sai lệch/thiếu sự kiện theo quy trình; HR kiểm tra dữ liệu theo phạm vi quyền và lưu vết điều chỉnh.
- **FR-08 — Lương:** Accounting tổng hợp giờ công đã xác nhận, kiểm tra đầu vào và lập bảng lương; công thức và luồng duyệt là TBD.
- **FR-09 — Quản trị:** Admin quản lý tài khoản/vai trò/cấu hình và theo dõi thao tác quan trọng, không tự động có quyền nghiệp vụ phê duyệt lương/tuyển dụng.

## 5. Actors và Use Cases

| Actor | Use Cases dự kiến trong phạm vi |
|---|---|
| **Casual Staff** | Đăng nhập; xem/cập nhật hồ sơ theo quyền; xem ca; đăng ký ca; xem kết quả đăng ký/phân công; yêu cầu và xem mã xác thực cho ca được phân công; xem trạng thái chấm công, giờ công và thông tin lương được phép xem. |
| **Security** | Đăng nhập; nhập mã; gửi yêu cầu xác thực; nhận kết quả; ghi nhận sự kiện chấm công được Server chấp nhận. Không sửa giờ công đã ghi nhận. |
| **HOD** | Tạo nhu cầu/ca; xem đăng ký; phân công Casual; xem lịch; kiểm tra và xác nhận giờ công thực tế; gửi/hoàn tất xác nhận theo quy trình được duyệt. |
| **HR** | Quản lý hồ sơ nhân sự/Casual; kiểm tra hồ sơ theo quy trình; xem nhu cầu; kiểm tra giờ công và bất thường; theo dõi lịch sử điều chỉnh; phối hợp chuyển dữ liệu hợp lệ cho Accounting. |
| **Accounting** | Xem dữ liệu giờ công đã xác nhận; kiểm tra tham số; lập/tính bảng lương theo chính sách được duyệt; theo dõi trạng thái duyệt/thanh toán nếu được xác nhận. |
| **Admin** | Quản lý tài khoản, vai trò, cấu hình hệ thống và nhật ký thao tác kỹ thuật; không mặc định có quyền HOD/HR/Accounting. |

**Use Case chính:** Đăng nhập; quản lý hồ sơ Casual; tạo nhu cầu/ca; đăng ký ca; phân công; yêu cầu mã; xác thực mã và ghi nhận chấm công; xác nhận/điều chỉnh giờ công; lập bảng lương; quản trị tài khoản/role.

## 6. Quy trình mã số động đã thống nhất và các phần TBD

Các điểm sau đã được người dùng xác nhận: mã động thay QR; mỗi check-in/check-out cần một mã riêng; mỗi mã gắn với một Casual và ca/sự kiện (phương án A); mã gồm 6 chữ số, hiệu lực 60 giây; cấp mã mới thu hồi mã cũ; Security kiểm tra trực tiếp danh tính Casual; Server trả thông tin hồ sơ/ca cho Security; Security xác nhận đối chiếu trước khi Server ghi sự kiện; không dùng nhận diện khuôn mặt/sinh trắc học; Casual polling mỗi 5 giây khi màn hình trạng thái đang mở; Server xác định check-in/out từ trạng thái hiện tại.

1. Casual đăng nhập, chọn ca/phân công và yêu cầu mã cho sự kiện kế tiếp.
2. Server kiểm tra quyền, trạng thái tài khoản và phân công; xác định check-in/out hợp lệ theo trạng thái hiện tại; tạo mã 6 chữ số có hiệu lực 60 giây, gắn với Casual + ca + event. Cấp mã mới thu hồi mã cũ cho cùng event.
3. Casual xem mã và thời hạn trên Desktop Client, rồi cung cấp mã cho Security.
4. Security đăng nhập và gửi mã đến Server. Server kiểm tra mã, thời hạn, trạng thái sử dụng, Casual, phân công và điều kiện chấm công.
5. Nếu hợp lệ, Server trả cho Security tên Casual, ảnh hồ sơ nếu có, thông tin ca/bộ phận/vị trí và một `verificationId` chỉ có hiệu lực 2 phút; không trả mã xác thực nguyên văn.
6. Security so sánh trực tiếp người có mặt với thông tin hiển thị. Nếu không có ảnh, đối chiếu thẻ nhân viên; nếu không có thẻ, HOD/HR xác minh thủ công và ghi ngoại lệ. Không dùng sinh trắc học.
7. Security chọn xác nhận khớp hoặc báo không khớp. Khi xác nhận khớp, Client gửi mã tham chiếu; Server kiểm tra lại mã/trạng thái và trong một giao dịch nguyên tử đánh dấu mã đã dùng, ghi sự kiện check-in/out cùng Security user và thời điểm Server.
8. Server trả kết quả cho Security. Casual Client polling mỗi 5 giây khi màn hình trạng thái đang mở; challenge hết hạn thì không ghi nhận event, còn chính sách cấp mã lại/xác thực lại vẫn TBD.
9. HOD xác nhận giờ làm thực tế riêng biệt với thời điểm Security ghi nhận ra/vào cổng; HR rà soát theo quy trình đã duyệt; Accounting dùng dữ liệu đã xác nhận.

**Đã chọn phương án khi Casual chưa có ảnh:** Security đối chiếu mã nhân viên duy nhất, họ tên, bộ phận/vị trí và ca với thẻ nhân viên nội bộ; nếu thiếu thẻ, HOD/HR xác minh thủ công theo một căn cứ nội bộ độc lập và ghi ngoại lệ. Ưu điểm: không bắt buộc lưu ảnh/sinh trắc học; nhược điểm: ngoại lệ chậm, phụ thuộc HOD/HR và căn cứ thay thế cần được xác định. Cách liên hệ, phân quyền xác minh và chi tiết audit vẫn TBD; nếu không đủ căn cứ thì không ghi nhận event. Không tự thu thập CCCD/giấy tờ định danh.

### 6.1 So sánh phương án mã

| Tiêu chí | A — mã riêng Casual + ca | B — mã dùng chung cho nhiều Casual trong ca |
|---|---|---|
| Gắn sự kiện với người | Rõ ràng hơn; hỗ trợ lịch sử theo cá nhân | Cần nhập/chọn thêm danh tính; dễ gắn nhầm |
| Chống chia sẻ/lạm dụng | Tốt hơn ở mức định danh mã, nhưng vẫn có thể chia sẻ | Kém hơn; một mã bị lộ có thể dùng cho nhiều người |
| Quản lý vòng đời | Nhiều mã hơn; phải xác định cấp mới và thu hồi | Đơn giản hơn về số lượng mã |
| Đối soát | Thuận lợi hơn cho từng Casual và ca | Khó xác định ai đã sử dụng mã nếu không có bước xác nhận danh tính độc lập |
| Phù hợp với mục tiêu | Ưu tiên đề xuất | Chỉ cân nhắc nếu người dùng chấp nhận rủi ro/luồng kiểm soát bổ sung |

**Quyết định:** người dùng đã chọn A. Phương án B không thuộc baseline. Dù mã A ánh xạ tới đúng Casual, bản thân mã vẫn không chứng minh danh tính hay hiện diện vật lý; bước Security đối chiếu trực tiếp vẫn bắt buộc.

### 6.2 Bảo mật tối thiểu cần thiết kế

- Chỉ Server tạo và xác thực mã; kiểm tra quyền và dữ liệu đầu vào ở Server.
- Mã sáu chữ số do Server tạo; giới hạn thử sai và có chính sách phản hồi không làm lộ thông tin nhạy cảm. Đã chốt ngưỡng 10 lần sai/account Security/10 phút, sau đó khóa riêng chức năng xác thực mã 10 phút.
- Hết hạn, tiêu thụ một lần, thu hồi mã cũ khi cấp lại và cập nhật nguyên tử để chống replay/race condition.
- Không ghi mã rõ vào log. Ưu tiên lưu hash nếu có thể xác thực an toàn với mã ngắn; cần cân nhắc rủi ro dò ngoại tuyến và khóa bí mật phía Server.
- TCP trên LAN/localhost không tự mã hóa dữ liệu. Có cần TLS trên TCP và cách triển khai chứng chỉ là quyết định cần chốt trước khi triển khai nhiều máy.

## 7. Kiến trúc tổng thể

```text
Java Swing Client (Casual / Security / HOD / HR / Accounting / Admin)
                    │ TCP Socket + JSON
                    ▼
Shared Module (DTO, message types, enums, validation contract)
                    │
                    ▼
Java Server
  ├─ TCP connection/message handling
  ├─ Authentication + RBAC authorization
  ├─ Business services (account, shift, attendance, timesheet, payroll)
  └─ Repository/DAO using JDBC + PreparedStatement + transactions
                    │
                    ▼
               MariaDB Database
```

- **Client:** Swing presentation, trạng thái loading/success/error; không gọi JDBC/SQL. Network request chạy ngoài Event Dispatch Thread (ví dụ SwingWorker).
- **Shared Module:** DTO, enum và định nghĩa request/response; không chứa logic nghiệp vụ.
- **Server:** thread pool/worker cho nhiều client; kiểm tra quyền theo từng yêu cầu; giữ phiên và quản lý vòng đời socket.
- **Database:** MariaDB; khóa chính/ngoại, unique/index phù hợp, giao dịch cho các thay đổi liên quan đồng thời.
- **Demo:** localhost. Hỗ trợ cấu hình host/port để sau này có thể chạy LAN, nhưng phải kiểm thử LAN riêng.

## 8. Mô hình dữ liệu khái niệm

Đây là nhóm thực thể cần xem xét, chưa phải schema cuối:

| Thực thể | Mục đích và liên hệ chính |
|---|---|
| `UserAccount`, `Role`, `UserRole` | Đăng nhập, trạng thái tài khoản và RBAC; liên kết với nhân sự. |
| `Employee`, `Department`, `Position` | Hồ sơ nhân viên, bộ phận, vị trí và trạng thái làm việc; Casual có thể dùng loại hồ sơ/quan hệ riêng khi chốt yêu cầu. |
| `Shift` | Thời gian kế hoạch, vị trí/bộ phận, số lượng cần và trạng thái. |
| `ShiftApplication` | Casual đăng ký một ca; trạng thái xử lý do người dùng xác nhận. |
| `ShiftAssignment` | Phân công chính thức Casual vào ca; nguồn đối chiếu chấm công. Tách khỏi application để phân biệt “đăng ký” và “được phân công”. |
| `AttendanceCode` | Mã gắn với Casual + phân công + từng event theo A đã chọn; lưu verifier, thời gian tạo/hết hạn và trạng thái; mã mới thu hồi mã cũ cùng event. |
| `AttendanceEvent` | Sự kiện check-in/check-out, thời điểm Server ghi nhận, Security user, phân công liên quan và kết quả xác thực; không đồng nghĩa giờ làm đã được duyệt. |
| `Timesheet` / `TimesheetEntry` | Kết quả tổng hợp giờ công theo Casual/ca/kỳ; trạng thái HOD xác nhận, HR rà soát và tham chiếu sự kiện nguồn. |
| `TimesheetAdjustment` / audit record | Lịch sử điều chỉnh với người thực hiện, lý do, thời điểm và giá trị trước/sau theo chính sách được xác nhận. |
| `PayrollPeriod`, `PayrollLine` | Kỳ và dòng lương; tham chiếu giờ công đã xác nhận và tham số tính lương được duyệt. Không áp công thức chưa có. |

Ràng buộc cần thiết kế: mỗi phân công có định danh ổn định; ngăn đăng ký/phân công trùng theo quy tắc được duyệt; mã đã tiêu thụ không thể dùng lại; bản ghi chấm công tham chiếu đúng Casual và phân công; bảng lương truy vết được về giờ công đầu vào. Quy tắc unique/index cụ thể cần chốt cùng schema.

## 9. Giao thức TCP mức thiết kế

Đề xuất dùng một request/response JSON thống nhất với `requestId`, `type`, `payload`; response mang cùng `requestId` và `status`/`error`. Cần có `protocolVersion` để có thể thay đổi tương thích.

- TCP là luồng byte; không giả định mỗi lần `read` tương ứng một message.
- **Đề xuất framing:** tiền tố độ dài cố định 4 byte (network byte order), theo sau là JSON UTF-8. Giới hạn kích thước frame, từ chối độ dài không hợp lệ.
- Một kết nối có thể mang nhiều frame tuần tự; xử lý nhiều Client đồng thời ở Server.
- Có timeout đọc/ghi, lỗi kết nối, đóng kết nối và giải phóng tài nguyên rõ ràng.
- Không gửi mật khẩu/mã xác thực vào log; response lỗi không lộ chi tiết nhạy cảm.
- Các loại thao tác ở mức nghiệp vụ: `LOGIN`, `SHIFT_LIST`, `SHIFT_APPLY`, `ATTENDANCE_CODE_REQUEST`, `ATTENDANCE_VERIFY`, `TIMESHEET_CONFIRM`, `PAYROLL_QUERY` (tên chỉ là đề xuất).
- Casual Client nhận trạng thái chấm công bằng **polling mỗi 5 giây khi màn hình trạng thái mở**; timeout/backoff còn TBD, không cần server push trong baseline hiện tại.

Framing 4-byte là đề xuất kỹ thuật; cần kiểm thử phân mảnh/gộp gói TCP, message lỗi, timeout, nhiều client và đóng kết nối trước khi nghiệm thu.

## 10. Cập nhật các tài liệu thiết kế và kế hoạch

- **BR/FR, Use Case và mô tả Use Case:** thay QR bằng yêu cầu mã động; Security nhập mã, Server xác thực; Casual xem mã/kết quả. Ghi rõ các điểm TBD.
- **Activity/Sequence:** luồng cấp mã, hết hạn/cấp lại (sau khi chốt), Security xác thực, ghi nhận nguyên tử, từ chối mã sai/đã dùng, HOD/HR xác nhận giờ công. Không mô tả webcam, mobile, QR hay scan.
- **Class/ERD/Schema:** thay QR token/generator/scanner bằng AttendanceCodeService/Repository, AttendanceService/Repository, AttendanceChallenge và AttendanceEvent; quan hệ A, TTL challenge 2 phút và chính sách mismatch đã chốt, còn lưu ảnh/audit/rate-limit cần hoàn thiện.
- **TCP Protocol/UI:** request/response cấp mã và xác thực mã; Swing hiển thị mã/thời hạn cho Casual, form nhập cho Security; xử lý loading/error và cập nhật trạng thái.
- **Kế hoạch Phase 5:** đổi từ QR attendance thành Dynamic Numeric Code Attendance: sinh/cấp mã, hiển thị, nhập, xác thực, chống replay, check-in/out, ghi sự kiện và kiểm thử.
- **Tài liệu/test:** xóa yêu cầu tạo/quét/giải mã QR, webcam và ZXing; cập nhật sơ đồ, test case, tiêu chí nghiệm thu và hướng dẫn.

## 11. Tiêu chí kiểm thử/ nghiệm thu đề xuất

- Người không có quyền bị Server từ chối dù Client tự gửi yêu cầu.
- Mã sai, hết hạn, đã dùng, bị thu hồi hoặc gắn với Casual/ca không phù hợp đều bị từ chối; không tạo attendance event thành công.
- Hai yêu cầu đồng thời dùng cùng mã: không quá một yêu cầu thành công. Challenge hết hạn sau 2 phút; mismatch thu hồi mã.
- 10 lần nhập sai cho một Security account trong 10 phút kích hoạt khóa riêng chức năng xác thực mã 10 phút; kiểm thử xác minh đăng nhập và các chức năng khác vẫn hoạt động.
- Chấm công check-in/check-out có thời điểm Server ghi nhận và actor Security; không tự chuyển thành giờ công đã xác nhận.
- HOD/HR chỉ truy cập dữ liệu thuộc phạm vi quyền; Accounting chỉ tính từ giờ công được xác nhận.
- TCP xử lý frame bị chia thành nhiều lần đọc, nhiều frame trong một lần đọc, payload lỗi/quá lớn, timeout và mất kết nối.
- Kiểm tra nhiều Client kết nối đồng thời, đóng socket/tài nguyên và dữ liệu DB không bị trùng/lệch.
- Kiểm thử localhost và LAN là hai mục riêng; không tuyên bố đã đạt LAN nếu chỉ chạy cùng máy.
- Kiểm thử mã 6 chữ số/60 giây, ngưỡng 10 lần sai/account Security/10 phút và khóa chức năng xác thực mã 10 phút, challenge 2 phút, polling 5 giây theo lựa chọn đã chốt; rule ngoại lệ check-out và lương chỉ kiểm thử sau khi các giá trị được xác nhận.

## 12. Quyết định cần người dùng xác nhận

1. Thời hạn lưu attempt và cách đặt/duy trì khóa xác thực trong tình huống nhiều Client đồng thời.
2. Audit challenge/identity mismatch và trạng thái/audit cho bước HOD/HR xác minh ngoại lệ.
3. Cách liên hệ HOD/HR khi thiếu ảnh/thẻ, phân quyền xác minh và chi tiết audit ngoại lệ.
4. Cửa sổ giờ hợp lệ, ca qua đêm, thiếu/lặp sự kiện và quy tắc sửa giờ công.
5. Backoff khi lỗi/mất kết nối cho polling 5 giây đã chọn.
6. Lưu trữ ảnh (local server storage hay MariaDB BLOB), retention; TLS trước khi triển khai LAN và frame cap hiện là baseline tạm thời, cần xác nhận sau kiểm thử.
7. Quy tắc lương/kỳ lương/đơn giá/thuế/phụ cấp/cấp phê duyệt và chức năng tùy chọn đưa vào phiên bản đầu.

**Trạng thái Phase 2 — implementation lõi đã có, nghiệm thu CHƯA HOÀN TẤT:** Đã tạo `shared`, `server`, `client`; có framing TCP, envelope JSON, TCP client/server đồng thời, UI Swing kiểm tra kết nối/đăng nhập, MariaDB account repository, BCrypt authentication, session in-memory tạm thời, role authorization router fail-closed và migration identity/RBAC. Kiểm thử tự động xác nhận framing, request/response, nhiều Client đồng thời, deadline xử lý request, đăng nhập/role router và session. Connect/read/idle socket/JDBC timeouts và deadline request-handler 30 giây trên executor giới hạn đã triển khai; nếu handler vượt deadline, socket đóng không có response vì trạng thái mutation có thể chưa xác định. Đã triển khai giới hạn đăng nhập theo lựa chọn của người dùng (5 lần sai/10 phút, chặn 10 phút); phạm vi theo tên đăng nhập chuẩn hóa và lưu RAM là ASSUMPTION triển khai, restart Server xóa bộ đếm. Không có account mặc định; có lệnh bootstrap một lần để tạo Admin. Session idle 30 phút/một session/account/logout idempotent là mặc định triển khai tạm thời, chưa là quyết định được duyệt. **Đã xác minh:** schema đã import vào MariaDB XAMPP port 3307; kết nối JDBC và các bảng/khóa/role identity-HR đã được kiểm tra thành công qua `scripts/run-mariadb.ps1`. **Còn chặn nghiệm thu Phase 2:** bootstrap tài khoản Admin, đăng nhập MariaDB-backed qua Server và kiểm thử Client–Server end-to-end chưa thực hiện; người dùng trước đó từ chối tạo Admin. Phase 2 được người dùng yêu cầu nghiệm thu sau nên chưa được tuyên bố hoàn tất. Session absolute TTL/persistence, TLS và nghiệp vụ TBD vẫn chưa triển khai/duyệt.

**Trạng thái Phase 3 — tính năng đã triển khai, nghiệm thu CHƯA HOÀN TẤT:** Người dùng xác nhận hồ sơ tối thiểu gồm mã nhân viên, họ tên, bộ phận, vị trí, trạng thái; không thêm contact/KYC; chỉ deactivate; ảnh hoãn. Admin cấp tài khoản, HR có thể liên kết tài khoản CASUAL hiện có. Server-side HR/Admin routes và Swing UI hỗ trợ hồ sơ, catalog, account provisioning/roles/status, linking và audit history. Audit V003 đã được duyệt, áp dụng và JDBC/schema validation thành công; audit được ghi transactionally cho mutation thành công; Admin xem tất cả event, HR chỉ xem event HR do mình tạo. Kiểm thử tự động gần nhất `mvn clean test` thành công. **Còn chặn nghiệm thu:** chưa chạy CRUD/link qua ứng dụng với dữ liệu thực do chưa có Admin bootstrap. Phase 3 chưa được tuyên bố hoàn tất; Phase 4 chưa bắt đầu. Retention TBD, không tự động xóa; scheduling vẫn TBD.

## 13. Tài liệu thiết kế chi tiết

- [SRS.md](./SRS.md): BR/FR, yêu cầu phi chức năng, trạng thái xác nhận và tiêu chí nghiệm thu.
- [Use-Cases.md](./Use-Cases.md): Actor, mô tả Use Case, Sequence Diagram cho xác thực mã và đối chiếu Security.
- [ERD.md](./ERD.md): mô hình thực thể/quan hệ dự thảo, quy tắc toàn vẹn và lựa chọn lưu ảnh.
- [DATABASE_SCHEMA.md](./DATABASE_SCHEMA.md): physical schema draft, bảng/quan hệ/ràng buộc và cách cài đặt/migration.
- [TCP-Protocol.md](./TCP-Protocol.md): framing TCP, envelope JSON, các message chấm công, polling và xử lý lỗi.
