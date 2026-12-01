package vn.rikkei.cinemabox.booking;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.SimpleJdbcInsert;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:booking_tests;MODE=MySQL;LOCK_TIMEOUT=10000")
@AutoConfigureMockMvc
class BookingApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    long customerId;
    long movieId;
    long roomId;

    @BeforeEach
    void createFixtures() {
        String tag = UUID.randomUUID().toString();
        customerId = insert("customers", Map.of("full_name", "Khách thử", "email", tag + "@example.com"));
        roomId = insert("rooms", Map.of("name", tag, "total_seats", 100));
        movieId = insert("movies", Map.of("title", tag, "genre", "DRAMA", "duration_min", 95,
                "age_rating", "P", "release_date", LocalDate.of(2026, 11, 1)));
    }

    @Test
    void goldBuysLastSeatsWithRoundedPrice() throws Exception {
        db.update("update customers set member_level = 'GOLD' where id = ?", customerId);
        long show = showtime(100_003, 3);
        MockHttpServletResponse response = book(show, 3);
        assertThat(response.getStatus()).isEqualTo(201);
        JsonNode body = body(response);
        assertThat(body.size()).isEqualTo(8);
        assertThat(body.path("customerId").asLong()).isEqualTo(customerId);
        assertThat(body.path("showtimeId").asLong()).isEqualTo(show);
        assertThat(body.path("quantity").asInt()).isEqualTo(3);
        assertThat(body.path("totalAmount").asLong()).isEqualTo(240_007);
        assertThat(body.path("status").asText()).isEqualTo("CONFIRMED");
        assertThat(body.path("paymentRef").asText()).matches("PAY-[0-9A-F]{8}");
        assertThat(body.path("createdAt").asText()).isNotBlank();
        assertThat(db.queryForObject("select payment_ref from bookings where id = ? and total_amount = ?",
                String.class, body.required("id").asLong(), 240_007)).isEqualTo(body.get("paymentRef").asText());
        assertError(book(show, 1), 409, "NOT_ENOUGH_SEATS", "/api/bookings");
        assertInventory(show, 0, 3, 1);
    }

    @Test
    void declinedPaymentRollsBackAndSeatsCanBeSold() throws Exception {
        long show = showtime(250_000, 6);
        assertError(book(show, 5), 402, "PAYMENT_FAILED", "/api/bookings");
        assertInventory(show, 6, 0, 0);
        MockHttpServletResponse atLimit = book(show, 4);
        assertThat(atLimit.getStatus()).isEqualTo(201);
        assertThat(body(atLimit).required("totalAmount").asLong()).isEqualTo(1_000_000);
        assertInventory(show, 2, 4, 1);
    }

    @Test
    void invalidOrMissingInputLeavesInventoryIntact() throws Exception {
        long show = showtime(50_000, 2);
        MockHttpServletResponse empty = postJson("{}");
        assertError(empty, 400, "VALIDATION_FAILED", "/api/bookings");
        assertThat(body(empty).required("details").findValuesAsText("field"))
                .containsExactlyInAnyOrder("customerId", "showtimeId", "quantity");
        assertError(book(show, 0), 400, "VALIDATION_FAILED", "/api/bookings");
        assertError(book(show, 7), 400, "VALIDATION_FAILED", "/api/bookings");
        assertError(book(show, 3), 409, "NOT_ENOUGH_SEATS", "/api/bookings");
        assertError(book(-1, 1), 404, "NOT_FOUND", "/api/bookings");
        assertError(postJson(json.writeValueAsString(Map.of("customerId", -1, "showtimeId", show, "quantity", 1))),
                404, "NOT_FOUND", "/api/bookings");
        assertError(postJson(json.writeValueAsString(Map.of("customerId", customerId, "showtimeId", show, "quantity", 1.5))),
                400, "BAD_REQUEST", "/api/bookings");
        assertError(postJson(json.writeValueAsString(Map.of("customerId", customerId, "showtimeId", show, "quantity", "2"))),
                400, "BAD_REQUEST", "/api/bookings");
        assertInventory(show, 2, 0, 0);
    }

    @Test
    void simultaneousBuyersSellExactlyTheCapacityOfEachShow() throws Exception {
        long first = showtime(80_000, 4);
        long second = showtime(90_000, 3);
        List<Callable<MockHttpServletResponse>> calls = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            calls.add(() -> book(first, 1));
            calls.add(() -> book(second, 1));
        }
        int firstSuccesses = 0;
        int secondSuccesses = 0;
        for (MockHttpServletResponse result : runTogether(calls)) {
            if (result.getStatus() == 201) {
                long show = body(result).required("showtimeId").asLong();
                assertThat(show).isIn(first, second);
                if (show == first) {
                    firstSuccesses++;
                } else {
                    secondSuccesses++;
                }
            } else {
                assertError(result, 409, "NOT_ENOUGH_SEATS", "/api/bookings");
            }
        }
        assertThat(firstSuccesses).isEqualTo(4);
        assertThat(secondSuccesses).isEqualTo(3);
        assertInventory(first, 0, 4, 4);
        assertInventory(second, 0, 3, 3);
    }

    @Test
    void concurrentDeclinesLeaveSeatsForPayingCustomers() throws Exception {
        long show = showtime(250_000, 12);
        List<Callable<MockHttpServletResponse>> calls = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            calls.add(() -> book(show, 5));
            calls.add(() -> book(show, 1));
        }
        List<MockHttpServletResponse> results = runTogether(calls);
        for (int i = 0; i < results.size(); i += 2) {
            assertError(results.get(i), 402, "PAYMENT_FAILED", "/api/bookings");
            assertThat(results.get(i + 1).getStatus()).isEqualTo(201);
        }
        assertInventory(show, 6, 6, 6);
    }

    @Test
    void simultaneousCancellationsReturnSeatsOnlyOnce() throws Exception {
        long show = showtime(80_000, 2);
        JsonNode original = body(book(show, 2));
        String path = "/api/bookings/" + original.required("id").asLong() + "/cancel";
        Callable<MockHttpServletResponse> cancel = () -> mvc.perform(post(path)).andReturn().getResponse();
        List<MockHttpServletResponse> results = runTogether(List.of(cancel, cancel));
        assertThat(results).extracting(MockHttpServletResponse::getStatus).containsExactlyInAnyOrder(200, 409);
        for (MockHttpServletResponse result : results) {
            if (result.getStatus() == 200) {
                assertThat(body(result).required("status").asText()).isEqualTo("CANCELLED");
                assertThat(body(result).required("paymentRef")).isEqualTo(original.required("paymentRef"));
            } else {
                assertError(result, 409, "INVALID_STATE", path);
            }
        }
        assertThat(db.queryForObject("select status from bookings where id = ?", String.class,
                original.required("id").asLong())).isEqualTo("CANCELLED");
        assertInventory(show, 2, 0, 0);
        String missing = "/api/bookings/-1/cancel";
        assertError(mvc.perform(post(missing)).andReturn().getResponse(), 404, "NOT_FOUND", missing);
    }

    @Test
    void databaseRejectsNegativeSeats() {
        long show = showtime(80_000, 1);
        assertThatThrownBy(() -> db.update("update showtimes set available_seats = -1 where id = ?", show))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertInventory(show, 1, 0, 0);
    }

    private long insert(String table, Map<String, ?> fields) {
        return new SimpleJdbcInsert(db).withTableName(table).usingColumns(fields.keySet().toArray(String[]::new))
                .usingGeneratedKeyColumns("id").executeAndReturnKey(fields).longValue();
    }

    private long showtime(long price, int seats) {
        return insert("showtimes", Map.of("movie_id", movieId, "room_id", roomId, "price", price,
                "available_seats", seats, "start_time", LocalDateTime.now().plusDays(1)));
    }

    private MockHttpServletResponse book(long show, int quantity) throws Exception {
        return postJson(json.writeValueAsString(Map.of("customerId", customerId, "showtimeId", show, "quantity", quantity)));
    }

    private MockHttpServletResponse postJson(String data) throws Exception {
        return mvc.perform(post("/api/bookings").contentType(MediaType.APPLICATION_JSON).content(data))
                .andReturn().getResponse();
    }

    private JsonNode body(MockHttpServletResponse response) throws Exception {
        return json.readTree(response.getContentAsByteArray());
    }

    private void assertError(MockHttpServletResponse response, int status, String code, String path) throws Exception {
        assertThat(response.getStatus()).isEqualTo(status);
        JsonNode error = body(response);
        assertThat(error.required("status").asInt()).isEqualTo(status);
        assertThat(error.required("error").asText()).isEqualTo(code);
        assertThat(error.required("path").asText()).isEqualTo(path);
        assertThat(error.required("message").asText()).isNotBlank();
        assertThat(error.required("timestamp").asText()).isNotBlank();
        assertThat(error.required("details").isArray()).isTrue();
    }

    private void assertInventory(long show, int remaining, int sold, int confirmedBookings) {
        assertThat(db.queryForObject("select available_seats from showtimes where id = ?", Integer.class, show))
                .isEqualTo(remaining);
        Map<String, Object> totals = db.queryForMap("""
                select coalesce(sum(quantity), 0) as sold, count(*) as bookings, count(payment_ref) as paid
                from bookings where showtime_id = ? and status = 'CONFIRMED'
                """, show);
        assertThat(((Number) totals.get("sold")).intValue()).isEqualTo(sold);
        assertThat(((Number) totals.get("bookings")).intValue()).isEqualTo(confirmedBookings);
        assertThat(((Number) totals.get("paid")).intValue()).isEqualTo(confirmedBookings);
    }

    private List<MockHttpServletResponse> runTogether(List<Callable<MockHttpServletResponse>> calls) throws Exception {
        CyclicBarrier start = new CyclicBarrier(calls.size());
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        try {
            List<Future<MockHttpServletResponse>> futures = new ArrayList<>();
            for (Callable<MockHttpServletResponse> call : calls) {
                futures.add(pool.submit(() -> {
                    start.await(15, SECONDS);
                    return call.call();
                }));
            }
            List<MockHttpServletResponse> results = new ArrayList<>();
            for (Future<MockHttpServletResponse> future : futures) {
                results.add(future.get(30, SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
