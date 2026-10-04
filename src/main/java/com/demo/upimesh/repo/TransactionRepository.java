package com.demo.upimesh.repo;

import com.demo.upimesh.model.PaymentTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TransactionRepository extends JpaRepository<PaymentTransaction, Long> {
    List<PaymentTransaction> findTop20ByOrderBySettledAtDesc();
}
