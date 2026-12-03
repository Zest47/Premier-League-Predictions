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
class PredictionWeekServiceTest {
 static Match match(long id,int week,OffsetDateTime date,String status) {
  Match m=new Match(); ReflectionTestUtils.setField(m,"id",id); ReflectionTestUtils.setField(m,"gameweek",week);
  ReflectionTestUtils.setField(m,"startDate",date); m.setStatus(status);
  Team a=new Team(); a.setName("A"); Team b=new Team(); b.setName("B");
  ReflectionTestUtils.setField(m,"homeTeam",a); ReflectionTestUtils.setField(m,"awayTeam",b); return m;
 }
 static WeekScores scores(WeekScore... s){return new WeekScores(List.of(s));}
 final MatchRepository matches=mock(MatchRepository.class);
 final PredictionRepository predictions=mock(PredictionRepository.class);
 final PredictionService service=new PredictionService(predictions,matches,new PredictionScoringService());
 final Match m=match(1,2,OffsetDateTime.now().plusDays(2),"SCHEDULED");
 @BeforeEach void setup(){when(matches.lockWeek(2)).thenReturn(List.of(m)); when(predictions.save(any())).thenAnswer(i->i.getArgument(0));}
 @Test void createsForAuthenticatedUser(){var r=service.saveWeek(7L,2,scores(new WeekScore(1L,2,1)));assertEquals(7L,r.getFirst().userId());assertEquals(2,r.getFirst().predictedHomeScore());}
 @Test void updatesExisting(){Prediction p=new Prediction();p.setUserId(7L);p.setMatch(m);p.setCreatedAt(OffsetDateTime.now().minusDays(1));when(predictions.findByUserIdAndMatchId(7L,1L)).thenReturn(Optional.of(p));service.saveWeek(7L,2,scores(new WeekScore(1L,3,2)));assertEquals(3,p.getPredictedHomeScore());verify(predictions).save(p);}
 @Test void deadlinePassed(){when(matches.lockWeek(2)).thenReturn(List.of(match(1,2,OffsetDateTime.now().plusMinutes(30),"SCHEDULED")));assertThrows(IllegalStateException.class,()->service.saveWeek(7L,2,scores(new WeekScore(1L,1,1))));verifyNoInteractions(predictions);}
 @Test void wrongWeek(){assertThrows(IllegalArgumentException.class,()->service.saveWeek(7L,2,scores(new WeekScore(9L,1,1))));}
 @Test void duplicate(){assertThrows(IllegalArgumentException.class,()->service.saveWeek(7L,2,scores(new WeekScore(1L,1,1),new WeekScore(1L,2,2))));}
 @Test void closedMatch(){m.setStatus("FINISHED");assertThrows(IllegalStateException.class,()->service.saveWeek(7L,2,scores(new WeekScore(1L,1,1))));}
}
