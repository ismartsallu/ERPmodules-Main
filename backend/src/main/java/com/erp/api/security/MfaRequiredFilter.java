package com.erp.api.security;

import com.erp.api.modules.platform.AppUser;
import com.erp.api.modules.platform.AppUserRepository;
import com.erp.api.modules.platform.UserRoleAssignmentRepository;
import com.erp.api.shared.CurrentUser;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;

@Component
public class MfaRequiredFilter extends OncePerRequestFilter {
    private final CurrentUser currentUser;
    private final AppUserRepository users;
    private final UserRoleAssignmentRepository assignments;
    private final ObjectMapper mapper;

    public MfaRequiredFilter(CurrentUser currentUser, AppUserRepository users, UserRoleAssignmentRepository assignments, ObjectMapper mapper) {
        this.currentUser = currentUser;
        this.users = users;
        this.assignments = assignments;
        this.mapper = mapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = req.getRequestURI();
        Long uid = currentUser.getId();
        if (uid != null && !path.startsWith("/api/auth") && !path.startsWith("/api/platform/me") && !path.equals("/health")) {
            AppUser u = users.findById(uid).orElse(null);
            if (u != null && !u.isTwoFactorEnabled() && assignments.existsByUserIdAndRole_RequiresMfaTrue(uid)) {
                res.setStatus(403);
                res.setContentType("application/problem+json");
                mapper.writeValue(res.getOutputStream(), Map.of("status", 403, "title", "MFA setup required"));
                return;
            }
        }
        chain.doFilter(req, res);
    }
}
