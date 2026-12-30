package com.nebula.blog.cache;

import com.nebula.blog.auth.RequireAdmin;
import jakarta.servlet.http.*;
import java.util.Map;
import org.springframework.web.bind.annotation.*;

@RestController
public class CacheController {
    private final RedisStore store;
    private final RequestGuard guard;
    CacheController(RedisStore store,RequestGuard guard){this.store=store;this.guard=guard;}
    @GetMapping("/api/auth/challenge")
    public RequestGuard.Challenge challenge(HttpServletRequest req,HttpServletResponse res){
        res.setHeader("Cache-Control","no-store");return guard.issue(req.getRemoteAddr());
    }
    @RequireAdmin
    @GetMapping("/api/admin/cache")
    public Map<String,Object> stats(){
        return Map.of("connected",store.run(c->"PONG".equals(c.ping()),()->false),"hits",store.hits.sum(),
                "misses",store.misses.sum(),"errors",store.errors.sum(),"limited",store.limited.sum());
    }
}
