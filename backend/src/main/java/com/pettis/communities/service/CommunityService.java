// Communities, members and roles.
// Feature: Communities.
package com.pettis.communities.service;

import static com.pettis.communities.service.CommunitySupport.clean;
import static com.pettis.communities.service.CommunitySupport.countMap;
import static com.pettis.communities.service.CommunitySupport.likePattern;
import static com.pettis.communities.service.CommunitySupport.sameUser;
import static com.pettis.communities.service.CommunitySupport.trimToNull;
import static com.pettis.communities.service.CommunitySupport.userRef;

import com.pettis.auth.model.User;
import com.pettis.common.exception.ApiException;
import com.pettis.communities.dto.CommunityDtos.*;
import com.pettis.communities.exception.CommunityFieldException;
import com.pettis.communities.model.Community;
import com.pettis.communities.model.CommunityMember;
import com.pettis.communities.model.CommunityRole;
import com.pettis.communities.model.CommunityTopic;
import com.pettis.communities.repository.CommunityMemberRepository;
import com.pettis.communities.repository.CommunityRepository;
import com.pettis.communities.repository.CommunityThreadRepository;
import java.time.Instant;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Pet communities (Module 2, Mashia): create, browse, join and leave, members and roles, delete.
 * <p>
 * Every community is public to read. Only members can post (see DiscussionService). The creator is the OWNER.
 * The owner cannot leave while other members exist unless they hand ownership to a member, and cannot leave at all
 * as the only member (they delete the community instead), so a community never ends up without an owner.
 * Only the OWNER changes roles and deletes the community.
 */
@Service
public class CommunityService {

    public static final String NOT_FOUND = "Community not found";

    private final CommunityRepository communities;
    private final CommunityMemberRepository members;
    private final CommunityThreadRepository threads;
    private final Supplier<Instant> clock;
    private CommunityActivityListener activity = new CommunityActivityListener() {};

    @Autowired
    public CommunityService(CommunityRepository communities, CommunityMemberRepository members,
                            CommunityThreadRepository threads) {
        this(communities, members, threads, Instant::now);
    }

    /** For tests. */
    public CommunityService(CommunityRepository communities, CommunityMemberRepository members,
                            CommunityThreadRepository threads, Supplier<Instant> clock) {
        this.communities = communities;
        this.members = members;
        this.threads = threads;
        this.clock = clock;
    }

    /** Optional hook for the notification bar and the group chat (see CommunityActivityHub). */
    public void setActivityListener(CommunityActivityListener listener) {
        this.activity = listener == null ? new CommunityActivityListener() {} : listener;
    }

    // ---------- browse ----------

    /** Communities matching the text (name or description) and topic; mine = only the viewer's. Page is 0-based. */
    @Transactional(readOnly = true)
    public CommunityPage list(User viewer, String q, CommunityTopic topic, boolean mine, Integer page, Integer size) {
        PageRequest pr = CommunitySupport.pageRequest(page, size, q);
        EnumSet<CommunityTopic> topics = topic == null ? EnumSet.allOf(CommunityTopic.class) : EnumSet.of(topic);
        Page<Community> found = mine
                ? communities.searchMine(viewer, topics, likePattern(q), pr)
                : communities.search(topics, likePattern(q), pr);
        return new CommunityPage(toSummaries(viewer, found.getContent()), pr.getPageNumber(), pr.getPageSize(),
                found.getTotalElements(), found.getTotalPages());
    }

    @Transactional(readOnly = true)
    public CommunityDetail get(User viewer, Long id) {
        Community c = require(id);
        return toDetail(c, roleOf(c.getId(), viewer).orElse(null));
    }

    @Transactional(readOnly = true)
    public List<MemberView> members(User viewer, Long id) {
        Community c = require(id);
        return members.findMembers(c.getId()).stream().map(m -> toMemberView(m, viewer)).toList();
    }

    // ---------- create ----------

    /** Creates the community with the caller as OWNER. Names are unique ignoring case, and so are their slugs. */
    @Transactional
    public CommunityDetail create(User creator, CreateCommunityRequest req) {
        String name = clean(req.name());
        String slug = CommunitySupport.slugify(name);
        if (name == null || name.length() < 3 || name.length() > 60) {
            throw new CommunityFieldException("name", "Name must be between 3 and 60 characters");
        }
        if (slug.isEmpty()) {
            throw new CommunityFieldException("name", "Name must contain letters or numbers");
        }
        if (communities.existsByNameIgnoreCase(name)) {
            throw new CommunityFieldException(HttpStatus.CONFLICT,
                    Map.of("name", "A community with this name already exists"));
        }
        if (communities.existsBySlug(slug)) {
            throw new CommunityFieldException(HttpStatus.CONFLICT,
                    Map.of("name", "A community with a very similar name already exists"));
        }

        Instant now = clock.get();
        Community c = new Community();
        c.setName(name);
        c.setSlug(slug);
        c.setDescription(trimToNull(req.description()));
        c.setTopic(req.topic());
        c.setCreatedBy(creator);
        c.setCreatedAt(now);
        Community saved = communities.saveAndFlush(c);

        CommunityMember owner = new CommunityMember();
        owner.setCommunity(saved);
        owner.setUser(creator);
        owner.setRole(CommunityRole.OWNER);
        owner.setJoinedAt(now);
        members.saveAndFlush(owner);
        return toDetail(saved, CommunityRole.OWNER);
    }

    // ---------- join / leave ----------

