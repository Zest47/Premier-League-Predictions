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

@org.springframework.boot.test.context.SpringBootTest(properties={"spring.datasource.url=jdbc:postgresql://127.0.0.1:5432/plp_bloc_b_test","spring.datasource.username=plp_user","spring.datasource.password=${PLP_TEST_DB_PASSWORD}","spring.flyway.enabled=false","spring.jpa.hibernate.ddl-auto=validate","jwt.secret=bloc-b-test-only-key-012345678901234567890123456789"})
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="PLP_RUN_BLOCK_B_INTEGRATION",matches="true")
class WeekTransactionIntegrationTest {
 @org.springframework.beans.factory.annotation.Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
 @org.springframework.beans.factory.annotation.Autowired PredictionService predictions;
 @org.springframework.beans.factory.annotation.Autowired MatchService matches;
 long user,a,b,past;
 @BeforeEach void fixture(){
  assertEquals("plp_bloc_b_test",jdbc.queryForObject("select current_database()",String.class));
  assertEquals(0,jdbc.queryForObject("select count(*) from flyway_schema_history",Integer.class));
  String suffix=UUID.randomUUID().toString();
  user=jdbc.queryForObject("insert into users(username,email,password_hash) values (?,?,?) returning id",Long.class,"test-"+suffix,suffix+"@example.invalid","not-a-password");
  long t1=jdbc.queryForObject("insert into teams(name) values (?) returning id",Long.class,"A-"+suffix),t2=jdbc.queryForObject("insert into teams(name) values (?) returning id",Long.class,"B-"+suffix);
  a=insert(37,t1,t2,OffsetDateTime.now().plusDays(2));b=insert(37,t2,t1,OffsetDateTime.now().plusDays(2));past=insert(36,t1,t2,OffsetDateTime.now().minusDays(2));
 }
 long insert(int week,long h,long a,OffsetDateTime date){return jdbc.queryForObject("insert into matches(gameweek,home_team_id,away_team_id,start_date,status) values (?,?,?,?,'SCHEDULED') returning id",Long.class,week,h,a,date);}
 @AfterEach void cleanup(){if(user==0)return;assertEquals("plp_bloc_b_test",jdbc.queryForObject("select current_database()",String.class));jdbc.update("delete from predictions where user_id=?",user);jdbc.update("delete from matches where id in (?,?,?)",a,b,past);jdbc.update("delete from users where id=?",user);}
 @Test void predictionRollback(){assertThrows(IllegalArgumentException.class,()->predictions.saveWeek(user,37,PredictionWeekServiceTest.scores(new WeekScore(a,2,1),new WeekScore(past,1,1))));assertEquals(0,jdbc.queryForObject("select count(*) from predictions where user_id=?",Integer.class,user));}
 @Test void resultRollback(){assertThrows(IllegalArgumentException.class,()->matches.saveWeek(36,PredictionWeekServiceTest.scores(new WeekScore(past,2,1),new WeekScore(a,1,1))));assertEquals("SCHEDULED",jdbc.queryForObject("select status from matches where id=?",String.class,past));}
 @Test void concurrentUpserts() throws Exception {var pool=java.util.concurrent.Executors.newFixedThreadPool(2);var gate=new java.util.concurrent.CountDownLatch(1);try{var f=pool.submit(()->{gate.await();return predictions.saveWeek(user,37,PredictionWeekServiceTest.scores(new WeekScore(a,1,1),new WeekScore(b,1,1)));});var g=pool.submit(()->{gate.await();return predictions.saveWeek(user,37,PredictionWeekServiceTest.scores(new WeekScore(b,2,2),new WeekScore(a,2,2)));});gate.countDown();f.get(20,java.util.concurrent.TimeUnit.SECONDS);g.get(20,java.util.concurrent.TimeUnit.SECONDS);assertEquals(2,jdbc.queryForObject("select count(*) from predictions where user_id=?",Integer.class,user));assertEquals(1,jdbc.queryForObject("select count(distinct predicted_home_score) from predictions where user_id=?",Integer.class,user));}finally{pool.shutdownNow();}}
}
