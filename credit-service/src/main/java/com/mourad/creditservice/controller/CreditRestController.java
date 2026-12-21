package com.mourad.creditservice.controller;

import com.mourad.creditservice.dto.CreditApplication;
import com.mourad.creditservice.dto.CreditRequestView;
import com.mourad.creditservice.dto.CreditStats;
import com.mourad.creditservice.dto.DecisionCommand;
import com.mourad.creditservice.entity.Channel;
import com.mourad.creditservice.entity.CreditStatus;
import com.mourad.creditservice.service.CreditService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/credits")
@SecurityRequirement(name = "bearer")
public class CreditRestController {
    private final CreditService creditService;

    public CreditRestController(CreditService creditService) {
        this.creditService = creditService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('CLIENT')")
    public CreditRequestView submit(@RequestBody CreditApplication application, @AuthenticationPrincipal Jwt jwt) {
        return creditService.submit(jwt.getSubject(), jwt.getClaimAsString("preferred_username"),
                Channel.ANGULAR, application);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('CLIENT')")
    public List<CreditRequestView> findMine(@AuthenticationPrincipal Jwt jwt) {
        return creditService.findByCustomer(jwt.getSubject());
    }

    @GetMapping
    @PreAuthorize("hasRole('CONSEILLER')")
    public List<CreditRequestView> findAll(@RequestParam(required = false) CreditStatus status) {
        return creditService.findAll(status);
    }

    @GetMapping("/{reference}")
    @PreAuthorize("hasRole('CONSEILLER') or (hasRole('CLIENT') and @creditService.isOwner(#reference, authentication.name))")
    public CreditRequestView findByReference(@PathVariable String reference) {
        return creditService.findByReference(reference);
    }

    @PostMapping("/{reference}/decision")
    @PreAuthorize("hasRole('CONSEILLER')")
    public CreditRequestView decide(@PathVariable String reference, @RequestBody DecisionCommand command,
                                    @AuthenticationPrincipal Jwt jwt) {
        return creditService.decide(reference, jwt.getSubject(), command);
    }

    /** Dates are ISO days, both included, and filter on the submission date. */
    @GetMapping("/stats")
    @PreAuthorize("hasRole('CONSEILLER')")
    public CreditStats stats(@RequestParam(required = false) LocalDate from,
                             @RequestParam(required = false) LocalDate to) {
        return creditService.stats(from, to);
    }
}
