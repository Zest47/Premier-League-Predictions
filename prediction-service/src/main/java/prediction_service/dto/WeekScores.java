package prediction_service.dto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
public record WeekScores(@NotNull @Size(min=1,max=10) List<@NotNull @Valid WeekScore> scores) {}
