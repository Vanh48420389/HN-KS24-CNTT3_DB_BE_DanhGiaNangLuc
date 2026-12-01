# Bài làm CinemaBox – Database + Backend

Họ tên:
Mã sinh viên:
Lớp:

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [x] I1  - [x] I2  - [x] I3  - [x] Endpoint GET /api/bookings/{id}
- [x] F1  - [x] F2  - [x] F3  - [x] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):
- Đã rà soát và sửa `sql/fresher/f2_doanh_thu_theo_phong.sql` dùng `COUNT(DISTINCT s.id)` để mỗi suất chiếu chỉ đếm một lần khi một suất có nhiều vé `CONFIRMED`.
- Đã chuyển `BookingDetailResponse` vào đúng gói `vn.rikkei.cinemabox.booking` và bổ sung đầy đủ controller/service/exception handler.

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Sử dụng khoá bi quan mức dòng (`@Lock(LockModeType.PESSIMISTIC_WRITE)` -> `SELECT ... FROM showtimes WHERE id = ? FOR UPDATE`) trong `ShowtimeRepository.findByIdForUpdate` bên trong phương thức `@Transactional` của `BookingService.createBooking`, kết hợp thêm ràng buộc CSDL `CONSTRAINT chk_showtimes_available_seats CHECK (available_seats >= 0)` trong `schema.sql`. Cách này tránh được việc trừ ghế hoặc gọi `PaymentGateway.charge` thừa trước khi phát hiện xung đột như optimistic locking, đồng thời chỉ khoá đúng dòng suất chiếu đang đặt nên các suất chiếu khác vẫn chạy song song. Cơ chế đã được kiểm chứng bằng các test đa luồng thực tế qua HTTP (`BookingConcurrencyTest`) với 20 luồng đặt đồng thời và tình huống hỗn hợp vừa thành công vừa bị từ chối thanh toán.

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ nghiệp vụ `createBooking` nằm trong một `@Transactional`. Sau khi kiểm tra đủ ghế và tính `totalAmount`, hệ thống gọi `paymentGateway.charge(customerId, totalAmount)` trước khi cập nhật `available_seats` và lưu `Booking`. Nếu cổng thanh toán từ chối và ném `PaymentFailedException` (một `RuntimeException`), Spring tự động rollback transaction và giải phóng khoá dòng trên `showtimes`, bảo đảm số ghế trống giữ nguyên và không phát sinh vé `CONFIRMED` nào; `GlobalExceptionHandler` bắt ngoại lệ này và trả về HTTP `402 PAYMENT_FAILED`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

- **`SqlVerificationTest`** (kiểm tra truy vấn SQL và ràng buộc bảng trên H2):
  - `i1PhimDaiDungCotVaThuTu`: kiểm tra I1 lọc đúng `DRAMA`/`COMEDY` >= 100 phút, đúng cột và sắp xếp.
  - `i2SuatTheoGiaDungKhoangVaConGhe`: kiểm tra I2 lọc đúng giá `90000..110000`, `available_seats > 0` và thứ tự sắp xếp.
  - `i3VeDaHuyDungThuTuMoiNhatTruoc`: kiểm tra I3 lọc vé `CANCELLED` kèm thông tin khách/phim, sắp theo `created_at DESC`.
  - `f1PromotionsChanDuLieuSaiVaNhanDuLieuDung`: tạo bảng `promotions`, kiểm tra chèn hợp lệ (`movie_id` null, `valid_to == valid_from`, tự sinh `created_at`) và CSDL tự chặn dữ liệu sai (trùng `code`, `code` > 20 ký tự, `discount_percent` ngoài `[1,50]`, `movie_id` không tồn tại, `valid_to < valid_from`).
  - `f2DoanhThuTheoPhongDemMoiSuatMotLanVaKhongNull`: kiểm tra F2 đếm mỗi suất đúng một lần (`COUNT(DISTINCT s.id)`), chỉ tính `CONFIRMED`, không trả `NULL`.
  - `f3PhimBanChayDungDieuKienVaThuTu`: kiểm tra F3 lọc phim có >= 2 lượt `CONFIRMED`, đúng `tong_ve` và sắp xếp.
