package com.javaboard.config;

import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import com.javaboard.service.banner.SiteBanners;
import com.javaboard.service.linksummary.LinkOpens;
import com.javaboard.service.board.skin.GuestInquiryBoardSkin;
import com.javaboard.security.turnstile.AppHumanCheck;
import com.javaboard.security.turnstile.TurnstileGate;
import com.javaboard.service.member.connect.SocialConnectMails;
import com.javaboard.service.member.recovery.AccountRecoveryService;
import com.javaboard.service.member.verification.EmailVerificationService;
import com.javaboard.security.turnstile.TurnstilePlace;
import com.javaboard.service.acl.AclPermissionEvaluator;
import com.javaboard.security.AccountKind;
import com.javaboard.security.UnknownAddresses;
import com.javaboard.security.WebRateLimit;
import com.javaboard.security.SessionAccountGuard;
import com.javaboard.security.SignInForms;
import com.javaboard.security.SignedInAlreadyHandler;
import com.javaboard.security.SitePublicPages;
import com.javaboard.security.DatabaseAdminAuthorizationManager;
import com.javaboard.security.KeepSignedIn;
import com.javaboard.security.LoginAttemptLimiter;
import com.javaboard.security.MemberAuthorizationManager;
import com.javaboard.security.MessageAuthorizationManager;
import com.javaboard.security.ExpiredSignInFormHandler;
import com.javaboard.security.ExpiredAdminSessionHandler;
import com.javaboard.security.github.GithubFlows;
import com.javaboard.security.ProblemAccessDeniedHandler;
import com.javaboard.security.SecurityProblemWriter;
import com.javaboard.security.ProblemAuthenticationEntryPoint;
import com.javaboard.security.SecurityFailureAuditor;
import com.javaboard.security.ThrottledAuthenticationProvider;
import com.javaboard.security.otp.OtpPolicy;
import com.javaboard.security.password.MigratedPasswordEncoder;
import com.javaboard.security.password.MigratedPasswordHash;
import com.javaboard.security.password.MigratedPasswordUpgrade;
import com.javaboard.controller.board.BoardReadController;
import com.javaboard.controller.app.site.AppAttendanceController;
import com.javaboard.controller.app.board.AppEditorController;
import com.javaboard.controller.app.member.AppBioController;
import com.javaboard.controller.app.site.AppHomeController;
import com.javaboard.controller.app.board.AppInquiryController;
import com.javaboard.controller.app.board.AppMarketRelistController;
import com.javaboard.controller.app.site.AppDailyVoteController;
import com.javaboard.controller.app.site.AppMiniGameController;
import com.javaboard.controller.app.board.AppGiveawayController;
import com.javaboard.controller.app.board.AppPollController;
import com.javaboard.controller.app.point.AppPointPolicyController;
import com.javaboard.controller.app.board.AppPostWaitController;
import com.javaboard.controller.app.board.AppReportController;
import com.javaboard.controller.app.member.AppSignupFormController;
import com.javaboard.controller.app.site.AppSearchController;
import com.javaboard.controller.app.site.AppSiteNoticeController;
import com.javaboard.controller.app.member.AppSocialSignupController;
import com.javaboard.security.app.AppGate;
import com.javaboard.service.mcp.McpAddresses;
import com.javaboard.service.mcp.McpOAuthChallenge;
import com.javaboard.security.app.AppRateLimit;
import com.javaboard.security.app.AppHandoff;
import com.javaboard.security.app.AppTokenAuthentication;
import com.javaboard.security.restriction.SiteRestrictionFilter;
import com.javaboard.security.social.FormPostCallbackBridge;
import com.javaboard.security.social.SocialCalls;
import com.javaboard.security.social.SocialLoginHandler;
import com.javaboard.security.social.SocialProperties;
import com.javaboard.security.social.SocialProviders;
import com.javaboard.security.social.SocialRevokeToken;
import com.javaboard.security.social.SocialSession;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClient;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestRedirectFilter;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.client.web.OAuth2AuthorizedClientRepository;
import org.springframework.security.oauth2.client.web.OAuth2LoginAuthenticationFilter;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandlerImpl;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.header.HeaderWriterFilter;
import org.springframework.security.web.header.writers.CacheControlHeadersWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.MediaTypeRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@EnableConfigurationProperties(SocialProperties.class)
public class SecurityConfig {

