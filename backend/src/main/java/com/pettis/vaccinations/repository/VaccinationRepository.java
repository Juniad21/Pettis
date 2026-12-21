// Finds vaccinations by owner and due date.
// Feature: Vaccinations and reminders.
package com.pettis.vaccinations.repository;

import com.pettis.auth.model.User;
import com.pettis.vaccinations.model.Vaccination;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface VaccinationRepository extends JpaRepository<Vaccination, Long> {

    /** All records of the owner's pets, newest dose first. */
    @Query("select v from Vaccination v join fetch v.pet p where p.owner = :owner"
            + " order by v.vaccinatedOn desc, v.id desc")
    List<Vaccination> findForOwner(@Param("owner") User owner);

    /** Records of one pet (the caller has already checked the pet belongs to the owner). */
    @Query("select v from Vaccination v join fetch v.pet p where p.owner = :owner and p.id = :petId"
            + " order by v.vaccinatedOn desc, v.id desc")
    List<Vaccination> findForOwnerAndPet(@Param("owner") User owner, @Param("petId") Long petId);

    @Query("select v from Vaccination v join fetch v.pet p where v.id = :id and p.owner = :owner")
    Optional<Vaccination> findByIdAndOwner(@Param("id") Long id, @Param("owner") User owner);

    @Query("select v from Vaccination v join fetch v.pet p where p.owner = :owner"
            + " and v.nextDueOn >= :today order by v.nextDueOn asc, v.id asc")
    List<Vaccination> findUpcomingForOwner(@Param("owner") User owner, @Param("today") LocalDate today,
                                           Pageable pageable);

    /** Scheduler candidates: reminders on, due within the window, not yet emailed for this due date. */
    @Query("select v from Vaccination v join fetch v.pet p join fetch p.owner o"
            + " where v.reminderEnabled = true and v.nextDueOn between :today and :until"
            + " and (v.lastReminderFor is null or v.lastReminderFor <> v.nextDueOn)"
            + " order by v.nextDueOn asc")
    List<Vaccination> findDueForReminders(@Param("today") LocalDate today, @Param("until") LocalDate until);

    /** Same as findDueForReminders but limited to one owner (manual "run now" button). */
    @Query("select v from Vaccination v join fetch v.pet p join fetch p.owner o"
            + " where o = :owner and v.reminderEnabled = true and v.nextDueOn between :today and :until"
            + " and (v.lastReminderFor is null or v.lastReminderFor <> v.nextDueOn)"
            + " order by v.nextDueOn asc")
    List<Vaccination> findDueForRemindersByOwner(@Param("owner") User owner, @Param("today") LocalDate today,
                                                 @Param("until") LocalDate until);
}
