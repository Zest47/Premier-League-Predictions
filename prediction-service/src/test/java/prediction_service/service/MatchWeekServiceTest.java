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
class MatchWeekServiceTest {
 final MatchRepository repo=mock(MatchRepository.class); final MatchService service=new MatchService(repo);
 final Match m=PredictionWeekServiceTest.match(1,2,OffsetDateTime.now().minusDays(1),"FINISHED");
 @BeforeEach void setup(){when(repo.lockWeek(2)).thenReturn(List.of(m));when(repo.save(any())).thenAnswer(i->i.getArgument(0));}
 @Test void correctsResult(){var r=service.saveWeek(2,PredictionWeekServiceTest.scores(new WeekScore(1L,2,1)));assertEquals(2,r.getFirst().homeScore());assertEquals("FINISHED",r.getFirst().status());}
 @Test void rejectsFuture(){when(repo.lockWeek(2)).thenReturn(List.of(PredictionWeekServiceTest.match(1,2,OffsetDateTime.now().plusDays(1),"SCHEDULED")));assertThrows(IllegalStateException.class,()->service.saveWeek(2,PredictionWeekServiceTest.scores(new WeekScore(1L,1,1))));verify(repo,never()).save(any());}
 @Test void rejectsWrongWeek(){assertThrows(IllegalArgumentException.class,()->service.saveWeek(2,PredictionWeekServiceTest.scores(new WeekScore(9L,1,1))));}
 @Test void rejectsFutureLegacy(){var future=PredictionWeekServiceTest.match(1,2,OffsetDateTime.now().plusDays(1),"SCHEDULED");when(repo.findById(1L)).thenReturn(Optional.of(future));when(repo.lockWeek(2)).thenReturn(List.of(future));ReflectionTestUtils.setField(service,"entityManager",mock(jakarta.persistence.EntityManager.class));assertThrows(IllegalStateException.class,()->service.updateMatchResult(1L,new UpdateMatchResultRequest(1,1)));verify(repo,never()).save(any());}
}