    /**
     * The only outside frames a page may show: the video players the site writes itself, YouTube's and TikTok's for
     * videos in editor posts ({@code YoutubeNode}, {@code TiktokNode}) and comments, Instagram's for comments' video
     * links ({@code VideoLink}).
     */
    public static final String VIDEO_FRAMES = "https://www.youtube-nocookie.com https://www.tiktok.com https://www.instagram.com";

    public static final String CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'self'; style-src 'self'; "
            + "img-src 'self' data:; font-src 'self'; connect-src 'self'; frame-src 'self' " + VIDEO_FRAMES + "; "
            + "object-src 'none'; base-uri 'self'; form-action 'self'; frame-ancestors 'none'";

    /** GET of the visitor pages that features and site repositories open ({@link SitePublicPages}). */
    private static RequestMatcher sitePublicPages(PathPatternRequestMatcher.Builder paths, List<SitePublicPages> pages) {
        var matchers = pages.stream().flatMap(page -> page.paths().stream()).map(pattern -> {
            if (pattern == null || !pattern.startsWith("/")) {
                throw new IllegalStateException("A site public page pattern starts with '/': " + pattern);
            }
            return (RequestMatcher) paths.matcher(HttpMethod.GET, pattern);
        }).toList();
        return matchers.isEmpty() ? request -> false : new OrRequestMatcher(matchers);
    }

    /** {@code hasPermission(id, 'TYPE', 'PERMISSION')} in method security asks the member ACL. */
    @Bean
    static MethodSecurityExpressionHandler methodSecurityExpressionHandler(AclPermissionEvaluator permissionEvaluator) {
        var handler = new DefaultMethodSecurityExpressionHandler();
        handler.setPermissionEvaluator(permissionEvaluator);
        return handler;
    }

    /** bcrypt, which also checks moved members' old hashes (MigratedPasswordHash beans) until their first sign-in. */
    @Bean
    MigratedPasswordEncoder passwordEncoder(List<MigratedPasswordHash> migratedHashes) {
        return new MigratedPasswordEncoder(migratedHashes);
    }

    /** Password check behind the sign-in attempt limit; a moved member's old hash becomes bcrypt on success. */
    @Bean
    AuthenticationProvider authenticationProvider(UserDetailsService userDetailsService, PasswordEncoder passwordEncoder,
                                                  MigratedPasswordUpgrade passwordUpgrade,
                                                  LoginAttemptLimiter limiter, OtpPolicy otpPolicy) {
        var passwordCheck = new DaoAuthenticationProvider(userDetailsService);
        passwordCheck.setPasswordEncoder(passwordEncoder);
        passwordCheck.setUserDetailsPasswordService(passwordUpgrade);
        return new ThrottledAuthenticationProvider(passwordCheck, limiter, otpPolicy);
    }

