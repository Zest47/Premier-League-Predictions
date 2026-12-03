package prediction_service.dto;
import jakarta.validation.constraints.*;
public record WeekScore(@NotNull @Positive Long matchId, @NotNull @Min(0) @Max(30) Integer homeScore, @NotNull @Min(0) @Max(30) Integer awayScore) {}
