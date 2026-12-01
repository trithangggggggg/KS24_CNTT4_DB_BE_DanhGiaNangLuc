package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.equalTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:catalog_tests;MODE=MySQL")
@AutoConfigureMockMvc
class CatalogApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired RoomRepository rooms;

    @Test
    void roomCountsOnlyItsOwnShowtimes() throws Exception {
        Room room = new Room();
        room.setName("Phòng kiểm thử");
        room.setTotalSeats(37);
        long id = rooms.saveAndFlush(room).getId();
        String path = "/api/rooms/" + id;
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$.id").value(id)).andExpect(jsonPath("$.name").value(room.getName()))
                .andExpect(jsonPath("$.totalSeats").value(37)).andExpect(jsonPath("$.showtimeCount").value(0));
        db.update("""
                insert into showtimes (movie_id, room_id, start_time, price, available_seats)
                select min(id), ?, current_timestamp, 80000, 20 from movies
                """, id);
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(jsonPath("$.showtimeCount").value(1));
        mvc.perform(get("/api/rooms/-1")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void customerCreationTrimsNameDefaultsLevelAndRejectsDuplicate() throws Exception {
        String email = UUID.randomUUID() + "@example.com";
        String request = json.writeValueAsString(Map.of("fullName", "  Trần Thu  ", "email", email));
        byte[] bytes = create(request).andExpect(status().isCreated()).andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$.fullName").value("Trần Thu")).andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD")).andExpect(jsonPath("$.createdAt").isString())
                .andReturn().getResponse().getContentAsByteArray();
        JsonNode created = json.readTree(bytes);
        assertThat(created.required("phone").isNull()).isTrue();
        byte[] fetched = mvc.perform(get("/api/customers/{id}", created.required("id").asLong()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        assertThat(json.readTree(fetched)).isEqualTo(created);
        create(request).andExpect(status().isConflict()).andExpect(jsonPath("$.error").value("CONFLICT"));
        assertThat(db.queryForObject("select count(*) from customers where email = ?", Long.class, email)).isEqualTo(1);
        mvc.perform(get("/api/customers/-1")).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void invalidCustomersAndParametersUseCommonErrors() throws Exception {
        long before = db.queryForObject("select count(*) from customers", Long.class);
        create(json.writeValueAsString(Map.of("fullName", " A ", "email", "invalid", "phone", "123",
                        "memberLevel", "VIP")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field",
                        containsInAnyOrder("fullName", "email", "phone", "memberLevel")));
        create("{").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        create(json.writeValueAsString(Map.of("fullName", 1234, "email", "wrong-type@example.com")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.error").value("BAD_REQUEST"));
        assertThat(db.queryForObject("select count(*) from customers", Long.class)).isEqualTo(before);
        for (String query : new String[]{"page=-1", "page=abc", "page=", "size=0", "size=31", "size=abc", "size="}) {
            mvc.perform(get("/api/customers?" + query)).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.error").value("BAD_REQUEST")).andExpect(jsonPath("$.details").isEmpty());
        }
    }

    @Test
    void customerPagesMatchSortedEmailsAndKeepTotalsPastLastPage() throws Exception {
        var emails = db.queryForList("select email from customers order by email", String.class);
        mvc.perform(get("/api/customers")).andExpect(status().isOk()).andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(8)).andExpect(jsonPath("$.totalElements").value(emails.size()))
                .andExpect(jsonPath("$.totalPages").value((emails.size() + 7) / 8))
                .andExpect(jsonPath("$.content[*].email", equalTo(emails.stream().limit(8).toList())));
        int lastPage = (emails.size() - 1) / 3;
        mvc.perform(get("/api/customers?page={p}&size=3", lastPage)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].email", equalTo(emails.subList(lastPage * 3, emails.size()))));
        mvc.perform(get("/api/customers?page=2147483647&size=30")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty()).andExpect(jsonPath("$.totalElements").value(emails.size()));
    }

    private ResultActions create(String body) throws Exception {
        return mvc.perform(post("/api/customers").contentType(MediaType.APPLICATION_JSON).content(body));
    }
}
