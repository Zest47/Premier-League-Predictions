package prediction_service.service;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import org.springframework.test.util.ReflectionTestUtils;
import prediction_service.dto.*;
import prediction_service.entity.*;
import prediction_service.repository.*;
import java.time.*;
import java.util.*;
class WeekScoresValidationTest {
 @Test void validatesNestedScores() {
  try(var factory=jakarta.validation.Validation.buildDefaultValidatorFactory()) {
   var v=factory.getValidator();
   assertTrue(v.validate(new WeekScores(List.of(new WeekScore(1L,0,30)))).isEmpty());
   for(var s:List.of(new WeekScore(0L,1,1),new WeekScore(1L,-1,1),new WeekScore(1L,1,31),new WeekScore(1L,null,1)))
    assertFalse(v.validate(new WeekScores(List.of(s))).isEmpty());
   assertFalse(v.validate(new WeekScores(List.of())).isEmpty());
   assertFalse(v.validate(new WeekScores(null)).isEmpty());
   assertFalse(v.validate(new WeekScores(Collections.nCopies(11,new WeekScore(1L,1,1)))).isEmpty());
   assertFalse(v.validate(new CreatePredictionRequest(1L,31,0)).isEmpty());
   assertFalse(v.validate(new UpdatePredictionRequest(0,31)).isEmpty());
   assertFalse(v.validate(new UpdateMatchResultRequest(31,0)).isEmpty());
  }
 }
}
