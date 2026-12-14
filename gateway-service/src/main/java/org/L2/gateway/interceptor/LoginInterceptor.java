package org.L2.gateway.interceptor;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@Component
public class LoginInterceptor implements GlobalFilter, Ordered {

    public static final String USER_ID_HEADER = "X-User-Id";

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Value("${jwt.secret}")
    private String secret;

    private static final Set<String> SKIP_PATHS = new HashSet<>(Arrays.asList(
            "/api/user/login",
            "/api/user/register",
            "/api/user/logout",
            "/user/login",
            "/user/register",
            "/user/logout"
    ));

    @Override
    public Mono<Void> filter(ServerWebExchange exchange,
                             org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {

        if (HttpMethod.OPTIONS.equals(exchange.getRequest().getMethod())) {
            return chain.filter(exchange);
        }

        // 防止客户端伪造身份 header
        ServerHttpRequest cleanedRequest = exchange.getRequest().mutate()
                .headers(h -> h.remove(USER_ID_HEADER))
                .build();
        exchange = exchange.mutate().request(cleanedRequest).build();

        String path = exchange.getRequest().getURI().getPath();
        if (isPublicSongShareRequest(exchange.getRequest().getMethod(), path)
                || isPublicRandomSongsRequest(exchange.getRequest().getMethod(), path)) {
            return chain.filter(exchange);
        }
        for (String skip : SKIP_PATHS) {
            if (path.endsWith(skip)) {
                return chain.filter(exchange);
            }
        }

        String token = exchange.getRequest().getHeaders().getFirst("Authorization");

        if (token == null || !token.startsWith("Bearer ")) {
            return unauthorizedResponse(exchange, "未登录或登录已失效");
        }

        String jwtToken = token.substring("Bearer ".length());
        try {
            Claims claims = Jwts.parser()
                    .setSigningKey(secret)
                    .parseClaimsJws(jwtToken)
                    .getBody();

            String userId = claims.get("userId", String.class);
            String timestamp = claims.get("timestamp", String.class);
            if (userId == null) {
                return unauthorizedResponse(exchange, "无效的 Token");
            }

            String key = "jwt:" + userId + ":" + timestamp;
            String storedToken = redisTemplate.opsForValue().get(key);
            if (storedToken == null || !storedToken.equals(jwtToken)) {
                return unauthorizedResponse(exchange, "Token 已失效或不存在");
            }

            redisTemplate.expire(key, 24, TimeUnit.HOURS);

            // 将可信的 userId 注入到下游请求 header 中
            ServerHttpRequest mutatedRequest = exchange.getRequest().mutate()
                    .header(USER_ID_HEADER, userId)
                    .build();

            return chain.filter(exchange.mutate().request(mutatedRequest).build());
        } catch (JwtException e) {
            return unauthorizedResponse(exchange, "无效的 Token: " + e.getMessage());
        }
    }

    private boolean isPublicSongShareRequest(HttpMethod method, String path) {
        if (!HttpMethod.GET.equals(method)) {
            return false;
        }
        return hasNumericPathVariable(path, "/api/music/share/song/")
                || hasNumericPathVariable(path, "/music/share/song/");
    }

    private boolean isPublicRandomSongsRequest(HttpMethod method, String path) {
        return HttpMethod.GET.equals(method)
                && ("/api/music/songs/random".equals(path)
                || "/music/songs/random".equals(path));
    }

    private boolean hasNumericPathVariable(String path, String prefix) {
        if (!path.startsWith(prefix) || path.length() == prefix.length()) {
            return false;
        }
        for (int index = prefix.length(); index < path.length(); index++) {
            if (!Character.isDigit(path.charAt(index))) {
                return false;
            }
        }
        return true;
    }

    private Mono<Void> unauthorizedResponse(ServerWebExchange exchange, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        return exchange.getResponse().setComplete();
    }

    @Override
    public int getOrder() {
        return 0;
    }
}