- **`BookingAndCustomerApiTest`** (kiểm tra các endpoint qua `MockMvc`):
  - `xemChiTietVeDaHuyDung7Truong`, `xemChiTietVeKhongTonTaiTra404`: kiểm tra `GET /api/bookings/{id}` (4.1.4).
  - `taoKhachHangHopLeMacDinhStandard`, `taoKhachHangSaiDuLieuTra400ValidationFailedVaKhongLuu`, `taoKhachHangTrungEmailTra409Conflict`, `taoKhachHangJsonHongTra400BadRequest`, `xemKhachHangTheoIdVa404`, `danhSachKhachHangPhanTrangVaLoiThamSo`: kiểm tra đầy đủ API khách hàng (4.2.4 a–d).
  - `datVeStandardThanhCongTruGheVaTra201`, `datVeGoldDuocGiam15PhanTramLamTronXuong`, `datVeThieuHoacSaiSoLuongTra400ValidationFailed`, `datVeKhongTonTaiKhachHoacSuatTra404`, `datVeKhongDuGheTra409NotEnoughSeats`: kiểm tra các quy tắc đặt vé (4.3.1).
  - `thanhToanBiTuChoiHoanTacDuLieuVaTra402`: chứng minh khi `FakePaymentGateway` từ chối (`> 1.000.000đ`), trả `402 PAYMENT_FAILED`, `available_seats` giữ nguyên và không tạo bản ghi `bookings` (4.3.3).
  - `huyVeConfirmedTraLaiGheVaVeDaHuyTra409`: kiểm tra `POST /api/bookings/{id}/cancel` hoàn ghế, trả `409 INVALID_STATE` khi huỷ lại, `404` khi không tồn tại (4.3.4a).
- **`BookingConcurrencyTest`** (kiểm tra đồng thời qua `TestRestTemplate` và ràng buộc DB):
  - `nhieuLuongDatCungLucKhongBanVuotSoGhe`: 20 luồng đặt cùng lúc vào suất 8 ghế -> đúng 8 `201`, 12 `409 NOT_ENOUGH_SEATS`, `available_seats = 0`, mọi vé `CONFIRMED` đều có `paymentRef`.
  - `nhieuLuongDatCungLucLanThanhToanBiTuChoiVanDungMaVaDuLieu`: 10 luồng đồng thời gồm 5 luồng hợp lệ và 5 luồng vượt hạn mức `1.000.000đ` -> đúng 5 `201` và 5 `402 PAYMENT_FAILED`, `available_seats` khớp chính xác `initialSeats - soldSeats`.
  - `huyVeDongThoiChiHoanGheMotLan`: 5 luồng cùng huỷ 1 vé -> chỉ 1 thành công `200`, 4 nhận `409 INVALID_STATE`, ghế chỉ cộng lại 1 lần.
  - `rangBuocCsdlChanAvailableSeatsAm`: kiểm tra CSDL chặn `UPDATE showtimes SET available_seats = -1` (4.3.4b).

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Cách chống bán vượt ghế khi `FakePaymentGateway.charge` mất ~80ms/lần và có sẵn `LOCK_TIMEOUT=10000` | Dùng `@Lock(LockModeType.PESSIMISTIC_WRITE)` trên dòng `showtimes` thay cho optimistic locking (`@Version`) | Giữ và bổ sung thêm `CHECK (available_seats >= 0)` trong `schema.sql` để bảo vệ hai lớp; optimistic locking sẽ gây retry hoặc gọi thanh toán thừa khi tranh chấp. Đã kiểm chứng bằng `BookingConcurrencyTest.nhieuLuongDatCungLucKhongBanVuotSoGhe` (20 luồng đồng thời). |
| 2 | Cách đảm bảo hoàn tác sạch khi thanh toán lỗi giữa nhiều luồng đồng thời | Đặt kiểm tra ghế, gọi `charge()` và cập nhật DB trong cùng `@Transactional`, gọi `charge()` trước khi ghi thay đổi để rollback không làm mất ghế hợp lệ | Giữ. Nhờ giữ khoá dòng đến hết transaction và rollback khi ném `PaymentFailedException`, các luồng hợp lệ khác vẫn đặt được ghế còn lại. Đã kiểm chứng bằng `nhieuLuongDatCungLucLanThanhToanBiTuChoiVanDungMaVaDuLieu`. |
| 3 | Kiểm tra lại các câu SQL Pha 1 và test thực thi trên H2 | Viết test chạy trực tiếp các file SQL trên H2 và phát hiện `f2_doanh_thu_theo_phong.sql` bị đếm trùng `so_suat` khi dùng `COUNT(s.id)` | Sửa `COUNT(s.id)` thành `COUNT(DISTINCT s.id)` trong `f2_doanh_thu_theo_phong.sql` và giữ bộ `SqlVerificationTest` để đối chiếu kết quả thực tế trên H2. |
