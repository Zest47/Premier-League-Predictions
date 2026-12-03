package user_service.service;
import java.util.*;
import java.security.SecureRandom;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
@Service
public class PrivateGroupService {
 private final JdbcTemplate db;
 private final SecureRandom random=new SecureRandom();
 @Value("${plp.groups.created-limit:3}") private int createdLimit;
 @Value("${plp.groups.joined-limit:10}") private int joinedLimit;
 @Value("${plp.groups.member-limit:50}") private int memberLimit;
 public PrivateGroupService(JdbcTemplate db){this.db=db;}
 private ResponseStatusException error(HttpStatus status,String message){return new ResponseStatusException(status,message);}
 private long count(String sql,Object... args){return db.queryForObject(sql,Long.class,args);}
 // Serialize all membership mutations across instances; small deployment, no external lock service.
 private void lock(){db.query("SELECT pg_advisory_xact_lock(7214107)",rs->{ });}
 private String role(long id,long user){return db.query("SELECT role FROM group_members WHERE group_id=? AND user_id=?",(rs,n)->rs.getString(1),id,user).stream().findFirst().orElseThrow(()->error(HttpStatus.NOT_FOUND,"Groupe introuvable."));}
 private void owner(long id,long user){if(!role(id,user).equals("OWNER"))throw error(HttpStatus.FORBIDDEN,"Action réservée au propriétaire.");}
 private String code(){byte[] bytes=new byte[12];random.nextBytes(bytes);return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);}
 private String name(String value){String n=value.strip();if(n.length()<3||n.length()>100||n.chars().anyMatch(Character::isISOControl))throw error(HttpStatus.BAD_REQUEST,"Nom invalide.");return n;}
 @Transactional(readOnly=true)
 public Map<String,Object> list(long user){return Map.of("groups",db.queryForList("SELECT g.id,g.name,m.role,(SELECT count(*) FROM group_members x WHERE x.group_id=g.id) AS members FROM groups g JOIN group_members m ON m.group_id=g.id WHERE m.user_id=? ORDER BY g.id",user),"createdLimit",createdLimit,"joinedLimit",joinedLimit,"memberLimit",memberLimit);}
 @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
 public Map<String,Object> detail(long id,long user){String r=role(id,user);return Map.of("group",db.queryForMap("SELECT id,name,owner_id,invitation_code FROM groups WHERE id=?",id),"role",r,"members",db.queryForList("SELECT m.user_id,u.username,m.role FROM group_members m JOIN users u ON u.id=m.user_id WHERE m.group_id=? ORDER BY m.joined_at,m.user_id",id),"memberLimit",memberLimit);}
 @Transactional public long create(long user,String value){lock();if(count("SELECT count(*) FROM groups WHERE owner_id=?",user)>=createdLimit)throw error(HttpStatus.CONFLICT,"Limite de groupes créés atteinte.");long id=db.queryForObject("INSERT INTO groups(name,owner_id,invitation_code) VALUES (?,?,?) RETURNING id",Long.class,name(value),user,code());db.update("INSERT INTO group_members(group_id,user_id,role) VALUES (?,?,'OWNER')",id,user);return id;}
 @Transactional public long join(long user,String code){lock();long id=db.query("SELECT id FROM groups WHERE invitation_code=?",(rs,n)->rs.getLong(1),code.strip()).stream().findFirst().orElseThrow(()->error(HttpStatus.NOT_FOUND,"Code invalide."));if(count("SELECT count(*) FROM group_members WHERE group_id=? AND user_id=?",id,user)>0)return id;if(count("SELECT count(*) FROM group_members WHERE user_id=? AND role<>'OWNER'",user)>=joinedLimit||count("SELECT count(*) FROM group_members WHERE group_id=?",id)>=memberLimit)throw error(HttpStatus.CONFLICT,"Limite de groupes ou de membres atteinte.");db.update("INSERT INTO group_members(group_id,user_id) VALUES (?,?)",id,user);return id;}
 @Transactional public void rename(long id,long user,String value){lock();owner(id,user);db.update("UPDATE groups SET name=? WHERE id=?",name(value),id);}
 @Transactional public void regenerate(long id,long user){lock();owner(id,user);db.update("UPDATE groups SET invitation_code=? WHERE id=?",code(),id);}
 @Transactional public void delete(long id,long user){lock();owner(id,user);db.update("DELETE FROM groups WHERE id=?",id);}
 @Transactional public void leave(long id,long user){lock();if(role(id,user).equals("OWNER"))throw error(HttpStatus.FORBIDDEN,"Le propriétaire doit supprimer le groupe.");db.update("DELETE FROM group_members WHERE group_id=? AND user_id=?",id,user);}
 @Transactional public void kick(long id,long user,long target){lock();String actor=role(id,user), victim=role(id,target);if(user==target||victim.equals("OWNER")||!(actor.equals("OWNER")||actor.equals("MODERATOR")&&victim.equals("MEMBER")))throw error(HttpStatus.FORBIDDEN,"Exclusion interdite.");db.update("DELETE FROM group_members WHERE group_id=? AND user_id=?",id,target);}
 @Transactional public void moderator(long id,long user,Long target){lock();owner(id,user);if(target!=null&&role(id,target).equals("OWNER"))throw error(HttpStatus.BAD_REQUEST,"Rôle invalide.");db.update("UPDATE group_members SET role='MEMBER' WHERE group_id=? AND role='MODERATOR'",id);if(target!=null)db.update("UPDATE group_members SET role='MODERATOR' WHERE group_id=? AND user_id=?",id,target);}
}
