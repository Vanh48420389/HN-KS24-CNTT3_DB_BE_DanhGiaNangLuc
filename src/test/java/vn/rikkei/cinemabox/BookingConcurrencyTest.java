package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.booking.BookingResponse;
import vn.rikkei.cinemabox.booking.CreateBookingRequest;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class BookingConcurrencyTest {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private Showtime createTestShowtime(long price, int seats) {
        Showtime s = new Showtime();
        s.setMovie(movieRepository.findById(1L).orElseThrow());
        s.setRoom(roomRepository.findById(1L).orElseThrow());
        s.setStartTime(LocalDateTime.of(2026, 12, 20, 19, 0));
        s.setPrice(price);
        s.setAvailableSeats(seats);
        return showtimeRepository.saveAndFlush(s);
    }

    private void cleanupShowtime(Long showtimeId) {
        jdbc.update("DELETE FROM bookings WHERE showtime_id = ?", showtimeId);
        jdbc.update("DELETE FROM showtimes WHERE id = ?", showtimeId);
    }

    @Test
    void nhieuLuongDatCungLucKhongBanVuotSoGhe() throws Exception {
        int initialSeats = 8;
        int totalRequests = 20;
        Showtime testShowtime = createTestShowtime(100_000L, initialSeats);
        Long showtimeId = testShowtime.getId();

        try {
            ExecutorService pool = Executors.newFixedThreadPool(totalRequests);
            CountDownLatch ready = new CountDownLatch(totalRequests);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<ResponseEntity<Map>>> futures = new ArrayList<>();

            for (int i = 0; i < totalRequests; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return rest.postForEntity(
                            "/api/bookings",
                            new CreateBookingRequest(2L, showtimeId, 1),
                            Map.class);
                }));
            }

            ready.await();
            start.countDown();

            int ok201 = 0;
            int conflict409 = 0;
            for (Future<ResponseEntity<Map>> f : futures) {
                ResponseEntity<Map> res = f.get();
                if (res.getStatusCode() == HttpStatus.CREATED) {
                    ok201++;
                    assertThat(res.getBody()).containsEntry("status", "CONFIRMED");
                    assertThat(res.getBody().get("paymentRef")).asString().startsWith("PAY-");
                } else if (res.getStatusCode() == HttpStatus.CONFLICT) {
                    conflict409++;
                    assertThat(res.getBody()).containsEntry("error", "NOT_ENOUGH_SEATS");
                } else {
                    throw new AssertionError("Mã HTTP không mong đợi: " + res.getStatusCode() + " body=" + res.getBody());
                }
            }
            pool.shutdown();

            assertThat(ok201).isEqualTo(initialSeats);
            assertThat(conflict409).isEqualTo(totalRequests - initialSeats);

            Showtime updated = showtimeRepository.findById(showtimeId).orElseThrow();
            assertThat(updated.getAvailableSeats()).isEqualTo(0);

            List<Booking> confirmed = bookingRepository.findAll().stream()
                    .filter(b -> b.getShowtime().getId().equals(showtimeId) && "CONFIRMED".equals(b.getStatus()))
                    .toList();
            assertThat(confirmed).hasSize(initialSeats);
            assertThat(confirmed).allSatisfy(b -> assertThat(b.getPaymentRef()).isNotBlank());
        } finally {
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void nhieuLuongDatCungLucLanThanhToanBiTuChoiVanDungMaVaDuLieu() throws Exception {
        // Giá 250.000đ, 10 ghế ban đầu:
        // - 5 request hợp lệ (qty=1 => 250.000đ <= 1.000.000đ -> phải thành công 201)
        // - 5 request vượt hạn mức (qty=5 => 1.250.000đ > 1.000.000đ -> luôn đủ >=5 ghế để đi tới thanh toán và bị từ chối 402)
        int initialSeats = 10;
        Showtime testShowtime = createTestShowtime(250_000L, initialSeats);
        Long showtimeId = testShowtime.getId();

        try {
            int validCount = 5;
            int failingCount = 5;
            int total = validCount + failingCount;
            ExecutorService pool = Executors.newFixedThreadPool(total);
            CountDownLatch ready = new CountDownLatch(total);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<ResponseEntity<Map>>> futures = new ArrayList<>();

            for (int i = 0; i < total; i++) {
                int qty = (i % 2 == 0) ? 1 : 5;
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return rest.postForEntity(
                            "/api/bookings",
                            new CreateBookingRequest(2L, showtimeId, qty),
                            Map.class);
                }));
            }

            ready.await();
            start.countDown();

            int ok201 = 0;
            int paymentFailed402 = 0;
            for (Future<ResponseEntity<Map>> f : futures) {
                ResponseEntity<Map> res = f.get();
                if (res.getStatusCode() == HttpStatus.CREATED) {
                    ok201++;
                } else if (res.getStatusCode() == HttpStatus.PAYMENT_REQUIRED) {
                    paymentFailed402++;
                    assertThat(res.getBody()).containsEntry("error", "PAYMENT_FAILED");
                } else {
                    throw new AssertionError("Mã HTTP không mong đợi: " + res.getStatusCode() + " body=" + res.getBody());
                }
            }
            pool.shutdown();

            assertThat(ok201).isEqualTo(validCount);
            assertThat(paymentFailed402).isEqualTo(failingCount);

            Showtime updated = showtimeRepository.findById(showtimeId).orElseThrow();
            int soldSeats = bookingRepository.findAll().stream()
                    .filter(b -> b.getShowtime().getId().equals(showtimeId) && "CONFIRMED".equals(b.getStatus()))
                    .mapToInt(Booking::getQuantity)
                    .sum();
            assertThat(soldSeats).isEqualTo(5);
            assertThat(updated.getAvailableSeats()).isEqualTo(initialSeats - soldSeats);
        } finally {
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void huyVeDongThoiChiHoanGheMotLan() throws Exception {
        Showtime testShowtime = createTestShowtime(80_000L, 10);
        Long showtimeId = testShowtime.getId();
        try {
            ResponseEntity<BookingResponse> created = rest.postForEntity(
                    "/api/bookings",
                    new CreateBookingRequest(2L, showtimeId, 3),
                    BookingResponse.class);
            assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
            Long bookingId = created.getBody().id();

            int threads = 5;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch start = new CountDownLatch(1);
            List<Callable<ResponseEntity<Map>>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                tasks.add(() -> {
                    ready.countDown();
                    start.await();
                    return rest.postForEntity("/api/bookings/" + bookingId + "/cancel", null, Map.class);
                });
            }
            List<Future<ResponseEntity<Map>>> futures = new ArrayList<>();
            for (Callable<ResponseEntity<Map>> t : tasks) {
                futures.add(pool.submit(t));
            }
            ready.await();
            start.countDown();

            int ok200 = 0;
            int conflict409 = 0;
            for (Future<ResponseEntity<Map>> f : futures) {
                ResponseEntity<Map> res = f.get();
                if (res.getStatusCode() == HttpStatus.OK) {
                    ok200++;
                } else if (res.getStatusCode() == HttpStatus.CONFLICT) {
                    conflict409++;
                    assertThat(res.getBody()).containsEntry("error", "INVALID_STATE");
                } else {
                    throw new AssertionError("Mã không mong đợi: " + res.getStatusCode());
                }
            }
            pool.shutdown();

            assertThat(ok200).isEqualTo(1);
            assertThat(conflict409).isEqualTo(threads - 1);
            assertThat(showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats()).isEqualTo(10);
        } finally {
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void rangBuocCsdlChanAvailableSeatsAm() {
        Showtime testShowtime = createTestShowtime(80_000L, 1);
        Long showtimeId = testShowtime.getId();
        try {
            assertThatThrownBy(() -> jdbc.update(
                    "UPDATE showtimes SET available_seats = -1 WHERE id = ?", showtimeId))
                    .isInstanceOf(DataAccessException.class);
        } finally {
            cleanupShowtime(showtimeId);
        }
    }
}
