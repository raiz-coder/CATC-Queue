package com.catc.queue.repository;

import com.catc.queue.entity.Account;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface AccountRepository extends JpaRepository<Account, String> {
  Optional<Account> findByEmail(String email);
  boolean existsByEmail(String email);
  long countByRole(String role);

  /** Accounts whose email, Student ID or Employee ID equals the given text (case-insensitive). */
  @Query("select a from Account a where lower(a.email)=lower(:i) or lower(a.sid)=lower(:i) or lower(a.empId)=lower(:i)")
  List<Account> findAllByIdent(@Param("i") String ident);
}
