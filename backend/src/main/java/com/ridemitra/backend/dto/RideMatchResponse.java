package com.ridemitra.backend.dto;

import java.util.List;

/**
 * Top-level passenger ride matching response separating primary matches from fallback alternatives.
 */
public record RideMatchResponse(
        int exactMatchCount,
        int alternativeCount,
        List<RideMatchItemResponse> matches,
        List<RideMatchItemResponse> alternatives,
        String summaryMessage,
        List<String> noMatchReasons
) {
    public RideMatchResponse(
            int exactMatchCount,
            int alternativeCount,
            List<RideMatchItemResponse> matches,
            List<RideMatchItemResponse> alternatives,
            String summaryMessage
    ) {
        this(exactMatchCount, alternativeCount, matches, alternatives, summaryMessage, List.of());
    }
}
