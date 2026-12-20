package com.nyaysetu.backend.repository;

import com.nyaysetu.backend.model.Advocate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

@Repository
public interface AdvocateRepository extends JpaRepository<Advocate, Long> {

    @Query("""
            select distinct trim(a.specialization) from Advocate a
            where lower(a.state) = lower(:state) and lower(a.district) = lower(:district)
              and trim(a.specialization) <> ''
            order by trim(a.specialization)
            """)
    List<String> categories(@Param("state") String state, @Param("district") String district);

    @Query("""
            select a from Advocate a
            where lower(a.state) = lower(:state) and lower(a.district) = lower(:district)
              and (:category = '' or lower(trim(a.specialization)) = lower(:category))
            order by a.id
            """)
    Page<Advocate> search(@Param("state") String state, @Param("district") String district,
                          @Param("category") String category, Pageable pageable);
}
