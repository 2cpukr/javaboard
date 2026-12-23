package com.javaboard.service.modulelog;

import com.javaboard.security.admin.AdminEntrances;
import com.javaboard.service.system.RunningJob;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Instant;
import java.util.Optional;

/**
 * Finds the {@link ModuleLogs} a record belongs to, by the request's address (or the admin door it came through) or the
 * job's class; empty for the site's own, which is everything on a site without modules. Used by every writer of the
 * core's logs. The modules are looked up on use, as they may use the services that write.
 */
@Component
public class ModuleLogRouter {

    private static final Logger log = LoggerFactory.getLogger(ModuleLogRouter.class);

    private final ObjectProvider<ModuleLogs> modules;

    public ModuleLogRouter(ObjectProvider<ModuleLogs> modules) {
        this.modules = modules;
    }

    public Optional<ModuleLogs> of(HttpServletRequest request) {
        var door = AdminEntrances.of(request);
        var path = door.map(entrance -> "/" + entrance.path())
                .orElseGet(() -> request.getRequestURI().substring(request.getContextPath().length()));
        return modules.stream().filter(module -> module.ownsPath(path)).findFirst();
    }

    /** By the request this thread is answering, else by the job it is running. */
    public Optional<ModuleLogs> current() {
        // A request has a method; the stand-in some containers and tests leave on a thread has none.
        if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes web
                && web.getRequest().getMethod() != null && !web.getRequest().getMethod().isEmpty()) {
            return of(web.getRequest());
        }
        return RunningJob.type().flatMap(this::ofJob);
    }

    public Optional<ModuleLogs> ofJob(Class<?> type) {
        return modules.stream().filter(module -> (type.getName() + ".").startsWith(module.jobPackage() + ".")).findFirst();
    }

    /** Hands the record over; never throws, so what it is about goes on as with the core's own logs. */
    public void write(ModuleLogs module, ModuleLogRecord record) {
        try {
            module.write(record);
        } catch (RuntimeException e) {
            log.error("Module log of {} not kept {} {}: {}", module.jobPackage(), record.kind(), record.what(), e.toString());
        }
    }

    public long signInFailuresSince(Instant since) {
        return modules.stream().mapToLong(module -> module.signInFailuresSince(since)).sum();
    }
}
