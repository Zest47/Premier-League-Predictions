package prediction_service.dto;
import java.util.List;
public record StatisticsResponse(Integer rank, Summary summary, List<Week> weeks, List<Team> teams) {
 public record Summary(int points,int exact,int correct,int wrong,int missed,int pending,int submitted,int evaluatedWeeks,Double average,Integer bestWeek,Integer worstWeek) {}
 public record Week(int gameweek,int points,int cumulative,int exact,int correct,int wrong,int missed,int pending,int submitted,int finished,int matches,Integer change) {}
 public record Team(Long id,String name,int points,int evaluated,int successful) {}
}
