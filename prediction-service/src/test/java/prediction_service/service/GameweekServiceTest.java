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
class GameweekServiceTest {
 final MatchRepository repo=mock(MatchRepository.class); final MatchService service=new MatchService(repo);
 @Test void emptyCalendar(){when(repo.findAll()).thenReturn(List.of());assertNull(service.gameweeks().get("currentGameweek"));}
 @Test void upcomingWeek(){var now=OffsetDateTime.now();when(repo.findAll()).thenReturn(List.of(PredictionWeekServiceTest.match(1,1,now.minusDays(2),"FINISHED"),PredictionWeekServiceTest.match(2,2,now.plusDays(2),"SCHEDULED")));assertEquals(2,service.gameweeks().get("currentGameweek"));}
 @Test void endOfSeason(){when(repo.findAll()).thenReturn(List.of(PredictionWeekServiceTest.match(1,38,OffsetDateTime.now().minusDays(2),"FINISHED")));assertEquals(38,service.gameweeks().get("currentGameweek"));}
 @Test void deadlineUsesEarliestMatch(){var start=OffsetDateTime.now().plusMinutes(30);when(repo.findAll()).thenReturn(List.of(PredictionWeekServiceTest.match(1,2,start.plusDays(1),"SCHEDULED"),PredictionWeekServiceTest.match(2,2,start,"SCHEDULED")));var week=(Map<?,?>)((List<?>)service.gameweeks().get("weeks")).getFirst();assertEquals(start.minusHours(1),week.get("deadline"));assertEquals(true,week.get("locked"));}
}
