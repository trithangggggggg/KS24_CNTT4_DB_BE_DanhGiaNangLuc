# Bài làm CinemaBox – Database + Backend

| Họ tên            | Mã sinh viên | Lớp  |
| ------------------- | -------------- | ----- |
| Nguyễn Trí Thắng | PTIT-HN-071    | CNTT4 |

## Pha 1 (không dùng AI)

Đối chiếu với commit `fdd65eb` (`up phase 1 final`), các mục đã hoàn thành trước mốc 1 gồm I1 và F1.

- [X] I1 – phim khởi chiếu tháng 11/2026
- [X] I2 – suất chiếu buổi tối
- [X] I3 – vé của khách GOLD
- [X] Endpoint `GET /api/rooms/{id}`
- [X] F1 – bảng nhân viên
- [X] F2 – số phim và số vé theo thể loại
- [X] F3 – khách mua từ sáu vé
- [ ] API khách hàng

I2, I3, F2, F3 và API phòng đã có bản làm dở tại mốc 1. Các mục này được sửa trong Pha 2. API khách hàng được bổ sung trong Pha 2.

## Pha 2 (được dùng AI)

### Cách chống bán vượt số ghế

`BookingService.create` dùng `PESSIMISTIC_WRITE` để khóa dòng suất chiếu trước khi đọc số ghế. Khi hai yêu cầu cùng đặt một suất, yêu cầu đến sau chờ giao dịch trước kết thúc, rồi kiểm tra số ghế hiện tại. Hai suất khác nhau dùng hai khóa riêng. Trong test đồng thời, 16 yêu cầu mua một vé tranh 4 ghế của suất thứ nhất và 3 ghế của suất thứ hai. Kết quả là 7 phản hồi 201, 9 phản hồi 409 và cả hai suất còn đúng 0 ghế.

### Cách hoàn tác khi thanh toán lỗi

Trừ ghế, gọi `PaymentGateway.charge` và lưu vé nằm trong cùng phương thức `@Transactional`. Nếu cổng từ chối, `PaymentFailedException` là ngoại lệ runtime và đi ra khỏi phương thức, nên Spring hoàn tác giao dịch rồi bộ xử lý lỗi trả HTTP 402. Nếu thanh toán thành công, giao dịch lưu vé `CONFIRMED` cùng mã thanh toán. Khi hủy vé, service khóa vé để hai yêu cầu hủy đồng thời chỉ hoàn ghế một lần, rồi khóa suất chiếu để cập nhật số ghế.

### Các test đã viết

**BookingApiTest** gửi request qua MockMvc và đọc lại H2 để đối chiếu.

| Test                                                   | Hành vi được kiểm tra                                                                                                                                                 |
| ------------------------------------------------------ | -------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `goldBuysLastSeatsWithRoundedPrice`                  | Khách GOLD mua hết 3 ghế giá 100.003 đồng/ghế, trả 240.007 đồng sau giảm giá và làm tròn xuống. Vé có mã thanh toán và lần mua tiếp theo nhận 409. |
| `declinedPaymentRollsBackAndSeatsCanBeSold`          | Hóa đơn 1.250.000 đồng bị từ chối, còn đủ 6 ghế và 0 vé xác nhận. Sau đó hóa đơn đúng 1.000.000 đồng thành công.                                |
| `invalidOrMissingInputLeavesInventoryIntact`         | Kiểm tra trường bắt buộc, số lượng sai kiểu hoặc ngoài phạm vi, thiếu ghế và ID không tồn tại. Đối chiếu số ghế và vé sau các lỗi.              |
| `simultaneousBuyersSellExactlyTheCapacityOfEachShow` | Cho 16 luồng đặt vào hai suất rồi kiểm tra số lần thành công, mã lỗi hết ghế, số ghế còn lại, tổng vé và mã thanh toán.                            |
| `concurrentDeclinesLeaveSeatsForPayingCustomers`     | Trộn 6 yêu cầu hợp lệ với 6 yêu cầu vượt hạn mức trên một suất. Kết quả có 6 phản hồi 201, 6 phản hồi 402, bán 6 vé và còn 6 ghế.               |
| `simultaneousCancellationsReturnSeatsOnlyOnce`       | Hai yêu cầu cùng hủy một vé nhận 200 và 409. Vé chuyển sang CANCELLED và số ghế chỉ tăng một lần. Hủy ID không tồn tại trả 404.                      |
| `databaseRejectsNegativeSeats`                       | Ghi trực tiếp số ghế âm bằng SQL bị ràng buộc CHECK của H2 từ chối.                                                                                            |

