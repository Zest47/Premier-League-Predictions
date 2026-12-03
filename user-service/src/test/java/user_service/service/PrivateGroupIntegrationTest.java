package user_service.service;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.mock.web.*;
import org.springframework.test.util.ReflectionTestUtils;
import user_service.ratelimit.RateLimitFilter;
import java.util.*;
import java.util.concurrent.*;

@SpringBootTest(properties={"spring.datasource.url=jdbc:postgresql://127.0.0.1:5432/plp_bloc_d_test","spring.datasource.username=plp_user","spring.datasource.password=${PLP_TEST_DB_PASSWORD}","spring.flyway.enabled=false","spring.jpa.hibernate.ddl-auto=validate"})
@org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="PLP_RUN_BLOCK_D",matches="true")
class PrivateGroupIntegrationTest {
 @Autowired JdbcTemplate db;
 @Autowired PrivateGroupService groups;
 List<Long> users=new ArrayList<>(); List<Long> teams=new ArrayList<>(); List<Long> matches=new ArrayList<>();
 @BeforeEach void guard(){assertEquals("plp_bloc_d_test",db.queryForObject("select current_database()",String.class));assertEquals(0,count("select count(*) from flyway_schema_history"));}
 long count(String sql,Object... args){return db.queryForObject(sql,Long.class,args);}
 long user(){return user("USER");}
 long user(String role){String s=UUID.randomUUID().toString();long id=db.queryForObject("insert into users(username,email,password_hash,role) values (?,?,?,?) returning id",Long.class,"D-"+s,s+"@example.invalid","test-only",role);users.add(id);return id;}
 long create(long u){return groups.create(u,"Test group");}
 String code(long g){return db.queryForObject("select invitation_code from groups where id=?",String.class,g);}
 void status(int n,Runnable r){assertEquals(n,assertThrows(ResponseStatusException.class,r::run).getStatusCode().value());}
 @AfterEach void cleanup(){guard();for(long u:users)db.update("delete from groups where owner_id=?",u);for(long u:users)db.update("delete from users where id=?",u);for(long m:matches)db.update("delete from matches where id=?",m);for(long t:teams)db.update("delete from teams where id=?",t);}
 @Test void ownerQuota(){long u=user();for(int i=0;i<3;i++)create(u);status(409,()->create(u));assertEquals(3,count("select count(*) from groups where owner_id=?",u));}
 @Test void joinedQuota(){long u=user();create(u);for(int i=0;i<10;i++)groups.join(u,code(create(user())));long extra=create(user());status(409,()->groups.join(u,code(extra)));assertEquals(10,count("select count(*) from group_members where user_id=? and role<>'OWNER'",u));}
 @Test void capacity(){long g=create(user());String c=code(g);for(int i=0;i<49;i++)groups.join(user(),c);long extra=user();status(409,()->groups.join(extra,c));assertEquals(50,count("select count(*) from group_members where group_id=?",g));}
 @Test void duplicateAndOwnJoin(){long u=user(),g=create(u),v=user();assertEquals(g,groups.join(u,code(g)));groups.join(v,code(g));assertEquals(g,groups.join(v,code(g)));assertEquals(2,count("select count(*) from group_members where group_id=?",g));}
 @Test void rotation(){long u=user(),g=create(u),v=user();String old=code(g);groups.regenerate(g,u);assertNotEquals(old,code(g));status(404,()->groups.join(v,old));assertEquals(g,groups.join(v,code(g)));}
 @Test void permissions(){long u=user(),g=create(u),m=user(),v=user(),a=user("ADMIN");groups.join(m,code(g));groups.join(v,code(g));groups.moderator(g,u,m);status(404,()->groups.detail(g,a));status(404,()->groups.delete(g,a));status(403,()->groups.rename(g,m,"New name"));status(403,()->groups.regenerate(g,m));status(403,()->groups.delete(g,m));status(403,()->groups.moderator(g,m,v));status(403,()->groups.kick(g,m,u));status(403,()->groups.kick(g,v,m));status(403,()->groups.leave(g,u));groups.kick(g,m,v);status(404,()->groups.detail(g,v));groups.leave(g,m);status(404,()->groups.detail(g,m));}
 @Test void moderatorReplacement(){long u=user(),g=create(u),a=user(),b=user();groups.join(a,code(g));groups.join(b,code(g));groups.moderator(g,u,a);groups.moderator(g,u,b);assertEquals("MEMBER",db.queryForObject("select role from group_members where group_id=? and user_id=?",String.class,g,a));assertEquals(1,count("select count(*) from group_members where group_id=? and role='MODERATOR'",g));groups.moderator(g,u,null);assertEquals(0,count("select count(*) from group_members where group_id=? and role='MODERATOR'",g));}
 int attempt(Runnable r){try{r.run();return 200;}catch(ResponseStatusException e){return e.getStatusCode().value();}}
 List<Integer> race(Runnable a,Runnable b)throws Exception{var pool=Executors.newFixedThreadPool(2);var gate=new CountDownLatch(1);try{var x=pool.submit(()->{gate.await();return attempt(a);});var y=pool.submit(()->{gate.await();return attempt(b);});gate.countDown();return List.of(x.get(30,TimeUnit.SECONDS),y.get(30,TimeUnit.SECONDS));}finally{pool.shutdownNow();assertTrue(pool.awaitTermination(30,TimeUnit.SECONDS));}}
 @Test void concurrentCreate()throws Exception{long u=user();create(u);create(u);assertEquals(Set.of(200,409),new HashSet<>(race(()->create(u),()->create(u))));assertEquals(3,count("select count(*) from groups where owner_id=?",u));}
 @Test void concurrentDuplicate()throws Exception{long g=create(user()),u=user();String c=code(g);assertEquals(List.of(200,200),race(()->groups.join(u,c),()->groups.join(u,c)));assertEquals(2,count("select count(*) from group_members where group_id=?",g));}
 @Test void concurrentCapacity()throws Exception{long g=create(user());String c=code(g);for(int i=0;i<48;i++)groups.join(user(),c);long a=user(),b=user();assertEquals(Set.of(200,409),new HashSet<>(race(()->groups.join(a,c),()->groups.join(b,c))));assertEquals(50,count("select count(*) from group_members where group_id=?",g));}
 @Test void concurrentModerator()throws Exception{long u=user(),g=create(u),a=user(),b=user();groups.join(a,code(g));groups.join(b,code(g));assertEquals(List.of(200,200),race(()->groups.moderator(g,u,a),()->groups.moderator(g,u,b)));assertEquals(1,count("select count(*) from group_members where group_id=? and role='MODERATOR'",g));}
 @Test void concurrentJoinedQuota()throws Exception{long u=user();for(int i=0;i<9;i++)groups.join(u,code(create(user())));String a=code(create(user())),b=code(create(user()));assertEquals(Set.of(200,409),new HashSet<>(race(()->groups.join(u,a),()->groups.join(u,b))));assertEquals(10,count("select count(*) from group_members where user_id=? and role<>'OWNER'",u));}
 @Test void deletionPreservesPrediction(){long u=user(),g=create(u);for(int i=0;i<2;i++)teams.add(db.queryForObject("insert into teams(name) values (?) returning id",Long.class,"D-"+UUID.randomUUID()));long m=db.queryForObject("insert into matches(gameweek,home_team_id,away_team_id,start_date) values (1,?,?,now()) returning id",Long.class,teams.get(0),teams.get(1));matches.add(m);db.update("insert into predictions(user_id,match_id,predicted_home_score,predicted_away_score) values (?,?,2,1)",u,m);groups.delete(g,u);assertEquals(1,count("select count(*) from predictions where user_id=?",u));assertEquals(0,count("select count(*) from group_members where group_id=?",g));status(404,()->groups.detail(g,u));}
 @Test void rateLimit()throws Exception{var filter=new RateLimitFilter();ReflectionTestUtils.setField(filter,"enabled",true);ReflectionTestUtils.setField(filter,"proxyRequired",false);ReflectionTestUtils.setField(filter,"proxySecret","");for(int i=0;i<11;i++){var req=new MockHttpServletRequest("POST","/api/groups/join");req.setServletPath("/api/groups/join");req.setRemoteAddr("127.0.0.1");var res=new MockHttpServletResponse();filter.doFilter(req,res,new MockFilterChain());assertEquals(i<10?200:429,res.getStatus());if(i==10)assertNotNull(res.getHeader("Retry-After"));}}
}
