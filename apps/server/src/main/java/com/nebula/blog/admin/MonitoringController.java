package com.nebula.blog.admin;

import com.nebula.blog.auth.RequireAdmin;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.web.bind.annotation.*;
import java.lang.management.ManagementFactory;
import java.util.*;
import java.util.concurrent.TimeUnit;

@RestController
public class MonitoringController {
    private final MeterRegistry registry;
    public MonitoringController(MeterRegistry registry){this.registry=registry;}
    private Double gauge(String name){
        var gauge=registry.find(name).gauge();
        if(gauge==null)return null;
        double value=gauge.value();
        return Double.isFinite(value)?value:null;
    }
    @RequireAdmin
    @GetMapping("/api/admin/monitor")
    public Map<String,Object> monitor(){
        var mem=ManagementFactory.getMemoryMXBean().getHeapMemoryUsage();
        long requests=0,errors=0;
        double duration=0;
        for(var timer:registry.find("http.server.requests").timers()){
            String uri=timer.getId().getTag("uri");
            if(uri==null || !uri.startsWith("/api/")) continue;
            requests+=timer.count();duration+=timer.totalTime(TimeUnit.MILLISECONDS);
            if("SERVER_ERROR".equals(timer.getId().getTag("outcome"))) errors+=timer.count();
        }
        Map<String,Object> result=new LinkedHashMap<>();
        result.put("uptime",ManagementFactory.getRuntimeMXBean().getUptime()/1000);
        result.put("heapUsed",mem.getUsed());result.put("heapMax",mem.getMax());
        result.put("cpu",gauge("process.cpu.usage"));result.put("threads",gauge("jvm.threads.live"));
        result.put("active",gauge("hikaricp.connections.active"));result.put("poolMax",gauge("hikaricp.connections.max"));
        result.put("requests",requests);result.put("errors",errors);result.put("meanMs",requests==0?null:duration/requests);
        return result;
    }
}
