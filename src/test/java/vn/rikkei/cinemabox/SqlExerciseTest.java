package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

class SqlExerciseTest {
    private SingleConnectionDataSource source;
    private JdbcTemplate db;

    @BeforeEach
    void createTestDatabase() {
        source = new SingleConnectionDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL", "sa", "", true);
        db = new JdbcTemplate(source);
        new ResourceDatabasePopulator(new ClassPathResource("schema.sql")).execute(source);
        db.update("""
                insert into movies (id,title,genre,duration_min,age_rating,release_date) values
                (40,'Z','ACTION',90,'P','2026-11-01'), (41,'A','ACTION',90,'P','2026-11-01'),
                (42,'M','DRAMA',90,'P','2026-11-30'), (43,'N','COMEDY',90,'P','2026-12-01'),
                (44,'O','HORROR',90,'P','2026-10-31')
                """);
        db.update("insert into rooms (id,name,total_seats) values (10,'A',20),(20,'Z',20)");
        db.update("""
                insert into showtimes (id,movie_id,room_id,start_time,price,available_seats) values
                (51,40,20,'2027-02-02 18:00:00',50000,2), (52,41,10,'2027-02-02 18:00:00',50000,1),
                (53,42,20,'2026-12-08 23:59:59',50000,1), (54,42,10,'2027-02-02 17:59:59',50000,9),
                (55,44,10,'2027-02-02 19:00:00',50000,0), (56,40,10,'2027-02-03 00:00:00',50000,5)
                """);
        db.update("""
                insert into customers (id,full_name,email,member_level) values
                (60,'An','a@example.com','GOLD'), (61,'An','b@example.com','STANDARD'), (62,'Ba','c@example.com','GOLD')
                """);
        db.update("""
                insert into bookings (id,customer_id,showtime_id,quantity,total_amount,status) values
                (71,60,51,2,100000,'CONFIRMED'), (72,60,56,4,200000,'CONFIRMED'),
                (73,61,53,6,300000,'CONFIRMED'), (74,62,55,6,300000,'CANCELLED'),
                (75,62,52,2,100000,'CONFIRMED'), (76,62,54,3,150000,'CONFIRMED')
                """);
    }

    @AfterEach
    void closeDatabase() {
        source.destroy();
    }

    @Test
    void internQueriesRespectBoundariesAliasesAndTies() throws Exception {
        assertThat(results("intern/i1_phim_thang_11.sql", "title", "genre", "release_date"))
                .containsExactly("A|ACTION|2026-11-01", "Z|ACTION|2026-11-01", "M|DRAMA|2026-11-30");
        assertThat(results("intern/i2_suat_buoi_toi.sql", "title", "room_name", "start_time", "available_seats"))
                .containsExactly("M|Z|2026-12-08 23:59:59|1", "A|A|2027-02-02 18:00:00|1", "Z|Z|2027-02-02 18:00:00|2");
        assertThat(results("intern/i3_ve_khach_gold.sql", "booking_id", "full_name", "title", "total_amount"))
                .containsExactly("72|An|Z|200000", "76|Ba|M|150000", "71|An|Z|100000", "75|Ba|A|100000");
    }

    @Test
    void fresherQueriesCountConfirmedQuantitiesAndIncludeUnsoldGenres() throws Exception {
        assertThat(results("fresher/f2_ve_theo_the_loai.sql", "genre", "so_phim", "so_ve"))
                .containsExactly("DRAMA|1|9", "ACTION|2|8", "COMEDY|1|0", "HORROR|1|0");
        assertThat(results("fresher/f3_khach_mua_nhieu.sql", "full_name", "email", "tong_ve"))
                .containsExactly("An|a@example.com|6", "An|b@example.com|6");
    }

    @Test
    void employeesEnforceKeysDefaultsAndChecks() throws Exception {
        db.execute(Files.readString(Path.of("sql/fresher/f1_employees.sql")));
        String hire = "insert into employees(full_name,email,role,room_id,salary) values(?,?,?,?,?)";
        db.update(hire, "An", "an@example.com", "CASHIER", null, 4_000_000);
        db.update(hire, "Ba", "ba@example.com", "MANAGER", 10, 5_000_000);
        db.update(hire, "Chi", "chi@example.com", "TECHNICIAN", 20, 6_000_000);
        assertThat(db.queryForObject("select count(distinct id) from employees", Long.class)).isEqualTo(3);
        assertThat(db.queryForObject("select hired_at from employees where room_id is null", LocalDate.class))
                .isEqualTo(db.queryForObject("select current_date", LocalDate.class));
        List<Object[]> invalidRows = List.of(
                new Object[]{"An", "an@example.com", "CASHIER", null, 4_000_000},
                new Object[]{"An", "new@example.com", "CASHIER", 99, 4_000_000},
                new Object[]{"An", "new@example.com", "INTERN", null, 4_000_000},
                new Object[]{"An", "new@example.com", "CASHIER", null, 3_999_999},
                new Object[]{null, "new@example.com", "CASHIER", null, 4_000_000},
                new Object[]{"An", null, "CASHIER", null, 4_000_000},
                new Object[]{"An", "new@example.com", null, null, 4_000_000},
                new Object[]{"An", "new@example.com", "CASHIER", null, null});
        for (Object[] row : invalidRows) {
            assertThatThrownBy(() -> db.update(hire, row)).isInstanceOf(DataIntegrityViolationException.class);
        }
        assertThatThrownBy(() -> db.update("""
                insert into employees(full_name,email,role,salary,hired_at)
                values('An','new@example.com','CASHIER',4000000,null)
                """)).isInstanceOf(DataIntegrityViolationException.class);
    }

    private List<String> results(String path, String... columns) throws Exception {
        String query = Files.readString(Path.of("sql").resolve(path));
        return db.query(query, rs -> {
            var metadata = rs.getMetaData();
            List<String> labels = new ArrayList<>();
            for (int i = 1; i <= metadata.getColumnCount(); i++) {
                labels.add(metadata.getColumnLabel(i).toLowerCase(Locale.ROOT));
            }
            assertThat(labels).containsExactlyElementsOf(Arrays.asList(columns));
            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                List<String> row = new ArrayList<>();
                for (String label : labels) {
                    row.add(rs.getString(label));
                }
                rows.add(String.join("|", row));
            }
            return rows;
        });
    }
}