    /**
     * The member app's API ({@code /api/v1/**}): no session, no cookies and so no CSRF token; each request signs in
     * with its own Bearer access token ({@link AppTokenAuthentication}). Reading boards is open (the member ACL
     * decides per board), the rest needs a signed-in member. Maintenance and the minimum app version are checked
     * first ({@link AppGate}); request limits per member or address after the token check ({@link AppRateLimit}). No HTTP Basic: passwords are sent only in request bodies (sign-in, sign-up, withdrawal).
     */
    @Bean
    @Order(0)
    SecurityFilterChain appSecurityFilterChain(HttpSecurity http, AppTokenAuthentication tokens, AppGate gate,
                                               ProblemAccessDeniedHandler deniedHandler, SecurityFailureAuditor auditor,
                                               UnknownAddresses unknownAddresses, AppRateLimit rateLimit, SiteRestrictionFilter restrictions)
            throws Exception {
        var auditedEntryPoint = tokens.unlessClosed(auditor.entryPoint(tokens.entryPoint()));
        return http
                .securityMatcher("/api/v1/**")
                .addFilterBefore(gate.filter(), SecurityContextHolderFilter.class)
                .addFilterAfter(tokens.filter(), SecurityContextHolderFilter.class)
                // What administrators closed for now (이용 제한): signing in, writing.
                .addFilterAfter(restrictions.filter(), HeaderWriterFilter.class)
                .addFilterBefore(rateLimit.filter(), AuthorizationFilter.class)
                .addFilterBefore(unknownAddresses.filter(), AuthorizationFilter.class)
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .csrf(csrf -> csrf.disable())
                // Sent with every small answer over a phone's connection: only the headers that do something for an app.
                // Frames are a page's matter, and no-store alone says the rest of the default cache headers.
                .headers(headers -> headers
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::disable)
                        .xssProtection(HeadersConfigurer.XXssConfig::disable)
                        .cacheControl(HeadersConfigurer.CacheControlConfig::disable)
                        .addHeaderWriter(new StaticHeadersWriter(HttpHeaders.CACHE_CONTROL, "no-store")))
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, AppGate.INFO, AppSignupFormController.PATH).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/auth/login", "/api/v1/auth/refresh", "/api/v1/auth/register",
                                "/api/v1/auth/social/exchange", AppSocialSignupController.WAITING, AppSocialSignupController.REGISTER,
                                AppSocialSignupController.LINK, "/api/v1/auth/find-username", "/api/v1/auth/find-password").permitAll()
                        .requestMatchers(HttpMethod.GET, AppReportController.READ_PATHS).authenticated()
                        .requestMatchers(HttpMethod.GET, AppPollController.FORM_PATH, AppGiveawayController.FORM_PATH, AppGiveawayController.LIMITS_PATH,
                                AppEditorController.PATH, AppInquiryController.PATH, AppMarketRelistController.PATH,
                                AppPostWaitController.PATH, AppPostWaitController.COST_PATH).authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/v1/boards", "/api/v1/boards/**", AppPointPolicyController.PATH,
                                AppBioController.MEMBER_PROFILE_PATH, AppSearchController.POPULAR_PATH, AppSearchController.PATH,
                                AppHomeController.PATH, AppHomeController.RECENT_PATH, AppAttendanceController.PATH, AppSiteNoticeController.BANNERS_PATH,
                                AppSiteNoticeController.POPUPS_PATH).permitAll()
                        .requestMatchers(HttpMethod.GET, AppMiniGameController.READ_PATHS).permitAll()
                        .requestMatchers(HttpMethod.GET, AppDailyVoteController.PHOTO_PATH).permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(auditedEntryPoint)
                        .accessDeniedHandler(auditor.accessDenied(deniedHandler)))
                .build();
    }

    /**
     * The MCP connector ({@code /mcp/**}) and its OAuth endpoints for AI apps: no session, no cookies, no CSRF token.
     * {@code /mcp/member} signs in each request with an AI app's Bearer token ({@link AppTokenAuthentication#mcpFilter});
     * the controllers decide the rest (switched on or not, request limits, a missing token). The page where a member
     * allows an AI app ({@code /oauth/authorize}) is a site page with its session and CSRF token.
     */
    @Bean
    @Order(-1)
    SecurityFilterChain mcpSecurityFilterChain(HttpSecurity http, AppTokenAuthentication tokens, McpAddresses addresses)
            throws Exception {
        return http
                .securityMatcher("/mcp/**", McpAddresses.TOKEN, McpAddresses.REGISTER,
                        McpAddresses.PROTECTED_RESOURCE, McpAddresses.PROTECTED_RESOURCE + "/**",
                        McpAddresses.AUTHORIZATION_SERVER, McpAddresses.AUTHORIZATION_SERVER + "/**")
                .addFilterAfter(tokens.mcpFilter(request -> McpOAuthChallenge.of(addresses, request, "invalid_token"),
                        request -> !McpAddresses.MEMBER_PATH.equals(request.getRequestURI().substring(
                                request.getContextPath().length()))), SecurityContextHolderFilter.class)
                .sessionManagement(sessions -> sessions.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(cache -> cache.disable())
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .httpBasic(AbstractHttpConfigurer::disable)
                .build();
    }

    @Bean
    @Order(1)
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, ProblemAuthenticationEntryPoint entryPoint,
                                              ProblemAccessDeniedHandler deniedHandler, SecurityProblemWriter problemWriter,
                                              DatabaseAdminAuthorizationManager adminAuthorization,
                                              SecurityFailureAuditor auditor, SessionAccountGuard sessionAccountGuard,
                                              UnknownAddresses unknownAddresses, WebRateLimit webRateLimit,
                                              SiteRestrictionFilter restrictions)
            throws Exception {
        var auditedEntryPoint = auditor.entryPoint(entryPoint);
        return http
                .securityMatcher("/api/**")
                .addFilterAfter(sessionAccountGuard.filter(), SecurityContextHolderFilter.class)
                .addFilterAfter(restrictions.filter(), HeaderWriterFilter.class)
                // The site's request limit, by account once signed in (the admin API is not counted).
                .addFilterBefore(webRateLimit.filter(), AuthorizationFilter.class)
                // A visitor not signed in asking for an address no page has gets 404, counted per address.
                .addFilterBefore(unknownAddresses.filter(), AuthorizationFilter.class)
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers("/api/admin/**").access(adminAuthorization)
                        .anyRequest().authenticated())
                .csrf(csrf -> csrf.spa())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(auditedEntryPoint)
                        // An admin screen saving after its sign-in ran out is told so (still logged as refused).
                        .accessDeniedHandler(auditor.accessDenied(new ExpiredAdminSessionHandler(
                                PathPatternRequestMatcher.withDefaults().matcher("/api/admin/**"), problemWriter,
                                deniedHandler))))
                // The admin API serves the admin screens only: their sign-in session and CSRF token, never a password
                // sent with each request (HTTP Basic has no OTP step).
                .httpBasic(AbstractHttpConfigurer::disable)
                .build();
    }

    /**
     * The admin area ({@code /admin/**}): its own sign-in page {@code /admin/login} for administrators only, its own
     * logout, and every page behind the per-request administrator check. Members and SNS sign-in never appear here.
     */
    @Bean
    @Order(2)
    SecurityFilterChain adminSecurityFilterChain(HttpSecurity http, DatabaseAdminAuthorizationManager adminAuthorization,
                                                 SecurityFailureAuditor auditor, SessionAccountGuard sessionAccountGuard,
                                                 SignInForms signInForms, TurnstileGate turnstile,
                                                 UnknownAddresses unknownAddresses)
            throws Exception {
        var paths = PathPatternRequestMatcher.withDefaults();
        // Served from src/main/resources/static, also under their content-hashed names (admin-<md5>.css).
        RequestMatcher adminAssets = paths.matcher(HttpMethod.GET, "/admin/*-ui/**");
        // The admin stylesheet holds no data; the sign-in page needs it before anyone is signed in.
        RequestMatcher adminStyles = paths.matcher(HttpMethod.GET, "/admin/common-ui/admin*.css");
        // Requests that are not pages get 401.
        var auditedUnauthorized = auditor.entryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED));
        return http
                .securityMatcher("/admin/**")
                .addFilterAfter(sessionAccountGuard.filter(), SecurityContextHolderFilter.class)
                // A visitor not signed in asking for an address no page has gets 404, counted per address.
                .addFilterBefore(unknownAddresses.filter(), AuthorizationFilter.class)
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        // The sign-in page with any query (?error=true, ?logout); the form login only opens exact URLs.
                        .requestMatchers(HttpMethod.GET, AccountKind.ADMINISTRATOR.loginPage()).permitAll()
                        // The OTP step after the password: the browser is not signed in yet (OtpSignIn).
                        .requestMatchers(AccountKind.ADMINISTRATOR.otpPage(), AccountKind.ADMINISTRATOR.otpSetupPage()).permitAll()
                        // Its GitHub way (GithubFlows): leaving from that step, and coming back from GitHub.
                        .requestMatchers(HttpMethod.POST, GithubFlows.START).permitAll()
                        .requestMatchers(HttpMethod.GET, GithubFlows.CALLBACK).permitAll()
                        .requestMatchers(adminStyles).permitAll()
                        // Page scripts and styles hold no data: any signed-in user may load them, without the
                        // per-request administrator lookup below.
                        .requestMatchers(adminAssets).authenticated()
                        .anyRequest().access(adminAuthorization))
                .csrf(csrf -> csrf.spa())
                .headers(pageHeaders(request -> false, adminAssets))
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(signInForms.loginPage(AccountKind.ADMINISTRATOR), htmlRequests())
                        .defaultAuthenticationEntryPointFor(auditedUnauthorized, AnyRequestMatcher.INSTANCE)
                        .accessDeniedHandler(auditor.accessDenied(new SignedInAlreadyHandler(AccountKind.ADMINISTRATOR,
                                // The sign-in ran out, or a member signed in on this browser: to the sign-in page.
                                signInForms.notAdministrator(htmlRequests(), new AccessDeniedHandlerImpl())))))
                // Cloudflare Turnstile on the admin sign-in form, when administrators chose it.
                .addFilterBefore(turnstile.loginFilter(TurnstilePlace.ADMIN_LOGIN, AccountKind.ADMINISTRATOR.loginPage()),
                        UsernamePasswordAuthenticationFilter.class)
                .formLogin(signInForms.form(AccountKind.ADMINISTRATOR))
                .logout(signInForms.logout(AccountKind.ADMINISTRATOR))
                // Administrators sign in on the form only (with OTP), never with a password on each request.
                .httpBasic(AbstractHttpConfigurer::disable)
                .build();
    }

    /**
     * The site: public pages, sign-up and SNS sign-in, and the member pages ({@code /my/**}) and messages ({@code /messages/**}). Its sign-in page
     * {@code /login} is for members only.
     */
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityFailureAuditor auditor,
                                            SessionAccountGuard sessionAccountGuard,
                                            MemberAuthorizationManager memberAuthorization,
                                            MessageAuthorizationManager messageAuthorization, SocialProviders socialProviders,
                                            SocialCalls socialCalls,
                                            SocialLoginHandler socialLoginHandler, SignInForms signInForms,
                                            KeepSignedIn keepSignedIn,
                                            TurnstileGate turnstile, UnknownAddresses unknownAddresses,
                                            WebRateLimit webRateLimit, SiteRestrictionFilter restrictions,
                                            List<SitePublicPages> sitePublicPages)
            throws Exception {
        var paths = PathPatternRequestMatcher.withDefaults();
        RequestMatcher sitePublic = sitePublicPages(paths, sitePublicPages);
        // The member's own page: signed-in members only.
        RequestMatcher memberPages = paths.matcher("/my/**");
        // Notifications: every signed-in account (administrators write posts and comments too, user decision 2027-01-01).
        RequestMatcher notificationPages = paths.matcher("/notifications/**");
        // Messages (opened in a popup window): members and administrators, not the top administrator.
        RequestMatcher messagePages = paths.matcher("/messages/**");
        // Styles and scripts of the public pages (login, sign-up, member pages); they hold no data.
        RequestMatcher siteAssets = paths.matcher(HttpMethod.GET, "/site-ui/**");
        // Banner, popup, member level and site icon images (named once, cached for a year) and banner clicks are for every visitor.
        RequestMatcher bannerImages = new OrRequestMatcher(paths.matcher(HttpMethod.GET, "/site-images/*"),
                paths.matcher(HttpMethod.GET, "/popup-images/*"), paths.matcher(HttpMethod.GET, "/level-icons/*"),
                paths.matcher(HttpMethod.GET, "/site-icons/*"));
        // Popup notices: link clicks, and what the browser reports it showed, hid or followed a link of; with them
        // the banners the browser showed (/go/seen), a link it opened (/go/link) and a post page fetched ahead of the click that is shown now. The reports only add to counts (nothing of an account), so they
        // take no CSRF token.
        RequestMatcher popupReports = new OrRequestMatcher(paths.matcher(HttpMethod.POST, "/popups/*/seen"),
                paths.matcher(HttpMethod.POST, "/popups/*/clicked"), paths.matcher(HttpMethod.POST, "/popups/*/hidden"),
                paths.matcher(HttpMethod.POST, SiteBanners.SEEN_PATH), paths.matcher(HttpMethod.POST, LinkOpens.PATH),
                paths.matcher(HttpMethod.POST, BoardReadController.SEEN_PATH));
        RequestMatcher popups = new OrRequestMatcher(paths.matcher(HttpMethod.GET, "/popups/*/click"), popupReports);
        // Writing on boards (form pages and every board POST) is for signed-in accounts, administrators included;
        // reading is open and decided per board by the member ACL (BoardAccess).
        RequestMatcher boardWriting = new OrRequestMatcher(paths.matcher(HttpMethod.GET, "/boards/*/write/**"),
                paths.matcher(HttpMethod.GET, "/boards/*/*/reply"), paths.matcher(HttpMethod.GET, "/boards/*/*/edit"),
                paths.matcher(HttpMethod.GET, "/boards/*/*/relist"),
                paths.matcher(HttpMethod.GET, "/boards/*/*/report"), paths.matcher(HttpMethod.GET, "/boards/*/*/comments/*/report"),
                paths.matcher(HttpMethod.GET, "/boards/*/*/poll/**"), paths.matcher(HttpMethod.GET, "/boards/*/*/giveaway/**"),
                paths.matcher(HttpMethod.GET, "/boards/*/reports"), paths.matcher(HttpMethod.GET, "/boards/*/waiting"),
                paths.matcher(HttpMethod.POST, "/boards/**"));
        RequestMatcher signInFirst = new OrRequestMatcher(memberPages, notificationPages, messagePages, boardWriting);
        // Requests that are not pages get 401. The site takes no password on a request (HTTP Basic): members sign in
        // on the form, where the bot check and the member-side rules apply.
        var auditedUnauthorized = auditor.entryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED));
        return http
                // Sessions end once the account's password changes (see SessionAccountGuard).
                .addFilterAfter(sessionAccountGuard.filter(), SecurityContextHolderFilter.class)
                // What administrators closed for now (이용 제한): signing in, writing. Before the sign-in filters.
                .addFilterAfter(restrictions.filter(), HeaderWriterFilter.class)
                // The site's request limit, by account once signed in (files are not counted).
                .addFilterBefore(webRateLimit.filter(), AuthorizationFilter.class)
                // A visitor not signed in asking for an address no page has gets 404, counted per address.
                .addFilterBefore(unknownAddresses.filter(), AuthorizationFilter.class)
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/login").permitAll()
                        .requestMatchers(siteAssets).permitAll()
                        .requestMatchers(bannerImages).permitAll()
                        .requestMatchers(HttpMethod.GET, "/go/*").permitAll()
                        .requestMatchers(popups).permitAll()
                        .requestMatchers("/register").permitAll()
                        .requestMatchers("/find-id", "/find-password", AccountRecoveryService.RESET_PATH).permitAll()
                        // So is the mailed link to connect another SNS account.
                        .requestMatchers(SocialConnectMails.PATH).permitAll()
                        // The mailed verification link is the proof; the member may not be signed in.
                        .requestMatchers(EmailVerificationService.PATH).permitAll()
                        // Finishing an SNS sign-in (sign-up details, link to the account with the same email): they
                        // need the SNS account waiting in the session, see SocialSignupController.
                        .requestMatchers(SocialLoginHandler.SIGNUP_PAGE, SocialLoginHandler.MEMBER_PAGE, SocialLoginHandler.LINK_PAGE, "/login/social/cancel").permitAll()
                        // The member app's SNS sign-in starts here in its browser (AppHandoff).
                        .requestMatchers(HttpMethod.GET, AppHandoff.START + "*", AppHandoff.START + "*/link").permitAll()
                        .requestMatchers(HttpMethod.POST, AppHandoff.START + "*/link").permitAll()
                        .requestMatchers(HttpMethod.GET, "/").permitAll()
                        // A marketing mailing's page and its 수신거부 button: the sealed token is the proof.
                        .requestMatchers(com.javaboard.controller.marketing.MarketingPageController.PATHS).permitAll()
                        // An AI app asking a member to allow it: the page sends a visitor to sign in and back.
                        .requestMatchers(HttpMethod.GET, McpAddresses.AUTHORIZE).permitAll()
                        // The Cloudflare Turnstile check (TurnstileGate), before anything else.
                        .requestMatchers(TurnstileGate.CHALLENGE, AppHumanCheck.PAGE).permitAll()
                        // Members only: administrators manage their account in the admin area.
                        // One's own points: administrator accounts earn and spend them like members.
                        .requestMatchers(HttpMethod.GET, "/my/points").authenticated()
                        // Member rankings: signed-in accounts only (user decision); visitors see the shortcut and sign in first.
                        .requestMatchers(HttpMethod.GET, com.javaboard.controller.ranking.RankingController.PATH).authenticated()
                        .requestMatchers(memberPages).access(memberAuthorization)
                        .requestMatchers(notificationPages).authenticated()
                        .requestMatchers(messagePages).access(messageAuthorization)
                        // A 상담 문의 board's form: visitors write there too (GuestInquiryController checks the skin
                        // and the board's WRITE permission).
                        .requestMatchers("/boards/*/" + GuestInquiryBoardSkin.FORM).permitAll()
                        // ...and find, change or delete their own questions with the contact and password they gave.
                        .requestMatchers("/boards/*/" + GuestInquiryBoardSkin.FORM + "/mine",
                                "/boards/*/" + GuestInquiryBoardSkin.FORM + "/mine/**").permitAll()
                        .requestMatchers(boardWriting).authenticated()
                        .requestMatchers(HttpMethod.GET, "/boards/**").permitAll()
                        // Visitor pages of the features and of a site repository (SitePublicPages: search, attendance,
                        // mini games, policies, robots.txt, ...), after every rule above.
                        .requestMatchers(sitePublic).permitAll()
                        .anyRequest().authenticated())
                .csrf(csrf -> csrf.spa().ignoringRequestMatchers(popupReports))
                .headers(pageHeaders(request -> false, new OrRequestMatcher(siteAssets, bannerImages)))
                .exceptionHandling(exceptions -> exceptions
                        .defaultAuthenticationEntryPointFor(signInForms.loginPage(AccountKind.MEMBER),
                                new AndRequestMatcher(signInFirst, htmlRequests()))
                        .defaultAuthenticationEntryPointFor(auditedUnauthorized, new NegatedRequestMatcher(htmlRequests()))
                        // Other pages (the rankings, a site repository's own) lead to the login form and back too.
                        .defaultAuthenticationEntryPointFor(signInForms.askToSignIn(), htmlRequests())
                        .accessDeniedHandler(auditor.accessDenied(new ExpiredSignInFormHandler(
                                AccountKind.MEMBER.loginPage(), htmlRequests(),
                                new SignedInAlreadyHandler(AccountKind.MEMBER, new AccessDeniedHandlerImpl())))))
                // Cloudflare Turnstile on the member sign-in form, when administrators chose it.
                .addFilterBefore(turnstile.loginFilter(TurnstilePlace.LOGIN, AccountKind.MEMBER.loginPage()),
                        UsernamePasswordAuthenticationFilter.class)
                .formLogin(signInForms.form(AccountKind.MEMBER))
                .logout(signInForms.logout(AccountKind.MEMBER))
                // SNS sign-in: /oauth2/authorization/<id> sends the browser to the provider, which sends it back to
                // /login/oauth2/code/<id>. Only configured providers exist (SocialProviders). Access tokens are not
                // kept: the provider is only asked who signed in. Its own sign-in lasts for the request alone and never
                // replaces a member's in the session (SocialLoginHandler signs the member in).
                .oauth2Login(oauth -> oauth
                        .withObjectPostProcessor(forTheRequestAlone())
                        .loginPage(AccountKind.MEMBER.loginPage())
                        .clientRegistrationRepository(socialProviders)
                        .authorizedClientRepository(new NoStoredClients())
                        .authorizationEndpoint(authorization -> authorization
                                .authorizationRequestResolver(authorizationRequests(socialProviders, keepSignedIn)))
                        .tokenEndpoint(token -> token.accessTokenResponseClient(socialCalls.tokens()))
                        .userInfoEndpoint(user -> user.userService(socialCalls.users())
                                .oidcUserService(socialCalls.oidcUsers()))
                        .successHandler(socialLoginHandler)
                        .failureHandler(auditor.formLogin(AccountKind.MEMBER.loginPage(), socialLoginHandler)))
                .addFilterBefore(new FormPostCallbackBridge(socialProviders), CsrfFilter.class)
                .httpBasic(AbstractHttpConfigurer::disable)
                .build();
    }

    /**
     * Security headers of the page chains. Only this app's own scripts and styles may run on its pages, so a stray
     * injected tag cannot load or execute anything ({@code withoutCsp}: pages left out). Pages and data stay uncached;
     * {@code staticFiles} keep the long cache set by the resource handler (their URLs change with their content).
     */
    private static Customizer<HeadersConfigurer<HttpSecurity>> pageHeaders(RequestMatcher withoutCsp,
                                                                           RequestMatcher staticFiles) {
        return headers -> headers
                .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(new NegatedRequestMatcher(withoutCsp),
                        new PageContentSecurityPolicy()))
                .cacheControl(cache -> cache.disable())
                .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(new NegatedRequestMatcher(staticFiles),
                        new CacheControlHeadersWriter()));
    }

    /** Requests from a browser asking for a page, which are sent to a login page rather than answered 401. */
    private static RequestMatcher htmlRequests() {
        var html = new MediaTypeRequestMatcher(MediaType.TEXT_HTML);
        html.setIgnoredMediaTypes(Set.of(MediaType.ALL));
        return html;
    }

    /** Set on the filter itself: the configurer's own setting is overridden by the chain's repository, the session. */
    private static ObjectPostProcessor<OAuth2LoginAuthenticationFilter> forTheRequestAlone() {
        return new ObjectPostProcessor<>() {
            @Override
            public <O extends OAuth2LoginAuthenticationFilter> O postProcess(O filter) {
                filter.setSecurityContextRepository(new RequestAttributeSecurityContextRepository());
                return filter;
            }
        };
    }

    /**
     * Authorization requests with each provider's extra parameters (Apple's {@code response_mode=form_post}). A provider
     * that is not configured gets no request: the address is then like any other unknown page instead of a 500. "로그인 유지"
     * ticked on the login page comes with the start of the sign-in ({@link KeepSignedIn#onSocialStart}),
     * and so does that it was the sign-up page's button ({@link SocialSession#startJoin}). To link an account or confirm
     * who the member is, the provider is told to ask for the sign-in again ({@link SocialSession#asksAgain}).
     */
    private static OAuth2AuthorizationRequestResolver authorizationRequests(SocialProviders providers,
                                                                             KeepSignedIn keepSignedIn) {
        var resolver = new DefaultOAuth2AuthorizationRequestResolver(providers,
                OAuth2AuthorizationRequestRedirectFilter.DEFAULT_AUTHORIZATION_REQUEST_BASE_URI);
        resolver.setAuthorizationRequestCustomizer(request -> request.attributes(attributes -> {
            var registrationId = (String) attributes.get(OAuth2ParameterNames.REGISTRATION_ID);
            providers.find(registrationId).ifPresent(provider -> request.additionalParameters(parameters ->
                    parameters.putAll(provider.authorizationParameters())));
        }));
        return new OAuth2AuthorizationRequestResolver() {
            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request) {
                try {
                    var start = resolver.resolve(request);
                    if (start != null) {
                        keepSignedIn.onSocialStart(request);
                        SocialSession.startJoin(request);
                        SocialSession.startConnect(request);
                        return askingAgain(request, start);
                    }
                    return null;
                } catch (IllegalArgumentException unknownProvider) {
                    return null;
                }
            }

            private OAuth2AuthorizationRequest askingAgain(HttpServletRequest request, OAuth2AuthorizationRequest start) {
                String id = start.getAttribute(OAuth2ParameterNames.REGISTRATION_ID);
                var again = SocialSession.asksAgain(request, id)
                        ? providers.find(id).orElseThrow().signInAgainParameters() : Map.<String, Object>of();
                return again.isEmpty() ? start : OAuth2AuthorizationRequest.from(start)
                        .additionalParameters(parameters -> parameters.putAll(again)).build();
            }

            @Override
            public OAuth2AuthorizationRequest resolve(HttpServletRequest request, String clientRegistrationId) {
                try {
                    return resolver.resolve(request, clientRegistrationId);
                } catch (IllegalArgumentException unknownProvider) {
                    return null;
                }
            }
        };
    }

    /** Keeps no access tokens: the site only needs to know who signed in ({@link SocialRevokeToken} for what ends it). */
    private static final class NoStoredClients implements OAuth2AuthorizedClientRepository {

        @Override
        public <T extends OAuth2AuthorizedClient> T loadAuthorizedClient(String clientRegistrationId,
                Authentication principal, HttpServletRequest request) {
            return null;
        }

        @Override
        public void saveAuthorizedClient(OAuth2AuthorizedClient authorizedClient, Authentication principal,
                                         HttpServletRequest request, HttpServletResponse response) {
            SocialRevokeToken.hold(request, authorizedClient);
        }

        @Override
        public void removeAuthorizedClient(String clientRegistrationId, Authentication principal,
                                           HttpServletRequest request, HttpServletResponse response) {
            // Nothing kept.
        }
    }
}
