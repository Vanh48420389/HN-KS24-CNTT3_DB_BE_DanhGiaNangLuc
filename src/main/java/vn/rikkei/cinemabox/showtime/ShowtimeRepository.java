package vn.rikkei.cinemabox.showtime;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {
    // 4.1.4. Xem chi tiết một vé – GET /api/bookings/{id}
// • Làm endpoint theo đúng cách tổ chức của API mẫu: controller, service, DTO 
// BookingDetailResponse gồm đúng 7 trường dưới đây. Tên khách, tên phim, giờ 
// chiếu lấy qua quan hệ của vé.
// GET /api/bookings/3   ->  200
// { "id": 3, "customerName": "Nguy n Văn An",
// ễ
// ỏ
//   "movieTitle": "Hành Tinh Cát Đ ", "startTime": "2026-12-04T20:30:00",
//   "quantity": 2, "totalAmount": 180000, "status": "CANCELLED" }
// • startTime là giờ bắt đầu của suất chiếu, dạng yyyy-MM-ddTHH:mm:ss. Vé ở trạng 
// thái nào cũng xem được.
// • id không tồn tại: trả 404, body đúng định dạng lỗi chung với error là NOT_FOUND.
    
}
