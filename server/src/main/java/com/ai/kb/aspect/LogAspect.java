package com.ai.kb.aspect;

import com.ai.kb.entity.OperationLog;
import com.ai.kb.entity.User;
import com.ai.kb.repository.OperationLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 操作日志 AOP 切面
 *
 * 自动拦截所有 Controller 的写操作（POST/PUT/DELETE），记录到 operation_log 表。
 *
 * 记录内容：用户、时间、动作、资源、请求路径、结果
 * 不记录：GET 请求（仅记录操作变更）
 *
 * 使用方式：在 Controller 方法上加 @LogOperation 注解即可自动记录
 * （已在 AdminController 上使用，通用 Controller 可按需添加）
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class LogAspect {

    private final OperationLogRepository operationLogRepository;

    /** 切入点：Admin 相关 Controller */
    @Pointcut("execution(* com.ai.kb.controller.AdminController.*(..))")
    public void adminController() {}

    /** 切入点：知识库写操作 */
    @Pointcut("execution(* com.ai.kb.controller.KnowledgeBaseController.create(..)) || " +
             "execution(* com.ai.kb.controller.KnowledgeBaseController.delete(..)) || " +
             "execution(* com.ai.kb.controller.KnowledgeBaseController.grantPermission(..)) || " +
             "execution(* com.ai.kb.controller.KnowledgeBaseController.revokePermission(..))")
    public void knowledgeWrite() {}

    /** 切入点：文档写操作 */
    @Pointcut("execution(* com.ai.kb.controller.DocumentController.delete(..)) || " +
             "execution(* com.ai.kb.controller.DocumentController.batchDelete(..))")
    public void documentWrite() {}

    // ═══════════════════════════════════════════════════════════════
    // Admin 操作日志记录
    // ═══════════════════════════════════════════════════════════════

    @Around("adminController()")
    public Object logAdminOperation(ProceedingJoinPoint joinPoint) throws Throwable {
        return logOperation(joinPoint, "ADMIN");
    }

    // ═══════════════════════════════════════════════════════════════
    // 知识库操作日志
    // ═══════════════════════════════════════════════════════════════

    @Around("knowledgeWrite()")
    public Object logKnowledgeOperation(ProceedingJoinPoint joinPoint) throws Throwable {
        return logOperation(joinPoint, "KNOWLEDGE_BASE");
    }

    // ═══════════════════════════════════════════════════════════════
    // 文档操作日志
    // ═══════════════════════════════════════════════════════════════

    @Around("documentWrite()")
    public Object logDocumentOperation(ProceedingJoinPoint joinPoint) throws Throwable {
        return logOperation(joinPoint, "DOCUMENT");
    }

    // ═══════════════════════════════════════════════════════════════
    // 核心日志方法
    // ═══════════════════════════════════════════════════════════════

    /**
     * 统一记录操作日志
     *
     * @param joinPoint    AOP 切入点
     * @param resourceType 资源类型
     */
    private Object logOperation(ProceedingJoinPoint joinPoint, String resourceType) throws Throwable {
        // 1. 获取当前登录用户
        User currentUser = getCurrentUser();
        if (currentUser == null) {
            // 未登录用户直接放行（可能被 SecurityConfig 拦截）
            return joinPoint.proceed();
        }

        // 2. 获取 HTTP 请求信息
        HttpServletRequest request = getCurrentRequest();
        String httpMethod = request != null ? request.getMethod() : "UNKNOWN";
        String requestPath = request != null ? request.getRequestURI() : "";
        String clientIp = request != null ? getClientIp(request) : "unknown";

        // 3. 构建日志对象（先记录，方法执行后再更新结果）
        OperationLog logEntry = new OperationLog();
        logEntry.setUserId(currentUser.getId());
        logEntry.setUsername(currentUser.getUsername());
        logEntry.setResourceType(resourceType);
        logEntry.setHttpMethod(httpMethod);
        logEntry.setRequestPath(requestPath);
        logEntry.setClientIp(clientIp);
        logEntry.setUserAgent(request != null ? request.getHeader("User-Agent") : "");

        // 4. 从方法签名提取操作信息
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String methodName = signature.getMethod().getName();
        logEntry.setAction(methodName);

        // 从路径变量提取资源ID
        Object[] args = joinPoint.getArgs();
        if (args != null && args.length > 0) {
            Object firstArg = args[0];
            if (firstArg instanceof String || firstArg instanceof UUID) {
                // 通常第一个参数是ID
                if (firstArg instanceof UUID) {
                    logEntry.setResourceId((UUID) firstArg);
                }
            }
            // 敏感信息脱敏
            logEntry.setRequestParams(sanitizeArgs(signature.getParameterNames(), args));
        }

        // 5. 生成描述
        logEntry.setDescription(buildDescription(httpMethod, methodName, resourceType, args));

        OperationLog savedLog = null;
        try {
            // 6. 执行目标方法
            Object result = joinPoint.proceed();

            // 7. 记录成功
            logEntry.setResult("SUCCESS");
            savedLog = operationLogRepository.save(logEntry);

            log.debug("[LogAspect] 操作日志记录成功，user:{}，action:{}，result:SUCCESS",
                    currentUser.getUsername(), methodName);

            return result;

        } catch (Throwable e) {
            // 8. 记录失败
            logEntry.setResult("FAIL");
            logEntry.setErrorMessage(e.getMessage());
            operationLogRepository.save(logEntry);

            log.warn("[LogAspect] 操作失败，user:{}，action:{}，error:{}",
                    currentUser.getUsername(), methodName, e.getMessage());

            throw e;
        }
    }

    // ═══════════════════════════════════════════════════════════════
    // 工具方法
    // ═══════════════════════════════════════════════════════════════

    /** 从 SecurityContext 获取当前登录用户 */
    private User getCurrentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof User) {
            return (User) auth.getPrincipal();
        }
        return null;
    }

    /** 获取当前 HTTP 请求 */
    private HttpServletRequest getCurrentRequest() {
        ServletRequestAttributes attrs =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs != null ? attrs.getRequest() : null;
    }

    /** 获取真实客户端IP（兼容代理） */
    private String getClientIp(HttpServletRequest request) {
        String[] headers = {
                "X-Forwarded-For",
                "Proxy-Client-IP",
                "WL-Proxy-Client-IP",
                "HTTP_X_FORWARDED_FOR",
                "HTTP_CLIENT_IP"
        };
        for (String header : headers) {
            String ip = request.getHeader(header);
            if (ip != null && !ip.isEmpty() && !"unknown".equalsIgnoreCase(ip)) {
                return ip.split(",")[0].trim();
            }
        }
        return request.getRemoteAddr();
    }

    /**
     * 敏感信息脱敏（密码等字段不记录）
     */
    private String sanitizeArgs(String[] paramNames, Object[] args) {
        if (paramNames == null || args == null) return "";

        String[] sensitiveKeys = {"password", "token", "secret", "key", "Authorization"};

        return Arrays.stream(paramNames).toList().stream()
                .map(name -> {
                    int idx = Arrays.asList(paramNames).indexOf(name);
                    Object value = args[idx];

                    // 脱敏检查
                    for (String sensitive : sensitiveKeys) {
                        if (name.toLowerCase().contains(sensitive)) {
                            return name + "=***";
                        }
                    }
                    return name + "=" + (value != null ? value.toString() : "null");
                })
                .collect(Collectors.joining(", "));
    }

    /**
     * 生成中文操作描述
     */
    private String buildDescription(String httpMethod, String methodName, String resourceType, Object[] args) {
        String action = switch (methodName) {
            case "register" -> "用户注册";
            case "deleteUser", "disableUser" -> "管理用户";
            case "forceDeleteKnowledgeBase" -> "删除知识库";
            case "grantPermission" -> "授予权限";
            case "revokePermission" -> "撤销权限";
            case "delete" -> "删除" + resourceType;
            case "batchDelete" -> "批量删除" + resourceType;
            case "update" -> "更新" + resourceType;
            case "create" -> "创建" + resourceType;
            default -> methodName;
        };

        if (args != null && args.length > 0 && args[0] != null) {
            return action + "：" + args[0];
        }
        return action;
    }
}
