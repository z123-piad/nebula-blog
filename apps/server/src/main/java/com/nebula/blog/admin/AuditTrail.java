package com.nebula.blog.admin;

import com.nebula.blog.auth.RequireAdmin;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.util.*;

/** Store only operation metadata. Do not retain request bodies, tokens or passwords. */
@RestController
@Profile("postgres")
public class AuditTrail implements WebMvcConfigurer, HandlerInterceptor {
    private final JdbcTemplate db;
    public AuditTrail(JdbcTemplate db) { this.db=db; }
    @Override public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/admin/**", "/api/articles/**", "/api/comments/**");
    }
    @Override public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                           Object handler, Exception exception) {
        if (!(handler instanceof HandlerMethod method) || !(request.getAttribute("authUserId") instanceof Long actor)) return;
        if (!Set.of("POST","PUT","DELETE","PATCH").contains(request.getMethod())) return;
        String action=method.getBeanType().getSimpleName()+"."+method.getMethod().getName();
        String target=request.getRequestURI();
        if (request.getAttribute("batchSummary") instanceof String summary) target+=" "+summary;
        if (action.equals("AdminCommentController.review")) {
            String status=request.getParameter("status");
            if (status!=null && status.matches("APPROVED|PENDING|REJECTED")) target+=" → "+status;
        }
        db.update("insert into audit_events(actor_id,actor_role,action,target,outcome) values (?,?,?,?,?)",
                actor,request.getAttribute("authRole"),action,target.substring(0,Math.min(250,target.length())),
                exception==null ? response.getStatus():500);
    }
    @RequireAdmin
    @GetMapping("/api/admin/audit")
    public List<Map<String,Object>> list(@RequestParam(defaultValue="0") long before,
                                         @RequestParam(defaultValue="0") long actor) {
        return db.queryForList("""
            select id, actor_id, actor_role, action, target, outcome, created_at
            from audit_events where id < ? and (?=0 or actor_id=?) order by id desc limit 51
            """,before>0?before:Long.MAX_VALUE,actor,actor);
    }
}
