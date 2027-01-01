package com.javaboard.domain.security;

import jakarta.persistence.Enumerated;
import jakarta.persistence.EnumType;
import com.javaboard.domain.member.User;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "admin_users")
public class AdminUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "admin_role", nullable = false, length = 30)
    private AdminRole adminRole = AdminRole.ADMIN;

    @Column(name = "is_active", nullable = false)
    private Boolean isActive = true;

    /** Signs in without OTP even while every administrator must use it ({@code security.admin_otp_required}). */
    @Column(name = "otp_exempt", nullable = false)
    private Boolean otpExempt = false;

    /** A member made an administrator (removing the role leaves the member), not an account registered as one. */
    @Column(name = "appointed", nullable = false)
    private Boolean appointed = false;

    /** Trusted by a super administrator to give other administrators menu permissions, up to their own. */
    @Column(name = "menu_granter", nullable = false)
    private Boolean menuGranter = false;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected AdminUser() {
    }

    public AdminUser(User user, AdminRole adminRole) {
        this.user = user;
        this.adminRole = adminRole;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (this.createdAt == null) {
            this.createdAt = now;
        }
        if (this.updatedAt == null) {
            this.updatedAt = now;
        }
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public AdminRole getAdminRole() { return adminRole; }
    public Boolean getIsActive() { return isActive; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setAdminRole(AdminRole adminRole) { this.adminRole = adminRole; }
    public void setIsActive(Boolean isActive) { this.isActive = isActive; }
    public boolean isOtpExempt() { return Boolean.TRUE.equals(otpExempt); }
    public void setOtpExempt(boolean otpExempt) { this.otpExempt = otpExempt; }
    public boolean isMenuGranter() { return Boolean.TRUE.equals(menuGranter); }
    public void setMenuGranter(boolean menuGranter) { this.menuGranter = menuGranter; }
    public boolean isAppointed() { return Boolean.TRUE.equals(appointed); }

    /** Whether the account acts as a member on the site: an active role that is also a member, or a dismissed appointee. */
    public boolean memberSide() {
        return Boolean.TRUE.equals(isActive) ? adminRole.alsoMember() : isAppointed();
    }

    /** Whether administrators give the account points: every one in use, the top administrator too (it earns them like a member). */
    public boolean takesPoints() {
        return Boolean.TRUE.equals(isActive) || memberSide();
    }

    /**
     * Whether the member admin screens manage the account like any member: only a dismissed appointee. Active
     * administrators are managed on the administrator screen (so an administrator with the member menu cannot block
     * another), and a removed registered administrator stays out of the member lists.
     */
    public boolean managedAsMember() {
        return !Boolean.TRUE.equals(isActive) && isAppointed();
    }
    public void setAppointed(boolean appointed) { this.appointed = appointed; }
}