    @Transactional
    public CommunityDetail join(User user, Long id) {
        Community c = require(id);
        if (members.findMembership(c.getId(), user.getId()).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "You are already a member of this community");
        }
        CommunityMember m = new CommunityMember();
        m.setCommunity(c);
        m.setUser(user);
        m.setRole(CommunityRole.MEMBER);
        m.setJoinedAt(clock.get());
        members.saveAndFlush(m);
        try {
            activity.memberJoined(c, user);
        } catch (RuntimeException e) {
            // a notification problem never blocks joining
        }
        return toDetail(c, CommunityRole.MEMBER);
    }

    /**
     * Leaves the community. A member or moderator simply leaves. The OWNER must name another member in
     * transferToUserId, who becomes the new OWNER; as the only member the owner cannot leave (delete instead).
     */
    @Transactional
    public void leave(User user, Long id, Long transferToUserId) {
        Community c = require(id);
        CommunityMember mine = members.findMembership(c.getId(), user.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.CONFLICT, "You are not a member of this community"));
        if (mine.getRole() == CommunityRole.OWNER) {
            if (members.countMembers(c.getId()) <= 1) {
                throw new ApiException(HttpStatus.CONFLICT, "You are the owner and the only member. "
                        + "Delete the community instead of leaving it.");
            }
            if (transferToUserId == null) {
                throw new ApiException(HttpStatus.CONFLICT, "As the owner, choose a member to take over "
                        + "the community before you leave.");
            }
            if (transferToUserId.equals(user.getId())) {
                throw ApiException.badRequest("Choose another member to take over the community");
            }
            CommunityMember next = members.findMembership(c.getId(), transferToUserId)
                    .orElseThrow(() -> ApiException.notFound("Member not found"));
            next.setRole(CommunityRole.OWNER);
            members.saveAndFlush(next);
        }
        members.delete(mine);
    }

    // ---------- roles ----------

    /**
     * OWNER only: makes a member a MODERATOR or MEMBER, or hands over ownership (role OWNER: the target becomes
     * OWNER and the caller MODERATOR). Returns the updated member list.
     */
    @Transactional
    public List<MemberView> changeRole(User caller, Long id, Long targetUserId, RoleChangeRequest req) {
        Community c = require(id);
        CommunityMember mine = members.findMembership(c.getId(), caller.getId())
                .filter(m -> m.getRole() == CommunityRole.OWNER)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                        "Only the community owner can change member roles"));
        if (caller.getId().equals(targetUserId)) {
            throw ApiException.badRequest("You cannot change your own role");
        }
        CommunityMember target = members.findMembership(c.getId(), targetUserId)
                .orElseThrow(() -> ApiException.notFound("Member not found"));
        if (req.role() == CommunityRole.OWNER) {
            target.setRole(CommunityRole.OWNER);
            mine.setRole(CommunityRole.MODERATOR);
            members.saveAndFlush(mine);
        } else {
            target.setRole(req.role());
        }
        members.saveAndFlush(target);
        return members(caller, c.getId());
    }

    // ---------- delete ----------

    /**
     * OWNER only. With other members still in it, confirm must be true (the page asks first). Threads, replies and
     * memberships go with it (ON DELETE CASCADE).
     */
    @Transactional
    public void delete(User caller, Long id, boolean confirm) {
        Community c = require(id);
        members.findMembership(c.getId(), caller.getId())
                .filter(m -> m.getRole() == CommunityRole.OWNER)
                .orElseThrow(() -> new ApiException(HttpStatus.FORBIDDEN,
                        "Only the community owner can delete it"));
        long others = members.countMembers(c.getId()) - 1;
        if (others > 0 && !confirm) {
            throw new ApiException(HttpStatus.CONFLICT, "This community still has " + others + " other member"
                    + (others == 1 ? "" : "s") + ". Confirm to delete it with all its discussions.");
        }
        communities.delete(c);
    }

    // ---------- shared with DiscussionService ----------

    public Community require(Long id) {
        return communities.findDetail(id).orElseThrow(() -> ApiException.notFound(NOT_FOUND));
    }

    /** The user's role in the community, empty when not a member. */
    public Optional<CommunityRole> roleOf(Long communityId, User user) {
        return members.findMembership(communityId, user.getId()).map(CommunityMember::getRole);
    }

    // ---------- mapping ----------

    private List<CommunitySummary> toSummaries(User viewer, List<Community> list) {
        if (list.isEmpty()) {
            return List.of();
        }
        List<Long> ids = list.stream().map(Community::getId).toList();
        Map<Long, Long> memberCounts = countMap(members.countByCommunityIds(ids));
        Map<Long, Long> threadCounts = countMap(threads.countByCommunityIds(ids));
        Map<Long, CommunityRole> roles = new HashMap<>();
        for (Object[] row : members.rolesOf(viewer.getId(), ids)) {
            roles.put((Long) row[0], (CommunityRole) row[1]);
        }
        return list.stream().map(c -> {
            CommunityRole role = roles.get(c.getId());
            return new CommunitySummary(c.getId(), c.getName(), c.getSlug(), c.getDescription(), c.getTopic(),
                    memberCounts.getOrDefault(c.getId(), 0L), threadCounts.getOrDefault(c.getId(), 0L),
                    role != null, role, c.getCreatedAt());
        }).toList();
    }

    private CommunityDetail toDetail(Community c, CommunityRole role) {
        long memberCount = members.countMembers(c.getId());
        long threadCount = countMap(threads.countByCommunityIds(List.of(c.getId())))
                .getOrDefault(c.getId(), 0L);
        return new CommunityDetail(c.getId(), c.getName(), c.getSlug(), c.getDescription(), c.getTopic(),
                memberCount, threadCount, userRef(c.getCreatedBy()), c.getCreatedAt(), role != null, role,
                role != null, role != null && role.canModerate(), role == CommunityRole.OWNER);
    }

    private static MemberView toMemberView(CommunityMember m, User viewer) {
        return new MemberView(userRef(m.getUser()), m.getRole(), m.getJoinedAt(), sameUser(m.getUser(), viewer));
    }
}
