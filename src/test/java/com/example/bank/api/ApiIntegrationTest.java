package com.example.bank.api;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger(1);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper json;

    // ───────────────────────────── helpers ─────────────────────────────

    private static String uniqueSuffix() {
        return System.nanoTime() + "-" + SEQ.getAndIncrement();
    }

    private String login(String email, String pw) throws Exception {
        var res = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + pw + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private String admin() throws Exception {
        return login("admin@bank.local", "admin123");
    }

    private String teller() throws Exception {
        return login("teller@bank.local", "teller123");
    }

    private String customer() throws Exception {
        return login("alice@mail.com", "alice123");
    }

    private String newSavings(String customerId, String email, double initial) throws Exception {
        var body = """
                {"customer":{"id":"%s","name":"Test User","email":"%s"},
                 "accountType":"SAVINGS","initialDeposit":%s}
                """.formatted(customerId, email, initial);
        var res = mvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + teller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("accountNumber").asText();
    }

    // ───────────────────────────── health ──────────────────────────────

    @Test
    void healthEndpointIsPublic() throws Exception {
        mvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    // ───────────────────────────── auth ────────────────────────────────

    @Test
    void loginWithValidSeededUser_returnsJwtAndCustomer() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@bank.local\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.customer.role").value("ADMIN"))
                .andExpect(jsonPath("$.customer.email").value("admin@bank.local"));
    }

    @Test
    void loginWithWrongPassword_returns401() throws Exception {
        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@bank.local\",\"password\":\"WRONG\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void registerNewCustomer_returns201AndCustomerRole() throws Exception {
        String s = uniqueSuffix();
        var body = """
                {"id":"REG-%s","name":"New User","email":"newuser-%s@test.local","password":"password123"}
                """.formatted(s, s);
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.customer.role").value("CUSTOMER"));
    }

    // ───────────────────────────── auth required ───────────────────────

    @Test
    void accountsEndpointRequiresAuth() throws Exception {
        mvc.perform(get("/api/v1/accounts"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void accountsEndpointWithBadToken_returns401() throws Exception {
        mvc.perform(get("/api/v1/accounts")
                        .header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    // ───────────────────────────── RBAC ────────────────────────────────

    @Test
    void customerCanReadAccounts() throws Exception {
        mvc.perform(get("/api/v1/accounts")
                        .header("Authorization", "Bearer " + customer()))
                .andExpect(status().isOk());
    }

    @Test
    void customerCannotDeposit() throws Exception {
        String s = uniqueSuffix();
        var acc = newSavings("RBAC-" + s, "rbac-" + s + "@test.local", 5000);
        mvc.perform(post("/api/v1/transactions/deposit")
                        .header("Authorization", "Bearer " + customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"" + acc + "\",\"amount\":100}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotDeleteAccount() throws Exception {
        String s = uniqueSuffix();
        var acc = newSavings("DEL-" + s, "del-" + s + "@test.local", 5000);
        mvc.perform(delete("/api/v1/accounts/" + acc)
                        .header("Authorization", "Bearer " + customer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCannotViewReports() throws Exception {
        mvc.perform(get("/api/v1/reports/totals-by-type")
                        .header("Authorization", "Bearer " + customer()))
                .andExpect(status().isForbidden());
    }

    @Test
    void tellerCanDepositAndViewReports() throws Exception {
        String s = uniqueSuffix();
        var acc = newSavings("TEL-" + s, "tel-" + s + "@test.local", 5000);
        mvc.perform(post("/api/v1/transactions/deposit")
                        .header("Authorization", "Bearer " + teller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"" + acc + "\",\"amount\":100}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/reports/totals-by-type")
                        .header("Authorization", "Bearer " + teller()))
                .andExpect(status().isOk());
    }

    @Test
    void tellerCannotDeleteAccount() throws Exception {
        String s = uniqueSuffix();
        var acc = newSavings("TDEL-" + s, "tdel-" + s + "@test.local", 5000);
        mvc.perform(delete("/api/v1/accounts/" + acc)
                        .header("Authorization", "Bearer " + teller()))
                .andExpect(status().isForbidden());
    }

    // ───────────────────────────── CRUD lifecycle ──────────────────────

    @Test
    void fullAccountLifecycle() throws Exception {
        String s = uniqueSuffix();
        var acc = newSavings("LIFE-" + s, "life-" + s + "@test.local", 5000);

        // read one
        mvc.perform(get("/api/v1/accounts/" + acc)
                        .header("Authorization", "Bearer " + admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNumber").value(acc))
                .andExpect(jsonPath("$.balance").value(5000.0));

        // list paged
        mvc.perform(get("/api/v1/accounts?page=0&size=5")
                        .header("Authorization", "Bearer " + admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        // deposit
        mvc.perform(post("/api/v1/transactions/deposit")
                        .header("Authorization", "Bearer " + teller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"" + acc + "\",\"amount\":500}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.balance").value(5500.0));

        // statement paged
        mvc.perform(get("/api/v1/accounts/" + acc + "/transactions?page=0&size=10")
                        .header("Authorization", "Bearer " + customer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());

        // DELETE with non-zero balance → 400
        mvc.perform(delete("/api/v1/accounts/" + acc)
                        .header("Authorization", "Bearer " + admin()))
                .andExpect(status().isBadRequest());
    }

    // ───────────────────────────── edge cases ──────────────────────────

    @Test
    void depositNegativeAmount_returns400() throws Exception {
        String s = uniqueSuffix();
        var acc = newSavings("NEG-" + s, "neg-" + s + "@test.local", 5000);
        mvc.perform(post("/api/v1/transactions/deposit")
                        .header("Authorization", "Bearer " + teller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"" + acc + "\",\"amount\":-5}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void savingsWithdrawBelowMin_returns422() throws Exception {
        String s = uniqueSuffix();
        var acc = newSavings("MIN-" + s, "min-" + s + "@test.local", 5000);
        mvc.perform(post("/api/v1/transactions/withdraw")
                        .header("Authorization", "Bearer " + teller())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"" + acc + "\",\"amount\":4500}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_FUNDS"));
    }

    @Test
    void transferToSameAccount_returns400() throws Exception {
        String s = uniqueSuffix();
        var acc = newSavings("SAME-" + s, "same-" + s + "@test.local", 5000);
        mvc.perform(post("/api/v1/transactions/transfer")
                        .header("Authorization", "Bearer " + customer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccount\":\"" + acc + "\",\"toAccount\":\"" + acc + "\",\"amount\":100}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void transferWithIdempotencyKey_returnsSameResponseOnRetry() throws Exception {
        String s1 = uniqueSuffix();
        String s2 = uniqueSuffix();
        var from = newSavings("IDEM-" + s1, "idem-" + s1 + "@test.local", 5000);
        var to = newSavings("IDEM-" + s2, "idem-" + s2 + "@test.local", 3000);
        var key = "idem-test-" + s1;
        var body = "{\"fromAccount\":\"" + from + "\",\"toAccount\":\"" + to + "\",\"amount\":200}";

        // first call — succeeds
        var r1 = mvc.perform(post("/api/v1/transactions/transfer")
                        .header("Authorization", "Bearer " + customer())
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        // retry — same response
        var r2 = mvc.perform(post("/api/v1/transactions/transfer")
                        .header("Authorization", "Bearer " + customer())
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();

        assertEquals(r1.getResponse().getContentAsString(), r2.getResponse().getContentAsString());

        // only one debit happened
        mvc.perform(get("/api/v1/accounts/" + from)
                        .header("Authorization", "Bearer " + admin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(4800.0));
    }

    @Test
    void getMissingAccount_returns404() throws Exception {
        mvc.perform(get("/api/v1/accounts/DOES-NOT-EXIST")
                        .header("Authorization", "Bearer " + admin()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_FOUND"));
    }
}
