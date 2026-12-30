package com.example.bank.web;

import com.example.bank.Account;
import com.example.bank.BankService;
import com.example.bank.Customer;
import com.example.bank.SavingsAccount;
import com.example.bank.jpa.entity.UserEntity;
import com.example.bank.jpa.mapper.BankMapper;
import com.example.bank.jpa.repository.UserJpaRepository;
import com.example.bank.security.CorsConfig;
import com.example.bank.security.JwtAuthFilter;
import com.example.bank.security.JwtService;
import com.example.bank.security.SecurityConfig;
import com.example.bank.service.JpaBankingService;
import com.example.bank.web.dto.AccountDto;
import com.example.bank.web.dto.PageResponse;
import com.example.bank.web.dto.TransactionDto;
import com.example.bank.web.dto.TransactionResult;
import com.example.bank.web.dto.TransferResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {
        AuthController.class,
        HealthController.class,
        AccountController.class,
        TransactionController.class,
        ReportController.class
})
@Import({SecurityConfig.class, JwtAuthFilter.class, JwtService.class, CorsConfig.class})
@TestPropertySource(properties = {
        "security.jwt.secret=test-only-secret-0123456789abcdef0123456789abcdef",
        "security.jwt.ttl-minutes=60"
})
class SecurityRbacMockMvcTest {

    @Autowired private MockMvc mvc;
    @Autowired private JwtService jwt;
    @Autowired private PasswordEncoder encoder;

    @MockBean private UserJpaRepository userRepo;
    @MockBean private BankService bankService;
    @MockBean private JpaBankingService jpaService;
    @MockBean private BankMapper mapper;

    private String adminToken;
    private String tellerToken;
    private String customerToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = jwt.issue("admin@bank.local", "ADMIN");
        tellerToken = jwt.issue("teller@bank.local", "TELLER");
        customerToken = jwt.issue("alice@mail.com", "CUSTOMER");

        Customer c = new Customer("C001", "Alice Johnson", "alice@mail.com");
        Account acc = new SavingsAccount(c, 5000.0);
        AccountDto dto = AccountDto.from(acc);
        TransactionDto tx = new TransactionDto(1L, acc.getAccountNumber(), "DEPOSIT", 100.0, 5100.0, "Deposit", "2026-12-29T10:00:00");

        when(jpaService.findAccountsPaged(any(), any(), any(), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));
        when(jpaService.getAccount(anyString())).thenReturn(acc);
        when(jpaService.openSavingsAccount(any(), anyDouble())).thenReturn(acc);
        when(jpaService.patchAccount(anyString(), any())).thenReturn(acc);
        when(jpaService.applyInterest(anyString())).thenReturn(acc);
        when(jpaService.deposit(anyString(), anyDouble())).thenReturn(new TransactionResult(dto, tx));
        when(jpaService.withdraw(anyString(), anyDouble())).thenReturn(new TransactionResult(dto, tx));
        when(jpaService.transfer(anyString(), anyString(), anyDouble(), any()))
                .thenReturn(new TransferResult(dto, dto, tx, tx));
        when(jpaService.getTotalBalanceByAccountType()).thenReturn(Map.of());
    }

    @Test
    void publicEndpointsAccessibleWithoutToken() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/api/v1/health")).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void unauthenticatedAndTamperedRequestsReturn401() throws Exception {
        mvc.perform(get("/api/v1/accounts")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/accounts")
                        .header("Authorization", "Bearer invalid.jwt.token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authRegisterAndLoginWorkAsExpected() throws Exception {
        when(userRepo.findByEmail("new@mail.com")).thenReturn(Optional.empty());
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"C999\",\"name\":\"New User\",\"email\":\"new@mail.com\",\"password\":\"password123\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.customer.role").value("CUSTOMER"));

        UserEntity existing = new UserEntity("C001", "Alice", "alice@mail.com");
        existing.setPasswordHash(encoder.encode("alice123"));
        existing.setRole("CUSTOMER");
        when(userRepo.findByEmail("alice@mail.com")).thenReturn(Optional.of(existing));

        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"id\":\"C002\",\"name\":\"Alice\",\"email\":\"alice@mail.com\",\"password\":\"password123\"}"))
                .andExpect(status().isConflict());

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@mail.com\",\"password\":\"alice123\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.customer.role").value("CUSTOMER"));

        mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@mail.com\",\"password\":\"WRONG\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void customerRbacMatrix() throws Exception {
        mvc.perform(get("/api/v1/accounts").header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/transactions/transfer")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fromAccount\":\"ACC1001\",\"toAccount\":\"ACC1002\",\"amount\":100}"))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customer\":{\"id\":\"C001\",\"name\":\"Alice\",\"email\":\"alice@mail.com\"},\"accountType\":\"SAVINGS\",\"initialDeposit\":1000}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/v1/accounts/ACC1001")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"overdraftLimit\":500}"))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/v1/accounts/ACC1001")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/accounts/ACC1001/interest")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/transactions/deposit")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"ACC1001\",\"amount\":100}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/transactions/withdraw")
                        .header("Authorization", "Bearer " + customerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"ACC1001\",\"amount\":100}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/reports/totals-by-type")
                        .header("Authorization", "Bearer " + customerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void tellerRbacMatrix() throws Exception {
        mvc.perform(post("/api/v1/accounts")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customer\":{\"id\":\"C001\",\"name\":\"Alice\",\"email\":\"alice@mail.com\"},\"accountType\":\"SAVINGS\",\"initialDeposit\":1000}"))
                .andExpect(status().isCreated());
        mvc.perform(patch("/api/v1/accounts/ACC1001")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"overdraftLimit\":500}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/accounts/ACC1001/interest")
                        .header("Authorization", "Bearer " + tellerToken))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/transactions/deposit")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"ACC1001\",\"amount\":100}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/transactions/withdraw")
                        .header("Authorization", "Bearer " + tellerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountNumber\":\"ACC1001\",\"amount\":100}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/reports/totals-by-type")
                        .header("Authorization", "Bearer " + tellerToken))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/v1/accounts/ACC1001")
                        .header("Authorization", "Bearer " + tellerToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanDeleteAccountsAndReadReports() throws Exception {
        mvc.perform(delete("/api/v1/accounts/ACC1001")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/reports/totals-by-type")
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk());
    }
}
