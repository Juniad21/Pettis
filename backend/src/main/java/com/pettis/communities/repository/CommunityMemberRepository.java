// Who is in which community.
// Feature: Communities.
package com.pettis.communities.repository;

import com.pettis.communities.model.CommunityMember;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Memberships. Every read fetches the user (open-in-view is off). */
public interface CommunityMemberRepository extends JpaRepository<CommunityMember, Long> {

    /** The user's membership of the community, if any. */
    @Query("select m from CommunityMember m join fetch m.user join fetch m.community"
            + " where m.community.id = :communityId and m.user.id = :userId")
    Optional<CommunityMember> findMembership(@Param("communityId") Long communityId, @Param("userId") Long userId);

    /** Members of one community: owner first, then moderators, then members, oldest first. */
    @Query("select m from CommunityMember m join fetch m.user where m.community.id = :communityId"
            + " order by case m.role when com.pettis.communities.model.CommunityRole.OWNER then 0"
            + " when com.pettis.communities.model.CommunityRole.MODERATOR then 1 else 2 end, m.joinedAt asc, m.id asc")
    List<CommunityMember> findMembers(@Param("communityId") Long communityId);

    @Query("select count(m) from CommunityMember m where m.community.id = :communityId")
    long countMembers(@Param("communityId") Long communityId);

    /** Rows of [communityId, memberCount] (communities without members are absent). */
    @Query("select m.community.id, count(m) from CommunityMember m where m.community.id in :ids"
            + " group by m.community.id")
    List<Object[]> countByCommunityIds(@Param("ids") Collection<Long> ids);

    /** Rows of [communityId, role] for the communities among ids that the user belongs to. */
    @Query("select m.community.id, m.role from CommunityMember m where m.user.id = :userId"
            + " and m.community.id in :ids")
    List<Object[]> rolesOf(@Param("userId") Long userId, @Param("ids") Collection<Long> ids);

    /** The user's memberships with their communities (messenger sidebar). */
    @Query("select m from CommunityMember m join fetch m.community where m.user.id = :userId")
    List<CommunityMember> findForUser(@Param("userId") Long userId);
}
