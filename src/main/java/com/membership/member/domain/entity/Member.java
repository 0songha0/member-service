package com.membership.member.domain.entity;

import com.membership.common.model.BaseEntity;
import com.membership.member.domain.enums.MemberRole;
import com.membership.member.domain.enums.MemberStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

@Entity
@Table(name = "member")
public class Member extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(nullable = false, unique = true, length = 50)
    private String nickname;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberRole role = MemberRole.USER;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MemberStatus status = MemberStatus.ACTIVE;

    @Column(name = "locked_until")
    private LocalDateTime lockedUntil;

    @Column(name = "last_login_at")
    private LocalDateTime lastLoginAt;

    @Column(name = "withdrawn_at")
    private LocalDateTime withdrawnAt;

    @OneToOne(mappedBy = "member", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    private MemberPrivacy privacy;

    public Member() {
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getNickname() {
        return nickname;
    }

    public void setNickname(String nickname) {
        this.nickname = nickname;
    }

    public MemberRole getRole() {
        return role;
    }

    public void setRole(MemberRole role) {
        this.role = role;
    }

    /** 운영 API 역할 변경 처리용 */
    public void changeRole(MemberRole newRole) {
        this.role = newRole;
    }

    public MemberStatus getStatus() {
        return status;
    }

    public void setStatus(MemberStatus status) {
        this.status = status;
    }

    public LocalDateTime getLockedUntil() {
        return lockedUntil;
    }

    public void setLockedUntil(LocalDateTime lockedUntil) {
        this.lockedUntil = lockedUntil;
    }

    /** LOCKED -> ACTIVE 전환 처리용 */
    public void unlock() {
        if (this.status != MemberStatus.LOCKED) {
            throw new IllegalStateException("Only LOCKED members can be unlocked");
        }
        this.status = MemberStatus.ACTIVE;
        this.lockedUntil = null;
    }

    /**
     * 개인정보 파기 시 회원 정보 익명화
     * 감사 로그 추적을 위해 member 행은 유지하되, 개인정보는 삭제
     */
    public void anonymize() {
        this.email = "deleted_" + this.id + "@deleted.local";
        this.nickname = "탈퇴회원_" + this.id;
        this.passwordHash = "DELETED";
        // status는 WITHDRAWN 상태 유지 (이미 탈퇴 상태)
    }

    public LocalDateTime getLastLoginAt() {
        return lastLoginAt;
    }

    public void setLastLoginAt(LocalDateTime lastLoginAt) {
        this.lastLoginAt = lastLoginAt;
    }

    public LocalDateTime getWithdrawnAt() {
        return withdrawnAt;
    }

    public void setWithdrawnAt(LocalDateTime withdrawnAt) {
        this.withdrawnAt = withdrawnAt;
    }

    public MemberPrivacy getPrivacy() {
        return privacy;
    }

    public void setPrivacy(MemberPrivacy privacy) {
        this.privacy = privacy;
        // 양방향 1:1 연관관계 동기화 처리
        if (privacy != null && privacy.getMember() != this) {
            privacy.setMember(this);
        }
    }
}
