package com.nebula.blog.user;

import com.nebula.blog.article.ArticleNotFoundException;
import com.nebula.blog.auth.RequireAuth;
import com.nebula.blog.auth.RequireAdmin;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("postgres")
@RequestMapping("/api")
public class CommunityController {
    private final JdbcTemplate db;
    public CommunityController(JdbcTemplate db) { this.db=db; }
    private Long published(String slug) {
        return db.queryForList("select id from articles where slug=? and deleted_at is null and status='PUBLISHED'",Long.class,slug)
                .stream().findFirst().orElseThrow(()->new ArticleNotFoundException(slug));
    }
    private Map<String,Object> state(long article,Long user) {
        return db.queryForMap("""
            select count(*) filter(where kind='like') as likes,
                   count(*) filter(where kind='like' and user_id=?)>0 as liked,
                   count(*) filter(where kind='favorite' and user_id=?)>0 as favorite
            from article_activity where article_id=?
            """,user,user,article);
    }
    @GetMapping("/articles/{slug}/activity")
    public Map<String,Object> summary(@PathVariable String slug,
            @RequestAttribute(value="authUserId",required=false) Long user, jakarta.servlet.http.HttpServletResponse res) {
        res.setHeader("Cache-Control","private, no-store");
        return state(published(slug),user);
    }
    private static void check(String kind) {
        if(!Set.of("like","favorite","history").contains(kind))throw new IllegalArgumentException("未知互动类型");
    }
    @RequireAuth
    @Transactional
    @PutMapping("/me/activity/{kind}/{slug}")
    public Map<String,Object> change(@RequestAttribute("authUserId") Long user,@PathVariable String kind,
            @PathVariable String slug,@RequestParam boolean active) {
        check(kind);
        long article=published(slug);
        if(!active) db.update("delete from article_activity where user_id=? and article_id=? and kind=?",user,article,kind);
        else if(kind.equals("history")) {
            db.update("""
                insert into article_activity(user_id,article_id,kind)
                select id,?,'history' from reader_preferences where id=? and history_enabled for update
                on conflict(user_id,article_id,kind) do update set touched_at=now()
                """,article,user);
            db.update("delete from article_activity where id in (select id from article_activity where user_id=? and kind='history' order by touched_at desc,id desc offset 100)",user);
        } else db.update("insert into article_activity(user_id,article_id,kind) values(?,?,?) on conflict do nothing",user,article,kind);
        return state(article,user);
    }
    @RequireAuth
    @GetMapping("/me/activity/{kind}")
    public List<Map<String,Object>> list(@RequestAttribute("authUserId") Long user,@PathVariable String kind,@RequestParam(defaultValue="0") int page) {
        check(kind);
        return db.queryForList("""
            select a.slug,a.title,b.touched_at from article_activity b join articles a on a.id=b.article_id
            where b.user_id=? and b.kind=? and a.deleted_at is null and a.status='PUBLISHED'
            order by b.touched_at desc,b.id desc limit 21 offset ?
            """,user,kind,Math.max(0L,page*20L));
    }
    @RequireAuth
    @GetMapping("/me/history-enabled")
    public boolean enabled(@RequestAttribute("authUserId") Long user) {
        return Boolean.TRUE.equals(db.queryForObject("select exists(select 1 from reader_preferences where id=? and history_enabled)",Boolean.class,user));
    }
    @RequireAuth
    @Transactional
    @PutMapping("/me/history-enabled")
    public boolean preference(@RequestAttribute("authUserId") Long user,@RequestParam boolean enabled) {
        db.update("insert into reader_preferences values (?,?) on conflict(id) do update set history_enabled=excluded.history_enabled",user,enabled);
        if(!enabled) db.update("delete from article_activity where user_id=? and kind='history'",user);
        return enabled;
    }
    private static final String VISIBLE=" from inbox_messages m left join articles a on a.id=m.article_id where m.recipient=? and (m.article_id is null or (a.status='PUBLISHED' and a.deleted_at is null)) ";
    @RequireAuth
    @GetMapping("/me/inbox")
    public Map<String,Object> inbox(@RequestAttribute("authUserId") Long user,@RequestParam(defaultValue="0") long before) {
        var items=db.queryForList("select m.id,m.kind,m.body,m.created_at,m.read_at,a.slug,a.title"+VISIBLE+"and m.id<? order by m.id desc limit 21",user,before>0?before:Long.MAX_VALUE);
        var unread=db.queryForObject("select count(*)"+VISIBLE+"and m.read_at is null",Long.class,user);
        return Map.of("items",items,"unread",unread);
    }
    @RequireAuth
    @PutMapping("/me/inbox/read")
    public int mark(@RequestAttribute("authUserId") Long user,@RequestParam long id) {
        if(id<0)throw new IllegalArgumentException("无效消息编号");
        return db.update("update inbox_messages set read_at=now() where recipient=? and read_at is null and (?=0 or id=?)",user,id,id);
    }
    public record Message(@NotBlank @Size(max=500) String body) {}
    @RequireAdmin
    @PostMapping("/admin/users/{id}/message")
    public int message(@PathVariable Long id,@RequestBody @Valid Message message) {
        return db.update("insert into inbox_messages(recipient,kind,body) select id,'site',? from users where id=? and enabled",message.body().strip(),id);
    }
}
