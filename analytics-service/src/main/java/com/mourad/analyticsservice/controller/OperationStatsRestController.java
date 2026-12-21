package com.mourad.analyticsservice.controller;

import com.mourad.analyticsservice.service.OperationStatsService;
import com.mourad.analyticsservice.service.OperationStatsView;
import com.mourad.analyticsservice.streams.StatsUnavailableException;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

@RestController
@SecurityRequirement(name = "bearer")
public class OperationStatsRestController {
    private final OperationStatsService statsService;

    public OperationStatsRestController(OperationStatsService statsService) {
        this.statsService = statsService;
    }

    /**
     * The browser says when its hours or days start: it knows the time zone of the user,
     * which can differ from the one of this server.
     */
    @GetMapping("/operation-stats")
    public OperationStatsView stats(@RequestParam List<Instant> starts,
                                    @RequestParam(required = false) String accountId) {
        if (starts.isEmpty() || starts.size() > 100) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Between 1 and 100 starts are required");
        }
        return statsService.stats(starts, accountId);
    }

    @ExceptionHandler
    ProblemDetail unavailable(StatsUnavailableException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE, e.getMessage());
    }
}
