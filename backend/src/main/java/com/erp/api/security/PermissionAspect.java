package com.erp.api.security;

import com.erp.api.modules.platform.AccessService;
import com.erp.api.shared.ForbiddenException;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class PermissionAspect {
    private final AccessService access;

    public PermissionAspect(AccessService access) {
        this.access = access;
    }

    @Before("@within(com.erp.api.security.RequirePermission) || @annotation(com.erp.api.security.RequirePermission)")
    public void check(JoinPoint jp) {
        MethodSignature sig = (MethodSignature) jp.getSignature();
        RequirePermission ann = AnnotatedElementUtils.findMergedAnnotation(sig.getMethod(), RequirePermission.class);
        if (ann == null) {
            ann = AnnotatedElementUtils.findMergedAnnotation(jp.getTarget().getClass(), RequirePermission.class);
        }
        if (ann != null && !access.can(ann.value())) {
            throw new ForbiddenException();
        }
    }
}
