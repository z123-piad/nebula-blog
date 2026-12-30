package com.nebula.blog.cache;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nebula.blog.search.HybridSearchService.ArticleChangedEvent;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicLong;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.*;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Aspect
@Component
public class PublicCache {
    private final RedisStore store;
    private final ObjectMapper mapper;
    private final AtomicLong generation=new AtomicLong();
    private final String instance=java.util.UUID.randomUUID().toString();
    PublicCache(RedisStore store,ObjectMapper mapper){this.store=store;this.mapper=mapper;}

    @Around("execution(* com.nebula.blog.category.CategoryController.list(..)) || execution(* com.nebula.blog.friendlink.FriendLinkController.list(..)) || execution(* com.nebula.blog.article.ArticleController.tags(..))")
    public Object read(ProceedingJoinPoint call) throws Throwable {
        Method method=((MethodSignature)call.getSignature()).getMethod();
        String key=store.key("public:"+instance+":"+generation.get()+":"+method.getDeclaringClass().getSimpleName());
        String raw=store.run(c->c.get(key),()->null);
        if(raw!=null){
            try {
                Object result=mapper.readValue(raw,mapper.constructType(method.getGenericReturnType()));
                store.hits.increment();return result;
            } catch(java.io.IOException ignored) { /* Fetch the original response below. */ }
        }
        store.misses.increment();
        Object result=call.proceed();
        try {
            String json=mapper.writeValueAsString(result);
            store.run(c->c.setex(key,90,json),()->null);
        } catch(com.fasterxml.jackson.core.JsonProcessingException ignored) { /* The cache is optional. */ }
        return result;
    }
    @TransactionalEventListener
    public void articleChanged(ArticleChangedEvent ignored){generation.incrementAndGet();}
    @AfterReturning("(execution(* com.nebula.blog.category.AdminCategoryController.*(..)) || execution(* com.nebula.blog.friendlink.AdminFriendLinkController.*(..))) && !@annotation(org.springframework.web.bind.annotation.GetMapping)")
    public void changed(){generation.incrementAndGet();}
}
