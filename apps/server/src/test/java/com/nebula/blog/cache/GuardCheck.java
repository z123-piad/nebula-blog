package com.nebula.blog.cache;

import java.util.UUID;

/** Standalone check using synthetic counters only; no account or HTTP requests. */
public class GuardCheck {
    static void rejected(int expected, Runnable action) {
        try { action.run(); throw new AssertionError("Expected guard rejection"); }
        catch (RequestGuard.Rejected e) { if (e.status != expected) throw new AssertionError(e); }
    }
    static void check(String password) throws Exception {
        RedisStore store = new RedisStore(password, "check-"+UUID.randomUUID(), 16379);
        try {
            RequestGuard guard = new RequestGuard(store);
            String id = UUID.randomUUID().toString();
            guard.failed("fixture");
            guard.failed("fixture");
            rejected(428, () -> guard.failed("fixture"));
            rejected(428, () -> guard.beforeLogin("fixture",null,null));
            store.put("challenge:"+id,"42",120);
            guard.beforeLogin("fixture",id,"42");
            rejected(428, () -> guard.verify(id,"42"));
            guard.success("fixture");
            guard.beforeLogin("fixture",null,null);
            guard.limit("fixture",1,1);
            rejected(429, () -> guard.limit("fixture",1,1));
            Thread.sleep(1100);
            guard.limit("fixture",1,1);
            if (store.errors.sum()>0) throw new AssertionError("Redis connection failed");
        } finally { store.close(); }
    }
    public static void main(String[] args) throws Exception {
        check("");
        String password = System.getenv("NEBULA_REDIS_PASSWORD");
        if(password!=null) check(password);
        System.out.println("Guard checks passed");
    }
}
