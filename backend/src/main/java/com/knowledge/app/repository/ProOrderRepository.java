package com.knowledge.app.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.knowledge.app.model.entity.ProOrder;

import jakarta.persistence.LockModeType;

public interface ProOrderRepository extends JpaRepository<ProOrder, Long> {

    List<ProOrder> findByUserIdOrderByIdDesc(Long userId);

    /** Khoá dòng khi xử lý kết quả thanh toán, tránh cộng hạn Pro 2 lần (return và IPN đến cùng lúc). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<ProOrder> findByTxnRef(String txnRef);
}
