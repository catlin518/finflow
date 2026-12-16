package com.finflow.finflow.payment;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.finflow.finflow.exception.WalletNotFoundException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/* Verify the HTTP layer: JSON -> DTO -> Payment, required header, status codes. */
@WebMvcTest(PaymentController.class)
class PaymentControllerTest {

    @Autowired
    private MockMvc mockMvc;               // sends fake HTTP requests

    @MockitoBean
    private PaymentService paymentService; // fake service, no database needed

    private static final String VALID_BODY = """
            {"fromWalletId":1,"toWalletId":2,"amount":20.00}
            """;

    // 1. Valid request -> 201, and the controller builds the Payment correctly
    @Test
    void shouldReturn201WhenPaymentSucceeds() throws Exception {
        // Arrange: fake service returns an approved payment
        Payment approved = new Payment(1L, 2L, new BigDecimal("20.00"), "key-001");
        approved.approve();
        when(paymentService.createPayment(any(Payment.class))).thenReturn(approved);

        // Act + Assert: send POST /payments
        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "key-001")
                        .content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.idempotencyKey").value("key-001"));

        // Capture the Payment the controller passed to the service
        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentService).createPayment(captor.capture());
        Payment sent = captor.getValue();

        assertEquals(1L, sent.getFromWalletId());
        assertEquals(2L, sent.getToWalletId());
        assertEquals(0, new BigDecimal("20.00").compareTo(sent.getAmount()));
        assertEquals("key-001", sent.getIdempotencyKey());   // came from the header
    }

    // 2. Missing header -> 400, service never called
    @Test
    void shouldReturn400WhenIdempotencyKeyHeaderMissing() throws Exception {
        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest());

        verify(paymentService, never()).createPayment(any(Payment.class));
    }

    // 3. Wallet not found -> 404
    @Test
    void shouldReturn404WhenWalletNotFound() throws Exception {
        when(paymentService.createPayment(any(Payment.class)))
                .thenThrow(new WalletNotFoundException("Wallet not found with id: 1"));

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "key-003")
                        .content(VALID_BODY))
                .andExpect(status().isNotFound())
                .andExpect(content().string("Wallet not found with id: 1"));
    }

    // 4. Insufficient balance -> 400 with message
    @Test
    void shouldReturn400WhenInsufficientBalance() throws Exception {
        when(paymentService.createPayment(any(Payment.class)))
                .thenThrow(new IllegalArgumentException("Insufficient balance in the fromWallet."));

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "key-004")
                        .content(VALID_BODY))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("Insufficient balance in the fromWallet."));
    }

    // 5. Client tries to set status itself -> ignored, payment starts as PENDING
    @Test
    void shouldIgnoreClientSuppliedStatus() throws Exception {
        String maliciousBody = """
                {"fromWalletId":1,"toWalletId":2,"amount":20.00,"status":"APPROVED"}
                """;
        when(paymentService.createPayment(any(Payment.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/payments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .header("Idempotency-Key", "key-005")
                        .content(maliciousBody))
                .andExpect(status().isCreated());

        ArgumentCaptor<Payment> captor = ArgumentCaptor.forClass(Payment.class);
        verify(paymentService).createPayment(captor.capture());
        assertEquals(PaymentStatus.PENDING, captor.getValue().getStatus());
    }
}