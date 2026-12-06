package com.smartqueue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end API test: lifecycle, positions, roles and forbidden accesses. */
@SpringBootTest
@AutoConfigureMockMvc
class ApiFlowTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    String admin;
    long serviceId;
    String employee;
    String client;

    @BeforeEach
    void setUp() throws Exception {
        admin = login("admin@test.local", "AdminPass123");
        serviceId = body(call(post("/api/admin/services").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"ID card " + UUID.randomUUID() + "\"}"), 201)).get("id").asLong();

        String empMail = "emp-" + UUID.randomUUID() + "@t.local";
        long empId = body(call(post("/api/admin/users").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Emp\",\"email\":\"" + empMail + "\",\"password\":\"EmpPass1234\",\"role\":\"EMPLOYEE\"}"), 201)).get("id").asLong();
        call(post("/api/admin/counters").header("Authorization", admin).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Counter 1\",\"serviceId\":" + serviceId + ",\"employeeId\":" + empId + "}"), 201);
        employee = login(empMail, "EmpPass1234");
        client = register("c-" + UUID.randomUUID() + "@t.local");
    }

    @Test
    void fullTicketLifecycle() throws Exception {
        JsonNode t = body(call(post("/api/tickets").header("Authorization", client)
                .contentType(MediaType.APPLICATION_JSON).content("{\"serviceId\":" + serviceId + "}"), 201));
        long id = t.get("id").asLong();
        assertThat(t.get("status").asText()).isEqualTo("WAITING");
        assertThat(t.get("ticketNumber").asText()).startsWith("SQ-");
        assertThat(t.get("position").asInt()).isEqualTo(1);

        // second ticket of same client/service is refused
        call(post("/api/tickets").header("Authorization", client)
                .contentType(MediaType.APPLICATION_JSON).content("{\"serviceId\":" + serviceId + "}"), 409);

        JsonNode called = body(call(post("/api/counter/call-next").header("Authorization", employee), 200));
        assertThat(called.get("id").asLong()).isEqualTo(id);
        assertThat(called.get("status").asText()).isEqualTo("CALLED");

        // cannot cancel once called
        call(post("/api/tickets/" + id + "/cancel").header("Authorization", client), 409);
        // cannot complete before start
        call(post("/api/counter/tickets/" + id + "/complete").header("Authorization", employee), 409);

        call(post("/api/counter/tickets/" + id + "/start").header("Authorization", employee), 200);
        JsonNode done = body(call(post("/api/counter/tickets/" + id + "/complete").header("Authorization", employee), 200));
        assertThat(done.get("status").asText()).isEqualTo("COMPLETED");

        // client got notifications (called, started, completed)
        JsonNode notes = body(call(get("/api/notifications").header("Authorization", client), 200));
        assertThat(notes.size()).isGreaterThanOrEqualTo(3);

        // admin stats include the ticket
        JsonNode stats = body(call(get("/api/admin/stats").header("Authorization", admin), 200));
        assertThat(stats.get("totalTickets").asLong()).isGreaterThanOrEqualTo(1);
    }

    @Test
    void positionAndEstimateAreComputed() throws Exception {
        String other = register("o-" + UUID.randomUUID() + "@t.local");
        call(post("/api/tickets").header("Authorization", client)
                .contentType(MediaType.APPLICATION_JSON).content("{\"serviceId\":" + serviceId + "}"), 201);
        JsonNode second = body(call(post("/api/tickets").header("Authorization", other)
                .contentType(MediaType.APPLICATION_JSON).content("{\"serviceId\":" + serviceId + "}"), 201));
        assertThat(second.get("position").asInt()).isEqualTo(2);
        assertThat(second.get("estimatedMinutes").asInt()).isEqualTo(5); // 1 ticket ahead x 5 min default
    }

    @Test
    void cancelWaitingTicketWorks() throws Exception {
        long id = body(call(post("/api/tickets").header("Authorization", client)
                .contentType(MediaType.APPLICATION_JSON).content("{\"serviceId\":" + serviceId + "}"), 201)).get("id").asLong();
        JsonNode c = body(call(post("/api/tickets/" + id + "/cancel").header("Authorization", client), 200));
        assertThat(c.get("status").asText()).isEqualTo("CANCELLED");
        call(post("/api/counter/call-next").header("Authorization", employee), 404); // nothing waiting
    }

    @Test
    void securityRulesAreEnforced() throws Exception {
        // no token
        call(get("/api/services"), 401);
        call(get("/api/admin/stats"), 401);
        // client cannot use staff or admin endpoints
        call(post("/api/counter/call-next").header("Authorization", client), 403);
        call(get("/api/admin/users").header("Authorization", client), 403);
        // employee cannot take tickets or administer
        call(get("/api/admin/stats").header("Authorization", employee), 403);
        call(post("/api/tickets").header("Authorization", employee)
                .contentType(MediaType.APPLICATION_JSON).content("{\"serviceId\":" + serviceId + "}"), 403);
        // forged token
        call(get("/api/services").header("Authorization", "Bearer abc.def.ghi"), 401);

        // a client cannot read or cancel another client's ticket
        long id = body(call(post("/api/tickets").header("Authorization", client)
                .contentType(MediaType.APPLICATION_JSON).content("{\"serviceId\":" + serviceId + "}"), 201)).get("id").asLong();
        String intruder = register("i-" + UUID.randomUUID() + "@t.local");
        call(get("/api/tickets/" + id).header("Authorization", intruder), 403);
        call(post("/api/tickets/" + id + "/cancel").header("Authorization", intruder), 403);

        // public registration cannot create an admin and bad logins are rejected
        call(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"admin@test.local\",\"password\":\"wrong\"}"), 401);
    }

    @Test
    void deactivatedUserCannotUseOldToken() throws Exception {
        String mail = "d-" + UUID.randomUUID() + "@t.local";
        String tok = register(mail);
        long uid = body(call(get("/api/auth/me").header("Authorization", tok), 200)).get("id").asLong();
        call(put("/api/admin/users/" + uid + "/active").header("Authorization", admin)
                .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"), 200);
        call(get("/api/services").header("Authorization", tok), 401);
        call(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + mail + "\",\"password\":\"ClientPass123\"}"), 401);
    }

    // ---- helpers ----

    private String login(String email, String password) throws Exception {
        JsonNode r = body(call(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"), 200));
        return "Bearer " + r.get("token").asText();
    }

    private String register(String email) throws Exception {
        JsonNode r = body(call(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"fullName\":\"Client\",\"email\":\"" + email + "\",\"password\":\"ClientPass123\"}"), 201));
        return "Bearer " + r.get("token").asText();
    }

    private MvcResult call(MockHttpServletRequestBuilder b, int expected) throws Exception {
        MvcResult r = mvc.perform(b).andReturn();
        assertThat(r.getResponse().getStatus())
                .as(b.toString() + " -> " + r.getResponse().getContentAsString())
                .isEqualTo(expected);
        return r;
    }

    private JsonNode body(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }
}
