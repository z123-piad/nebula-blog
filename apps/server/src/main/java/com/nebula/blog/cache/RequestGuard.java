package com.nebula.blog.cache;

import java.security.SecureRandom;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class RequestGuard {
    private final RedisStore store;
    private final SecureRandom random=new SecureRandom();
    public RequestGuard(RedisStore store) { this.store=store; }
    public static class Rejected extends RuntimeException {
        public final int status, retry;
        Rejected(int status,int retry,String message){super(message);this.status=status;this.retry=retry;}
    }
    public void limit(String key,int max,int seconds) {
        if(store.increment("rate:"+key,seconds)>max){
            store.limited.increment();
            throw new Rejected(429,seconds,"操作过于频繁，请稍后再试");
        }
    }
    public record Challenge(String id,String question,int expiresIn) {}
    public Challenge issue(String address) {
        limit("challenge:"+address,60,60);
        String id=UUID.randomUUID().toString();
        int a=2+random.nextInt(18), b=1+random.nextInt(9);
        store.put("challenge:"+id,String.valueOf(a+b),120);
        return new Challenge(id,a+" + "+b+" = ?",120);
    }
    public void verify(String id,String answer) {
        String expected=id!=null && id.matches("[0-9a-f-]{36}")?store.take("challenge:"+id):null;
        if(expected==null || answer==null || !expected.equals(answer.trim()))
            throw new Rejected(428,0,"请完成新的验证码，再提交");
    }
    private String failures(String username) {
        return "failed:"+UUID.nameUUIDFromBytes(username.trim().toLowerCase(Locale.ROOT).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    public void beforeLogin(String username,String id,String answer){
        String key=failures(username);
        limit("login:"+key,20,60);
        String failed=store.get(key);
        if(failed!=null && Long.parseLong(failed)>=3) verify(id,answer);
    }
    public void failed(String username){
        if(store.increment(failures(username),600)>=3)throw new Rejected(428,0,"登录失败，请核对账号密码并完成验证码");
    }
    public void success(String username){store.take(failures(username));}
}
