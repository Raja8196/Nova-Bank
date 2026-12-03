package com.novabank.api;

import java.math.BigDecimal;
import java.security.Principal;
import java.util.Map;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.http.HttpStatus;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import com.novabank.repository.BankRepository;
import com.novabank.service.BankService;

@RestController
@RequestMapping("/api")
public class BankController {
    private final BankService service;
    private final BankRepository repository;

    public BankController(BankService service, BankRepository repository) {
        this.service = service;
        this.repository = repository;
    }

    public record Registration(@NotBlank @Size(max = 80) String displayName,
                               @NotBlank @Email @Size(max = 254) String email,
                               @NotBlank @Size(min = 12, max = 128) String password) {}
    public record Profile(@NotBlank @Size(max = 80) String displayName) {}
    public record TransferRequest(@NotBlank @Pattern(regexp = "[0-9]{12}") String recipientAccount,
                                  @NotNull @DecimalMin("0.01") @Digits(integer = 13, fraction = 2) BigDecimal amount,
                                  @NotNull UUID requestId) {}

    @GetMapping("/health")
    public Map<String, String> health() {
        repository.healthCheck();
        return Map.of("status", "up");
    }

    @GetMapping("/csrf")
    public Map<String, String> csrf(CsrfToken token) {
        return Map.of("header", token.getHeaderName(), "token", token.getToken());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public void register(@Valid @RequestBody Registration request) {
        service.register(request.displayName(), request.email(), request.password());
    }

    @GetMapping("/account")
    public BankService.AccountView account(Principal principal) {
        return service.account(principal.getName());
    }

    @PatchMapping("/account")
    public BankService.AccountView rename(Principal principal, @Valid @RequestBody Profile request) {
        return service.rename(principal.getName(), request.displayName());
    }

    @PostMapping("/transfers")
    public BankService.Receipt transfer(Principal principal, @Valid @RequestBody TransferRequest request) {
        return service.transfer(principal.getName(), request.recipientAccount(), request.amount(), request.requestId());
    }

    @GetMapping("/transfers")
    public BankService.HistoryPage history(Principal principal, @RequestParam(required = false) Long beforeId) {
        if (beforeId != null && beforeId <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid history cursor.");
        }
        return service.history(principal.getName(), beforeId == null ? Long.MAX_VALUE : beforeId);
    }
}
