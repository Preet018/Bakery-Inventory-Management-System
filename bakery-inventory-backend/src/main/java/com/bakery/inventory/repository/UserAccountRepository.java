package com.bakery.inventory.repository;

import com.bakery.inventory.entity.UserAccount;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserAccountRepository extends JpaRepository<UserAccount, Integer> {
    @EntityGraph(attributePaths = {"role"})
    Optional<UserAccount> findByUsername(String username);

    @EntityGraph(attributePaths = {"role"})
    Optional<UserAccount> findByEmail(String email);

    @Override
    @EntityGraph(attributePaths = {"role"})
    List<UserAccount> findAll();

    @EntityGraph(attributePaths = {"role"})
    List<UserAccount> findAllByRole_Name(String roleName);

    @EntityGraph(attributePaths = {"role"})
    Page<UserAccount> findAllByRole_Name(String roleName, Pageable pageable);

    long countByRole_Name(String roleName);

    long countByRole_NameAndIsActiveTrue(String roleName);
}