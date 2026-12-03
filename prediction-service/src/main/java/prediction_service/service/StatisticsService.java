package prediction_service.service;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import prediction_service.dto.StatisticsResponse;
import prediction_service.entity.*;
import prediction_service.repository.*;
@Service
public class StatisticsService {
 private final MatchRepository matches;
 private final PredictionRepository predictions;
 private final PredictionScoringService scoring;
 private final LeaderboardService leaderboard;
 public StatisticsService(MatchRepository matches, PredictionRepository predictions, PredictionScoringService scoring, LeaderboardService leaderboard) {
  this.matches=matches; this.predictions=predictions; this.scoring=scoring; this.leaderboard=leaderboard;
 }
 private static class Counts { int points,exact,correct,wrong,missed,pending,submitted,finished,matches; }
 private static class TeamCounts { String name; int points,evaluated,successful; TeamCounts(String name){this.name=name;} }
 @Transactional(readOnly=true, isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
 public StatisticsResponse get(Long userId) {
  var byMatch=new HashMap<Long,Prediction>();
  for(var p:predictions.findByUserId(userId)) byMatch.put(p.getMatch().getId(),p);
  var weeks=new TreeMap<Integer,Counts>();
  var teams=new HashMap<Long,TeamCounts>();
  var total=new Counts();
  for(var m:matches.findAll()) {
   var w=weeks.computeIfAbsent(m.getGameweek(),k->new Counts());
   w.matches++;
   var p=byMatch.get(m.getId());
   if(p!=null){w.submitted++;total.submitted++;}
   if(!"FINISHED".equals(m.getStatus()) || m.getHomeScore()==null || m.getAwayScore()==null){if(p!=null){w.pending++;total.pending++;}continue;}
   w.finished++;
   if(p==null){w.missed++;total.missed++;continue;}
   int points=scoring.calculatePoints(p.getPredictedHomeScore(),p.getPredictedAwayScore(),m.getHomeScore(),m.getAwayScore());
   w.points+=points;total.points+=points;
   if(points==3){w.exact++;total.exact++;}else if(points==1){w.correct++;total.correct++;}else{w.wrong++;total.wrong++;}
   for(var t:List.of(m.getHomeTeam(),m.getAwayTeam())){var c=teams.computeIfAbsent(t.getId(),k->new TeamCounts(t.getName()));c.points+=points;c.evaluated++;if(points>0)c.successful++;}
  }
  var rows=new ArrayList<StatisticsResponse.Week>(); int cumulative=0, evaluatedWeeks=0; Integer best=null,worst=null; int bestPoints=-1,worstPoints=Integer.MAX_VALUE; Counts previous=null;
  for(var e:weeks.entrySet()) {var w=e.getValue(); cumulative+=w.points;
   boolean complete=w.finished==w.matches && w.matches>0;
   if(complete){evaluatedWeeks++;if(w.points>bestPoints){best=e.getKey();bestPoints=w.points;}if(w.points<worstPoints){worst=e.getKey();worstPoints=w.points;}}
   Integer change=complete && previous!=null && previous.finished==previous.matches ? w.points-previous.points:null;
   rows.add(new StatisticsResponse.Week(e.getKey(),w.points,cumulative,w.exact,w.correct,w.wrong,w.missed,w.pending,w.submitted,w.finished,w.matches,change));previous=w;
  }
  double completedPoints=weeks.values().stream().filter(w->w.finished==w.matches && w.matches>0).mapToInt(w->w.points).sum();
  var teamRows=teams.entrySet().stream().map(e->new StatisticsResponse.Team(e.getKey(),e.getValue().name,e.getValue().points,e.getValue().evaluated,e.getValue().successful)).sorted(Comparator.comparingInt(StatisticsResponse.Team::points).reversed().thenComparing(StatisticsResponse.Team::name).thenComparing(StatisticsResponse.Team::id)).toList();
  Integer rank=leaderboard.getLeaderboard().stream().filter(r->r.userId().equals(userId)).map(r->r.rank()).findFirst().orElse(null);
  return new StatisticsResponse(rank,new StatisticsResponse.Summary(total.points,total.exact,total.correct,total.wrong,total.missed,total.pending,total.submitted,evaluatedWeeks,evaluatedWeeks==0?null:completedPoints/evaluatedWeeks,best,worst),rows,teamRows);
 }
}
