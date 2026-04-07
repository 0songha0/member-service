package com.membership.member.domain.repository;

import com.membership.member.domain.entity.Member;
import com.membership.member.domain.enums.MemberStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MemberRepository extends JpaRepository<Member, Long> {
    Optional<Member> findByEmail(String email);

    boolean existsByEmail(String email);

    boolean existsByNickname(String nickname);

    /**
     * 탈퇴 후 일정 기간 경과한 회원 조회
     * @param status WITHDRAWN
     * @param withdrawnBefore 기준 시각 (예: 30일 전)
     * @return 파기 대상 회원 목록
     */
    List<Member> findByStatusAndWithdrawnAtBefore(MemberStatus status, LocalDateTime withdrawnBefore);
}
