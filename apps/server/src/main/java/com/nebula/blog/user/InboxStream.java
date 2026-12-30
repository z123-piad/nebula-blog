package com.nebula.blog.user;

import com.nebula.blog.auth.RequireAuth;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** One query per active recipient, shared by all their tabs. Send no message bodies. */
@RestController
@Profile("postgres")
public class InboxStream {
    private final JdbcTemplate db;
    private final Map<SseEmitter,Long> clients=new ConcurrentHashMap<>();
    public InboxStream(JdbcTemplate db){this.db=db;}

    @RequireAuth
    @GetMapping(value="/api/me/inbox/events",produces="text/event-stream")
    public SseEmitter open(@RequestAttribute("authUserId") Long user, jakarta.servlet.http.HttpServletResponse response) {
        response.setHeader("Cache-Control","no-store");
        response.setHeader("X-Accel-Buffering","no");
        var stream=new SseEmitter(240000L);
        stream.onCompletion(()->clients.remove(stream));
        stream.onTimeout(()->clients.remove(stream));
        stream.onError(e->clients.remove(stream));
        clients.put(stream,user);
        return stream;
    }

    @Scheduled(fixedDelay=5000)
    public void send(){
        if(clients.isEmpty())return;
        var updates=new HashMap<Long,Map<String,Object>>();
        clients.forEach((stream,user)->{
            try {
                var state=updates.computeIfAbsent(user,id->db.queryForMap(
                    "select count(*) filter(where m.read_at is null) as unread,coalesce(max(m.id),0) as newest,count(*) as total"+
                    CommunityController.VISIBLE+" and exists(select 1 from users where id=? and enabled)",id,id));
                stream.send(SseEmitter.event().name("inbox").data(state));
            } catch(java.io.IOException ex){clients.remove(stream);}
            catch(RuntimeException ex){clients.remove(stream);stream.complete();}
        });
    }
}
