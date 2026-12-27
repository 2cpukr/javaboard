package com.javaboard.support;

import org.springframework.context.ApplicationContext;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;

/**
 * Every address the controllers answer, read from the running application, so a test that goes through them also
 * covers a screen or API added later without being changed.
 */
public final class SiteAddresses {

    private SiteAddresses() {
    }

    /** One method and path of a controller, as mapped (path variables in braces). */
    public record Address(String method, String pattern) {

        /** The path with "1" for each variable (an id or code nothing has). */
        public String path() {
            return pattern.replaceAll("\\{[^}]+}", "1").replace("/**", "/1");
        }

        public boolean api() {
            return pattern.startsWith("/api/") || pattern.startsWith("/mcp") || pattern.startsWith("/.well-known");
        }

        public boolean admin() {
            return pattern.startsWith("/admin") || pattern.startsWith("/api/admin");
        }

        @Override
        public String toString() {
            return method + " " + pattern;
        }
    }

    /** All of this project's addresses, in order; a mapping without a method counts as GET. */
    public static List<Address> all(ApplicationContext context) {
        return List.copyOf(handlers(context).keySet());
    }

    /** The addresses of {@link #all} with the methods that answer each: a page and data may share an address. */
    public static SortedMap<Address, List<HandlerMethod>> handlers(ApplicationContext context) {
        var found = new TreeMap<Address, List<HandlerMethod>>(Comparator.comparing(Address::pattern).thenComparing(Address::method));
        context.getBean("requestMappingHandlerMapping", RequestMappingHandlerMapping.class).getHandlerMethods()
                .forEach((mapping, handler) -> {
                    if (!handler.getBeanType().getName().startsWith("com.javaboard.")) {
                        return;
                    }
                    var methods = mapping.getMethodsCondition().getMethods();
                    for (var pattern : mapping.getPatternValues()) {
                        if (methods.isEmpty()) {
                            found.computeIfAbsent(new Address("GET", pattern), key -> new ArrayList<>()).add(handler);
                        }
                        for (RequestMethod method : methods) {
                            found.computeIfAbsent(new Address(method.name(), pattern), key -> new ArrayList<>()).add(handler);
                        }
                    }
                });
        return found;
    }

    /** The screens that open without choosing a thing first: GET, not an API, no path variable. */
    public static List<String> screens(ApplicationContext context, boolean admin) {
        return all(context).stream().filter(address -> address.method().equals("GET") && !address.api()
                && address.admin() == admin && !address.pattern().contains("{") && !address.pattern().contains("*"))
                .map(Address::pattern).toList();
    }
}
