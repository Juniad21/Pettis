// Likes on posts.
// Feature: Pet Posts.
package com.pettis.posts.repository;

import com.pettis.posts.model.PostLike;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Likes of pet posts. Only active rows count. */
public interface PostLikeRepository extends JpaRepository<PostLike, Long> {

    @Query("select l from PostLike l where l.post.id = :postId and l.user.id = :userId")
    Optional<PostLike> findOne(@Param("postId") Long postId, @Param("userId") Long userId);

    /**
     * Rows of [postId, likeCount, likedByViewer (0 or 1)] for a page of posts, in one grouped query. Posts with no
     * active like have no row.
     */
    @Query("select l.post.id, count(l), sum(case when l.user.id = :viewerId then 1 else 0 end)"
            + " from PostLike l where l.post.id in :postIds and l.active = true group by l.post.id")
    List<Object[]> countForPosts(@Param("postIds") Collection<Long> postIds, @Param("viewerId") Long viewerId);

    @Query("select count(l) from PostLike l where l.post.id = :postId and l.active = true")
    long countActive(@Param("postId") Long postId);
}
