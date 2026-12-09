package com.catc.queue.repository;

import com.catc.queue.entity.RequestRec;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RequestRepository extends JpaRepository<RequestRec, String> {
  boolean existsByRef(String ref);
  List<RequestRec> findByStudentId(String id);
  List<RequestRec> findByProfessorId(String id);
  void deleteByStudentIdOrProfessorId(String a, String b);

  /** Bookings that already occupy this professor's slot. */
  @Query("select r from RequestRec r where r.professorId=:pid and r.examDay=:d and r.examTime=:t and r.status in (:st)")
  List<RequestRec> findSlotConflicts(@Param("pid") String professorId, @Param("d") String day,
                                     @Param("t") String time, @Param("st") Collection<String> statuses);

  /** {professorId, average rating, number of ratings} for every rated professor. */
  @Query("select r.professorId, avg(r.rating), count(r.rating) from RequestRec r where r.rating is not null group by r.professorId")
  List<Object[]> ratingStats();

  /** {professorId, day, time} of every active booking from the given day on (used to grey out taken slots). */
  @Query("select r.professorId, r.examDay, r.examTime from RequestRec r where r.status in ('pending','confirmed','cancel_requested') and r.examDay >= :fromDay")
  List<Object[]> activeSlots(@Param("fromDay") String fromDay);
}
