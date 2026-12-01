package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class SqlVerificationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String readSql(String relativePath) throws Exception {
        String raw = Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
        return raw.lines()
                .filter(line -> !line.trim().startsWith("--"))
                .reduce("", (a, b) -> a + "\n" + b)
                .trim();
    }

    @Test
    void i1PhimDaiDungCotVaThuTu() throws Exception {
        List<Map<String, Object>> rows = jdbc.queryForList(readSql("sql/intern/i1_phim_dai.sql"));
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0)).containsEntry("TITLE", "Lời Hứa Năm Ấy")
                .containsEntry("GENRE", "DRAMA")
                .containsEntry("DURATION_MIN", 115);
        assertThat(rows.get(1)).containsEntry("TITLE", "Ba Chàng Ngốc Ở Đà Lạt")
                .containsEntry("GENRE", "COMEDY")
                .containsEntry("DURATION_MIN", 110);
        assertThat(rows.get(2)).containsEntry("TITLE", "Nụ Cười Mùa Thu")
                .containsEntry("GENRE", "DRAMA")
                .containsEntry("DURATION_MIN", 105);
    }

    @Test
    void i2SuatTheoGiaDungKhoangVaConGhe() throws Exception {
        List<Map<String, Object>> rows = jdbc.queryForList(readSql("sql/intern/i2_suat_theo_gia.sql"));
        assertThat(rows).hasSize(3);
        assertThat(rows.get(0)).containsEntry("PRICE", 110000L).containsEntry("ROOM_NAME", "Phòng 1");
        assertThat(rows.get(1)).containsEntry("PRICE", 100000L).containsEntry("ROOM_NAME", "Phòng 1");
        assertThat(rows.get(2)).containsEntry("PRICE", 90000L).containsEntry("ROOM_NAME", "Phòng 3");
    }

    @Test
    void i3VeDaHuyDungThuTuMoiNhatTruoc() throws Exception {
        List<Map<String, Object>> rows = jdbc.queryForList(readSql("sql/intern/i3_ve_da_huy.sql"));
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsEntry("BOOKING_ID", 8L).containsEntry("FULL_NAME", "Phạm Thu Dung");
        assertThat(rows.get(1)).containsEntry("BOOKING_ID", 3L).containsEntry("FULL_NAME", "Nguyễn Văn An");
    }

    @Test
    void f1PromotionsChanDuLieuSaiVaNhanDuLieuDung() throws Exception {
        jdbc.execute("DROP TABLE IF EXISTS promotions");
        jdbc.execute(readSql("sql/fresher/f1_promotions.sql"));
        try {
            // Hợp lệ: movie_id NULL, valid_to == valid_from, không truyền created_at
            jdbc.update("""
                    INSERT INTO promotions (code, discount_percent, movie_id, valid_from, valid_to)
                    VALUES ('PROMO10', 10, NULL, ?, ?)
                    """, Date.valueOf("2026-12-01"), Date.valueOf("2026-12-01"));

            // Hợp lệ: có movie_id tồn tại, discount = 50
            jdbc.update("""
                    INSERT INTO promotions (code, discount_percent, movie_id, valid_from, valid_to)
                    VALUES ('VIP50', 50, 1, ?, ?)
                    """, Date.valueOf("2026-12-01"), Date.valueOf("2026-12-31"));

            List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM promotions ORDER BY id");
            assertThat(rows).hasSize(2);
            assertThat(rows.get(0).get("CREATED_AT")).isNotNull();

            // Sai: trùng code
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO promotions (code, discount_percent, valid_from, valid_to)
                    VALUES ('PROMO10', 15, ?, ?)
                    """, Date.valueOf("2026-12-01"), Date.valueOf("2026-12-05")))
                    .isInstanceOf(DataAccessException.class);

            // Sai: code quá 20 ký tự
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO promotions (code, discount_percent, valid_from, valid_to)
                    VALUES ('123456789012345678901', 15, ?, ?)
                    """, Date.valueOf("2026-12-01"), Date.valueOf("2026-12-05")))
                    .isInstanceOf(DataAccessException.class);

            // Sai: discount_percent ngoài [1, 50]
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO promotions (code, discount_percent, valid_from, valid_to)
                    VALUES ('ZERO', 0, ?, ?)
                    """, Date.valueOf("2026-12-01"), Date.valueOf("2026-12-05")))
                    .isInstanceOf(DataAccessException.class);
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO promotions (code, discount_percent, valid_from, valid_to)
                    VALUES ('OVER50', 51, ?, ?)
                    """, Date.valueOf("2026-12-01"), Date.valueOf("2026-12-05")))
                    .isInstanceOf(DataAccessException.class);

            // Sai: movie_id không tồn tại
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO promotions (code, discount_percent, movie_id, valid_from, valid_to)
                    VALUES ('BADMOVIE', 20, 9999, ?, ?)
                    """, Date.valueOf("2026-12-01"), Date.valueOf("2026-12-05")))
                    .isInstanceOf(DataAccessException.class);

            // Sai: valid_to < valid_from
            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO promotions (code, discount_percent, valid_from, valid_to)
                    VALUES ('BADDATE', 20, ?, ?)
                    """, Date.valueOf("2026-12-10"), Date.valueOf("2026-12-05")))
                    .isInstanceOf(DataAccessException.class);
        } finally {
            jdbc.execute("DROP TABLE IF EXISTS promotions");
        }
    }

    @Test
    void f2DoanhThuTheoPhongDemMoiSuatMotLanVaKhongNull() throws Exception {
        List<Map<String, Object>> rows = jdbc.queryForList(readSql("sql/fresher/f2_doanh_thu_theo_phong.sql"));
        assertThat(rows).hasSize(4);

        // Phòng IMAX: 4 suất (1, 4, 11, 14); CONFIRMED = 216000 + 480000 + 324000 + 234000 = 1254000
        assertRow(rows.get(0), "Phòng IMAX", 4L, 1254000L);
        // Phòng 1: 4 suất (2, 6, 9, 13); CONFIRMED = 540000 + 550000 = 1090000
        assertRow(rows.get(1), "Phòng 1", 4L, 1090000L);
        // Phòng 3: 3 suất (3, 7, 12); CONFIRMED = 67500 + 150000 + 180000 + 54000 = 451500
        assertRow(rows.get(2), "Phòng 3", 3L, 451500L);
        // Phòng 2: 3 suất (5, 8, 10); CONFIRMED = 150000 + 170000 + 95000 = 415000
        assertRow(rows.get(3), "Phòng 2", 3L, 415000L);
    }

    private void assertRow(Map<String, Object> row, String roomName, long expectedSuat, long expectedDoanhThu) {
        assertThat(row.get("ROOM_NAME")).isEqualTo(roomName);
        assertThat(((Number) row.get("SO_SUAT")).longValue()).isEqualTo(expectedSuat);
        assertThat(((Number) row.get("DOANH_THU")).longValue()).isEqualTo(expectedDoanhThu);
    }

    @Test
    void f3PhimBanChayDungDieuKienVaThuTu() throws Exception {
        List<Map<String, Object>> rows = jdbc.queryForList(readSql("sql/fresher/f3_phim_ban_chay.sql"));
        assertThat(rows).isNotEmpty();
        for (Map<String, Object> row : rows) {
            assertThat(((Number) row.get("SO_LUOT_DAT")).longValue()).isGreaterThanOrEqualTo(2L);
        }
        // Biệt Đội Sấm Sét có 3 lượt (2 + 4 + 3 = 9 vé) đứng đầu
        assertThat(rows.get(0)).containsEntry("TITLE", "Biệt Đội Sấm Sét")
                .containsEntry("SO_LUOT_DAT", 3L)
                .containsEntry("TONG_VE", 9L);
    }
}
