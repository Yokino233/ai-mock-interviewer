package com.softlab.interviewer.config;

import com.softlab.interviewer.service.traffic.TrafficPolicy;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.slf4j.*;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;
import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class RequestTraceFilter extends OncePerRequestFilter {
    private static final Logger log=LoggerFactory.getLogger(RequestTraceFilter.class);
    private final AtomicLong calls=new AtomicLong();
    private final TrafficPolicy policy;
    public RequestTraceFilter(TrafficPolicy policy){this.policy=policy;}

    @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse resp,FilterChain chain)
            throws ServletException, IOException {
        if(!req.getRequestURI().startsWith("/api/")){chain.doFilter(req,resp);return;}
        String id=UUID.randomUUID().toString();
        resp.setHeader("X-Request-Id",id);
        long start=System.nanoTime();
        boolean ok=false;
        try(var ignored=MDC.putCloseable("requestId",id)){
            try{chain.doFilter(req,resp);ok=true;}
            finally{
                long ms=(System.nanoTime()-start)/1_000_000;
                int status=ok?resp.getStatus():500;
                var pattern=req.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
                log.atLevel(ms>=2000 || status>=500?org.slf4j.event.Level.WARN:org.slf4j.event.Level.INFO)
                    .log("http requestId={} method={} route={} status={} durationMs={}",id,req.getMethod(),pattern,status,ms);
                if(calls.incrementAndGet()%100==0) log.info("traffic {}",policy.counters());
            }
        }
    }
}
