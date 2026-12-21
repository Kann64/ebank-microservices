package com.mourad.analyticsservice.streams;

public class StatsUnavailableException extends RuntimeException {
    public StatsUnavailableException(Throwable cause) {
        super("The statistics are not ready yet", cause);
    }
}
