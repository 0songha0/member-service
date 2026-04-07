package com.membership.member.domain.repository;

import com.membership.member.domain.entity.MemberPrivacy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface MemberPrivacyRepository extends JpaRepository<MemberPrivacy, Long> {

    /**
     * 전화번호 해시로 회원 개인정보 조회
     * 중복 가입 방지용
     */
    Optional<MemberPrivacy> findByPhoneHash(String phoneHash);

    /**
     * 전화번호 해시 존재 여부 확인
     */
    boolean existsByPhoneHash(String phoneHash);
}
