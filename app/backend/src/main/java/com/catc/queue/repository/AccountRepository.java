package com.catc.queue.repository;
import com.catc.queue.entity.Account;
import java.time.Instant;
import java.util.Optional;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
public interface AccountRepository extends JpaRepository<Account,String> {
  Optional<Account> findByEmail(String email);
  boolean existsByEmail(String email);
  /** Records that the user just logged in / is active. Updates one column only. */
  @Modifying @Transactional
  @Query("update Account a set a.lastSeen=:t where a.id=:id")
  int touch(@Param("id") String id,@Param("t") Instant t);
  boolean existsBySidIgnoreCase(String sid);
  boolean existsByEmpIdIgnoreCase(String empId);
  @Query("select a from Account a where a.email=lower(:i) or lower(a.sid)=lower(:i) or lower(a.empId)=lower(:i)")
  Optional<Account> findByIdent(@Param("i") String ident);
}
