package com.membership.auth.domain.repository;

import com.membership.auth.domain.entity.LoginHistory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LoginHistoryRepository extends JpaRepository<LoginHistory, Long> {
    Page<LoginHistory> findByMemberIdOrderByCreatedAtDesc(Long memberId, Pageable pageable);
}
