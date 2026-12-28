// Messages of a consultation.
// Feature: Tele-Vet.
package com.pettis.televet.repository;

import com.pettis.televet.model.ConsultationMessage;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ConsultationMessageRepository extends JpaRepository<ConsultationMessage, Long> {

    /** Messages after afterId (0 for all), oldest first. */
    @Query("select m from ConsultationMessage m join fetch m.sender"
            + " where m.consultation.id = :cid and m.id > :afterId order by m.id asc")
    List<ConsultationMessage> findAfter(@Param("cid") Long consultationId, @Param("afterId") Long afterId,
                                        Pageable pageable);

    @Query("select coalesce(max(m.id), 0L) from ConsultationMessage m where m.consultation.id = :cid")
    Long findMaxId(@Param("cid") Long consultationId);

    /**
     * Unread counts for the viewer in several consultations: messages from the other side newer than the viewer's
     * own read marker. Rows are [consultationId, count].
     */
    @Query("select c.id, count(m) from ConsultationMessage m join m.consultation c"
            + " where c.id in :ids and m.sender.id <> :me"
            + " and m.id > (case when c.owner.id = :me then coalesce(c.ownerLastReadId, 0L)"
            + " else coalesce(c.vetLastReadId, 0L) end)"
            + " group by c.id")
    List<Object[]> countUnread(@Param("ids") Collection<Long> consultationIds, @Param("me") Long viewerId);

    // MODIFY: for example, how many messages a consultation has:  long countByConsultationId(Long consultationId);
}
