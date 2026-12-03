package prediction_service.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Max;

public record CreatePredictionRequest(

        @NotNull
        Long matchId,

        @NotNull
        @Min(0)
        @Max(30)
        Integer homeScore,

        @NotNull
        @Min(0)
        @Max(30)
        Integer awayScore

) {}