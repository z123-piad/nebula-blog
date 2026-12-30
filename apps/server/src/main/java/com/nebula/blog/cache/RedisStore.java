package com.nebula.blog.cache;

import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.atomic.*;
import java.util.function.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import redis.clients.jedis.*;
import redis.clients.jedis.exceptions.JedisException;

@Component
public class RedisStore {
    private final JedisPooled client;
    private final String prefix;
    private final AtomicLong retryAfter = new AtomicLong();
    final LongAdder hits = new LongAdder(), misses = new LongAdder(), errors = new LongAdder(), limited = new LongAdder();
    private record Entry(String value, long until) {}
    private final Map<String,Entry> memory = new LinkedHashMap<>();

    RedisStore(@Value("${NEBULA_REDIS_PASSWORD:}") String password,
               @Value("${NEBULA_REDIS_SCOPE:live}") String scope,
               @Value("${NEBULA_REDIS_PORT:16379}") int port) {
        prefix = "nebula:" + scope + ":";
        client = password.isBlank() ? null : new JedisPooled(new HostAndPort("127.0.0.1",port),
                DefaultJedisClientConfig.builder().password(password).connectionTimeoutMillis(300).socketTimeoutMillis(400).build());
    }
    @PreDestroy void close() { if (client != null) client.close(); }
    <T> T run(Function<JedisPooled,T> action, Supplier<T> fallback) {
        if (client != null && System.currentTimeMillis() >= retryAfter.get()) {
            try { return action.apply(client); }
            catch (JedisException e) { errors.increment(); retryAfter.set(System.currentTimeMillis()+3000); }
        }
        return fallback.get();
    }
    String key(String name) { return prefix+name; }
    private synchronized String local(String key, String operation, String value, int seconds) {
        long now=System.currentTimeMillis();
        Entry old=memory.get(key);
        if (old!=null && old.until<=now) { memory.remove(key); old=null; }
        if (operation.equals("take")) memory.remove(key);
        if (operation.equals("get") || operation.equals("take")) return old==null ? null : old.value;
        if (memory.size()>=10000) {
            memory.values().removeIf(e->e.until<=now);
            if (memory.size()>=10000) memory.remove(memory.keySet().iterator().next());
        }
        if (operation.equals("increment")) value=Long.toString(old==null?1:Long.parseLong(old.value)+1);
        memory.put(key,new Entry(value,old==null?now+seconds*1000L:old.until));
        return value;
    }
    long increment(String name,int seconds) {
        String script="local v=redis.call('INCR',KEYS[1]); if v==1 then redis.call('EXPIRE',KEYS[1],ARGV[1]) end; return v";
        return run(c->(Long)c.eval(script,List.of(key(name)),List.of(String.valueOf(seconds))),
                ()->Long.parseLong(local(name,"increment",null,seconds)));
    }
    String get(String name) { return run(c->c.get(key(name)),()->local(name,"get",null,0)); }
    void put(String name,String value,int seconds) {
        run(c->c.setex(key(name),seconds,value),()->local(name,"put",value,seconds));
    }
    String take(String name) { return run(c->c.getDel(key(name)),()->local(name,"take",null,0)); }
}