**CatalogApiTest** kiểm tra các API phòng và khách hàng được hoàn thiện trong Pha 2.

| Test                                                          | Hành vi được kiểm tra                                                                                                          |
| ------------------------------------------------------------- | ----------------------------------------------------------------------------------------------------------------------------------- |
| `roomCountsOnlyItsOwnShowtimes`                             | Đọc phòng mới khi có 0 và 1 suất, kiểm tra bốn trường trả về và mã 404 cho phòng không tồn tại.                  |
| `customerCreationTrimsNameDefaultsLevelAndRejectsDuplicate` | Tạo khách, bỏ khoảng trắng ở tên, nhận hạng STANDARD, đọc lại đúng dữ liệu và từ chối email trùng.              |
| `invalidCustomersAndParametersUseCommonErrors`              | Kiểm tra tên trường trong lỗi validation, JSON hỏng, dữ liệu sai kiểu và phân trang sai. Đếm lại số khách sau lỗi. |
| `customerPagesMatchSortedEmailsAndKeepTotalsPastLastPage`   | Đối chiếu danh sách với email sắp xếp trong H2, kiểm tra trang mặc định, trang cuối và trang vượt phạm vi.          |

**SqlExerciseTest** chạy sáu tệp SQL trên bộ dữ liệu kiểm thử riêng.

| Test                                                             | Hành vi được kiểm tra                                                                                                                                                        |
| ---------------------------------------------------------------- | --------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| `internQueriesRespectBoundariesAliasesAndTies`                 | Đối chiếu các ngày biên tháng 11, giờ chiếu buổi tối, ghế trống, vé GOLD, tên cột và thứ tự khi các giá trị bằng nhau.                                     |
| `fresherQueriesCountConfirmedQuantitiesAndIncludeUnsoldGenres` | Kiểm tra thể loại có 0 vé, nhiều suất cùng phim, vé hủy, khách trùng tên và ngưỡng đúng 6 vé.                                                                  |
| `employeesEnforceKeysDefaultsAndChecks`                        | Chèn nhân viên hợp lệ và thử vi phạm khóa ngoại, email duy nhất, vai trò, lương tối thiểu và các cột bắt buộc. Kiểm tra ID tự tăng và ngày mặc định. |

### Nhật ký dùng AI

AI được dùng trong Pha 2 theo yêu cầu hoàn thiện chức năng đặt vé và rà soát phần còn dở của Pha 1. Các dòng dưới đây ghi lại những quyết định trong quá trình thực hiện.

| Nội dung nhờ AI hỗ trợ                           | Gợi ý của AI                                                                                                 | Quyết định và cách kiểm chứng                                                                                                                                                                                                                   |
| ---------------------------------------------------- | --------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Rà soát Pha 1, ưu tiên giữ phần đã đúng    | So sánh commit mốc 1 với tiêu chí và chạy các test mẫu.                                                | Giữ nguyên I1 và F1 sau khi kiểm tra trên H2. Sửa truy vấn và API còn lỗi. Hai test mẫu ban đầu dừng khi tạo `RoomRepository` vì phương thức truy vấn tham chiếu thuộc tính `roomName`. Entity dùng thuộc tính `name`. |
| Đặt vé an toàn khi nhiều người mua cùng lúc | Khóa dòng suất chiếu trước khi đọc và trừ ghế.                                                       | Giữ cách khóa tại cơ sở dữ liệu. Hai test đồng thời kiểm tra số ghế, số vé xác nhận, mã thanh toán và phản hồi HTTP trên từng suất.                                                                                          |
| Hoàn ghế khi thanh toán lỗi và khi hủy         | Dùng rollback của Spring cho thanh toán bị từ chối. Khi hủy, khóa vé trước khi chuyển trạng thái. | Giữ hai cách xử lý này. Test đã thử mức tiền đúng và vượt hạn mức, cũng như hai luồng cùng hủy một vé.                                                                                                                         |
| Kiểm chứng dữ liệu trả về từ API khách hàng | So sánh JSON lúc tạo khách với JSON khi đọc lại từ H2.                                                 | Test phát hiện độ chính xác của `createdAt` khác nhau. Sửa thời điểm tạo theo microgiây, cùng độ chính xác với cột TIMESTAMP của H2, rồi chạy lại test.                                                                     |

Lệnh kiểm chứng trên Windows là `.\gradlew.bat --offline clean test bootJar`. Bộ kiểm thử gồm 14 test bổ sung và 2 test mẫu.
