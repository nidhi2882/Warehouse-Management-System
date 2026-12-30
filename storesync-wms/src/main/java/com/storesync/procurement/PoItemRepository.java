package com.storesync.procurement;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface PoItemRepository extends JpaRepository<PoItem, Long> {

    List<PoItem> findByPoIdOrderByIdAsc(Long poId);

    void deleteByPoId(Long poId);
}
