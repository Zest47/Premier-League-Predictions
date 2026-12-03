package prediction_service.service;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import prediction_service.entity.*;
import prediction_service.repository.*;
import java.time.OffsetDateTime;
import java.util.List;
class StatisticsServiceTest {
 final MatchRepository matches=mock(MatchRepository.class);
 final PredictionRepository predictions=mock(PredictionRepository.class);
 final LeaderboardService leaderboard=mock(LeaderboardService.class);
 final StatisticsService service=new StatisticsService(matches,predictions,new PredictionScoringService(),leaderboard);
 @Test void empty(){var r=service.get(7L);assertEquals(0,r.summary().points());assertNull(r.rank());assertNull(r.summary().average());assertTrue(r.weeks().isEmpty());}
 @Test void countsOnlyFinalResults(){var a=PredictionWeekServiceTest.match(1,1,OffsetDateTime.now().minusDays(1),"FINISHED");a.setHomeScore(2);a.setAwayScore(1);var b=PredictionWeekServiceTest.match(2,1,OffsetDateTime.now().minusDays(1),"FINISHED");b.setHomeScore(0);b.setAwayScore(0);var c=PredictionWeekServiceTest.match(3,2,OffsetDateTime.now().plusDays(1),"SCHEDULED");var p=new Prediction();p.setMatch(a);p.setPredictedHomeScore(2);p.setPredictedAwayScore(1);var q=new Prediction();q.setMatch(c);q.setPredictedHomeScore(1);q.setPredictedAwayScore(1);for(var m:List.of(a,b,c)){org.springframework.test.util.ReflectionTestUtils.setField(m.getHomeTeam(),"id",1L);org.springframework.test.util.ReflectionTestUtils.setField(m.getAwayTeam(),"id",2L);}when(matches.findAll()).thenReturn(List.of(a,b,c));when(predictions.findByUserId(7L)).thenReturn(List.of(p,q));var r=service.get(7L);assertEquals(3,r.summary().points());assertEquals(1,r.summary().exact());assertEquals(1,r.summary().missed());assertEquals(1,r.summary().pending());assertEquals(0,r.summary().wrong());assertEquals(3.0,r.summary().average());assertEquals(1,r.summary().bestWeek());verify(predictions).findByUserId(7L);}
}
