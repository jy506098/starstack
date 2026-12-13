package com.starstack.security;

import com.starstack.model.User;
import com.starstack.repository.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Hand-rolled auth interceptor. Spring's standard UserDetailsService flow
 * can't write back to the user record on login (we rehash scrypt → BCrypt),
 * so we manage a session["username"] ourselves and check it here.
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private final UserRepository users;

    @Autowired
    public AuthInterceptor(UserRepository users) {
        this.users = users;
    }

    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse res, Object handler) throws Exception {
        String path = req.getRequestURI();
        // Public endpoints
        if (isPublic(path)) return true;

        HttpSession session = req.getSession(false);
        String u = session == null ? null : (String) session.getAttribute("username");
        if (u == null) {
            // API 请求返回 401 JSON（桌面端是 JSON 客户端，重定向没法用）
            if (path.startsWith("/api/")) {
                res.setStatus(401);
                res.setContentType("application/json;charset=UTF-8");
                res.getWriter().write("{\"ok\":false,\"message\":\"请先登录\"}");
                return false;
            }
            String next = req.getRequestURI();
            res.sendRedirect(req.getContextPath() + "/login?next=" + java.net.URLEncoder.encode(next, "UTF-8"));
            return false;
        }
        User user = users.findById(u).orElse(null);
        if (user == null) {
            session.invalidate();
            res.sendRedirect(req.getContextPath() + "/login");
            return false;
        }
        return true;
    }

    private boolean isPublic(String path) {
        if (path.equals("/") || path.equals("/message_board")
            || path.startsWith("/login") || path.startsWith("/register")
            || path.startsWith("/static/") || path.startsWith("/css/")
            || path.startsWith("/js/") || path.startsWith("/images/")
            || path.startsWith("/avatars/") || path.startsWith("/api/vip_status")
            || path.equals("/api/desktop/login") || path.equals("/api/desktop/register")
            || path.equals("/api/desktop/mc") || path.equals("/api/desktop/posts")
            || path.startsWith("/public/")
            || path.equals("/favicon.ico") || path.equals("/favicon.png")) return true;
        return false;
    }
}